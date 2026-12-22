package io.github.radishsprouts.mapscribble.share;

import io.github.radishsprouts.mapscribble.geom.Rect;
import io.github.radishsprouts.mapscribble.model.Memo;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 画面が呼ぶ共有機能のまとめ役。書き出し・取り込みの下見・取り込み・削除・台帳の一覧を調停する。
 *
 * <p>結果はすべて {@code mainThread}（ゲームでは主スレッド）へ渡す。
 * 通信中に画面を閉じた・ワールドを抜けた・ディメンションや保存先が変わった時は、
 * 別の場所へ取り込まずに {@link ShareFailure#CONTEXT_CHANGED} を返す。Minecraft に依存しない。
 */
public final class ShareCoordinator {
    /** 現在のワールド・ディメンション・保存先の識別子。 */
    public record ShareContext(Object saveToken, String dimension, long generation, boolean active) {
        public boolean sameDestination(ShareContext other) {
            return other != null && active && other.active
                    && generation == other.generation
                    && Objects.equals(saveToken, other.saveToken)
                    && Objects.equals(dimension, other.dimension);
        }
    }

    /** 画面を開いている間の生存トークン。画面を閉じる時に {@link #close()} を呼ぶ。 */
    public static final class Scope implements AutoCloseable {
        private final AtomicBoolean open = new AtomicBoolean(true);

        public boolean isOpen() {
            return open.get();
        }

        @Override
        public void close() {
            open.set(false);
        }
    }

    /** 取り込みの下見の結果。 */
    public record ImportPreview(String code, String dimension, String mod, int memoCount, Rect bounds,
            long createdAt, long expiresAt, List<Memo> memos, ShareContext originContext) {
        public ImportPreview {
            memos = List.copyOf(memos);
        }

        public String formattedCode() {
            return ShareCode.format(code);
        }
    }

    /** 取り込んだメモを 1 回の「元に戻す」にまとめて追加する口。 */
    @FunctionalInterface
    public interface ImportApplier {
        boolean addAll(List<Memo> memos);
    }

    private final ShareClient client;
    private final ShareLedger ledger;
    private final Executor mainThread;
    private final Executor ioExecutor;
    private final Supplier<ShareSettings> settingsSupplier;
    private final Consumer<ShareSettings> settingsSaver;
    private final Supplier<String> modVersionSupplier;
    private final Supplier<ShareContext> contextSupplier;
    private final ImportApplier importApplier;

    public ShareCoordinator(ShareClient client, ShareLedger ledger, Executor mainThread, Executor ioExecutor,
            Supplier<ShareSettings> settingsSupplier, Consumer<ShareSettings> settingsSaver,
            Supplier<String> modVersionSupplier, Supplier<ShareContext> contextSupplier,
            ImportApplier importApplier) {
        this.client = Objects.requireNonNull(client, "client");
        this.ledger = Objects.requireNonNull(ledger, "ledger");
        this.mainThread = Objects.requireNonNull(mainThread, "mainThread");
        this.ioExecutor = Objects.requireNonNull(ioExecutor, "ioExecutor");
        this.settingsSupplier = Objects.requireNonNull(settingsSupplier, "settingsSupplier");
        this.settingsSaver = settingsSaver == null ? s -> { } : settingsSaver;
        this.modVersionSupplier = modVersionSupplier == null ? () -> "unknown" : modVersionSupplier;
        this.contextSupplier = Objects.requireNonNull(contextSupplier, "contextSupplier");
        this.importApplier = Objects.requireNonNull(importApplier, "importApplier");
    }

    /** 画面を開く時に作る。閉じたら {@link Scope#close()} を呼ぶ。 */
    public Scope newScope() {
        return new Scope();
    }

    public boolean isEnabled() {
        return currentSettings().enabled();
    }

    public boolean hasConsent() {
        return currentSettings().consent();
    }

    public String endpoint() {
        return currentSettings().endpoint();
    }

    /** 初回書き出しの同意を記録して保存する。 */
    public void grantConsent() {
        ShareSettings current = currentSettings();
        if (!current.consent()) {
            settingsSaver.accept(current.withConsent(true));
        }
    }

    /**
     * メモを共有サーバーへ書き出し、成功したら台帳へ保存して結果を返す。
     * 未同意なら {@link ShareFailure#CONSENT_REQUIRED}、共有オフなら {@link ShareFailure#DISABLED}。
     */
    public void exportMemos(List<Memo> memos, String dimension, Scope scope,
            Consumer<ShareResult<ShareLedger.Entry>> onDone) {
        ShareSettings settings = currentSettings();
        if (!settings.enabled()) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.DISABLED, "共有機能がオフになっている"));
            return;
        }
        if (!settings.consent()) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.CONSENT_REQUIRED, "初回書き出しの同意が必要"));
            return;
        }
        ShareContext startContext = contextSupplier.get();
        if (startContext == null || !startContext.active()) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.CONTEXT_CHANGED, "ワールドまたは保存先が使えない"));
            return;
        }
        ShareResult<Void> valid = ShareFormat.validateForExport(memos);
        if (!valid.ok()) {
            deliver(scope, onDone, valid.propagateFailure());
            return;
        }
        String exportDimension = dimension == null || dimension.isBlank() ? startContext.dimension() : dimension;
        String payloadJson = ShareFormat.toJson(exportDimension, modVersionSupplier.get(), memos);
        if (ShareFormat.exceedsMaxBytes(payloadJson)) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.TOO_LARGE, "共有データが 512KB を超えている"));
            return;
        }
        client.create(settings.endpoint(), payloadJson).whenComplete((res, err) -> {
            if (err != null) {
                deliverChecked(scope, startContext, onDone,
                        ShareResult.error(ShareFailure.NETWORK, err.getClass().getSimpleName()));
                return;
            }
            if (!res.ok()) {
                deliverChecked(scope, startContext, onDone, res.propagateFailure());
                return;
            }
            ShareClient.CreatedShare created = res.value();
            ShareLedger.Entry entry = new ShareLedger.Entry(created.code(), created.deleteToken(),
                    created.memoCount(), exportDimension, created.createdAt(), created.expiresAt());
            // 台帳への書き込みは IO スレッドで行い、結果だけを主スレッドへ戻す（画面を閉じていても自分が作ったコードは台帳へ残す）
            supplyIo(() -> ledger.add(entry))
                    .whenComplete((ignored, ioErr) -> deliverChecked(scope, startContext, onDone,
                            ShareResult.success(entry)));
        });
    }

    /**
     * 共有コードから中身を取得して下見を作る。通信中に画面を閉じた・ワールドや保存先が変わった場合は
     * {@link ShareFailure#CONTEXT_CHANGED} を返す。
     */
    public void previewImport(String rawCode, Scope scope, Consumer<ShareResult<ImportPreview>> onDone) {
        ShareSettings settings = currentSettings();
        if (!settings.enabled()) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.DISABLED, "共有機能がオフになっている"));
            return;
        }
        String normalized = ShareCode.normalize(rawCode);
        if (normalized == null) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.BAD_REQUEST, "共有コードの形が不正"));
            return;
        }
        ShareContext startContext = contextSupplier.get();
        if (startContext == null || !startContext.active()) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.CONTEXT_CHANGED, "ワールドまたは保存先が使えない"));
            return;
        }
        client.fetch(settings.endpoint(), normalized).whenComplete((res, err) -> {
            if (err != null) {
                deliverChecked(scope, startContext, onDone,
                        ShareResult.error(ShareFailure.NETWORK, err.getClass().getSimpleName()));
                return;
            }
            if (!res.ok()) {
                deliverChecked(scope, startContext, onDone, res.propagateFailure());
                return;
            }
            ShareClient.FetchedShare fetched = res.value();
            ShareFormat.SharePayload payload = fetched.payload();
            ImportPreview preview = new ImportPreview(fetched.code(), payload.dimension(), payload.mod(),
                    payload.memos().size(), payload.bounds(), fetched.createdAt(), fetched.expiresAt(),
                    payload.memos(), startContext);
            deliverChecked(scope, startContext, onDone, ShareResult.success(preview));
        });
    }

    /**
     * 下見の結果を今のメモへまとめて追加する（1 回の元に戻すで全件消える）。主スレッドから呼ぶ。
     * 下見を取った時から画面閉鎖・ワールド・ディメンション・保存先が変わっていたら取り込まない。
     */
    public ShareResult<Integer> applyImport(ImportPreview preview, Scope scope) {
        if (preview == null) {
            return ShareResult.error(ShareFailure.BAD_REQUEST, "下見の結果が無い");
        }
        if (scope != null && !scope.isOpen()) {
            return ShareResult.error(ShareFailure.CONTEXT_CHANGED, "画面がすでに閉じている");
        }
        ShareContext now = contextSupplier.get();
        if (!preview.originContext().sameDestination(now)) {
            return ShareResult.error(ShareFailure.CONTEXT_CHANGED, "ワールド・ディメンション・保存先が変わった");
        }
        List<Memo> memos = ShareFormat.reassignIds(preview.memos());
        if (memos.isEmpty()) {
            return ShareResult.success(0);
        }
        if (!importApplier.addAll(memos)) {
            return ShareResult.error(ShareFailure.CONTEXT_CHANGED, "今の保存先へ書き込めない");
        }
        return ShareResult.success(memos.size());
    }

    /**
     * 台帳にある自分の共有コードを削除する。成功したら台帳からも外す。
     */
    public void deleteShare(String rawCode, Scope scope, Consumer<ShareResult<Void>> onDone) {
        ShareSettings settings = currentSettings();
        if (!settings.enabled()) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.DISABLED, "共有機能がオフになっている"));
            return;
        }
        String normalized = ShareCode.normalize(rawCode);
        if (normalized == null) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.BAD_REQUEST, "共有コードの形が不正"));
            return;
        }
        ShareContext startContext = contextSupplier.get();
        supplyIo(() -> ledger.find(normalized)).whenComplete((entry, ioErr) -> {
            if (ioErr != null || entry == null) {
                deliver(scope, onDone, ShareResult.error(ShareFailure.FORBIDDEN, "手元に削除トークンが無い"));
                return;
            }
            client.delete(settings.endpoint(), entry.code(), entry.deleteToken()).whenComplete((res, err) -> {
                if (err != null) {
                    deliverChecked(scope, startContext, onDone,
                            ShareResult.error(ShareFailure.NETWORK, err.getClass().getSimpleName()));
                    return;
                }
                if (!res.ok()) {
                    deliverChecked(scope, startContext, onDone, res.propagateFailure());
                    return;
                }
                supplyIo(() -> ledger.remove(entry.code()))
                        .whenComplete((ignored, rmErr) -> deliver(scope, onDone, ShareResult.success(null)));
            });
        });
    }

    /** 台帳の一覧を IO スレッドで読み、結果を主スレッドで返す。 */
    public void listShares(Consumer<List<ShareLedger.Entry>> onDone) {
        if (onDone == null) {
            return;
        }
        supplyIo(ledger::list)
                .whenComplete((entries, err) -> mainThread.execute(() ->
                        onDone.accept(err != null || entries == null ? List.of() : entries)));
    }

    private <T> CompletableFuture<T> supplyIo(Supplier<T> task) {
        try {
            return CompletableFuture.supplyAsync(task, ioExecutor);
        } catch (RejectedExecutionException e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    private ShareSettings currentSettings() {
        ShareSettings settings = settingsSupplier.get();
        return settings == null ? ShareSettings.defaults() : settings;
    }

    private <T> void deliver(Scope scope, Consumer<ShareResult<T>> onDone, ShareResult<T> result) {
        if (onDone == null) {
            return;
        }
        mainThread.execute(() -> {
            if (scope != null && !scope.isOpen()) {
                onDone.accept(ShareResult.error(ShareFailure.CONTEXT_CHANGED, "画面がすでに閉じている"));
                return;
            }
            onDone.accept(result);
        });
    }

    private <T> void deliverChecked(Scope scope, ShareContext startContext, Consumer<ShareResult<T>> onDone,
            ShareResult<T> result) {
        if (onDone == null) {
            return;
        }
        mainThread.execute(() -> {
            if (scope != null && !scope.isOpen()) {
                onDone.accept(ShareResult.error(ShareFailure.CONTEXT_CHANGED, "画面がすでに閉じている"));
                return;
            }
            ShareContext now = contextSupplier.get();
            if (startContext != null && !startContext.sameDestination(now)) {
                onDone.accept(ShareResult.error(ShareFailure.CONTEXT_CHANGED, "ワールド・ディメンション・保存先が変わった"));
                return;
            }
            onDone.accept(result);
        });
    }
}
