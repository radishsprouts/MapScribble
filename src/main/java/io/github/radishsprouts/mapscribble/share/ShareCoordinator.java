package io.github.radishsprouts.mapscribble.share;

import io.github.radishsprouts.mapscribble.geom.Rect;
import io.github.radishsprouts.mapscribble.model.Memo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 画面が呼ぶ共有機能のまとめ役。書き出し・取り込みの下見・取り込み・削除・台帳の一覧と作り直しを調停する。
 *
 * <p>結果はすべて {@code mainThread}（ゲームでは主スレッド）へ渡す。
 * <ul>
 *   <li>閉じた {@link Scope} の {@code onDone} は呼ばずに捨てる（古い結果で次の画面の状態を書き換えない）</li>
 *   <li>書き出しは {@link #isExportInFlight()} で二重送信を防ぎ、閉じた後に終わっても台帳へ記録して通知する</li>
 *   <li>同意は「送り先」と「文言の番号」の組で判定し、どちらかが違えば {@link ShareFailure#CONSENT_REQUIRED}</li>
 *   <li>台帳が壊れている間は書き出しを止め、自動で作り直さない（明示的な {@link #resetBrokenLedger} のみ）</li>
 *   <li>削除は台帳のその項目に記録された {@code endpoint} へ送る</li>
 *   <li>取り込みは全件か0件。文脈変更時は {@link ShareFailure#CONTEXT_CHANGED}</li>
 * </ul>
 * Minecraft に依存しない。
 */
public final class ShareCoordinator {
    private static final Logger LOGGER = LoggerFactory.getLogger("mapscribble");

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

    /** 書き出しの結果。台帳保存に失敗してもサーバー上のコードは有効なので {@code recorded=false} で区別する。 */
    public record ExportOutcome(ShareLedger.Entry entry, boolean recorded) {
    }

    /** 削除の結果。サーバー側で既に消えていた（404）時は {@code alreadyGone=true}。 */
    public record DeleteOutcome(String code, boolean alreadyGone) {
        @Override
        public String toString() {
            return "DeleteOutcome[code=***, alreadyGone=" + alreadyGone + "]";
        }
    }

    /** 台帳一覧の状態（壊れているのと 0 件を区別する）。 */
    public record LedgerState(ShareLedger.ReadStatus status, List<ShareLedger.Entry> entries) {
        public LedgerState {
            entries = List.copyOf(entries);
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

        @Override
        public String toString() {
            return "ImportPreview[code=***, dimension=" + dimension + ", memoCount=" + memoCount + "]";
        }
    }

    /** 取り込んだメモを 1 回の「元に戻す」にまとめて追加する口（全件か 0 件）。 */
    @FunctionalInterface
    public interface ImportApplier {
        boolean addAll(List<Memo> memos);
    }

    /** 書き出し中に画面を閉じた後に届いた結果を知らせる口（地図の説明の行へ出す）。 */
    public interface BackgroundExportListener {
        void onExported(ExportOutcome outcome);

        void onExportFailed(ShareResult<ExportOutcome> failure);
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

    /** 台帳への記録に失敗したが、ゲームを閉じるまでは「自分のコード」で見せて消せるように持つ一覧。 */
    private final List<ShareLedger.Entry> sessionUnrecorded = new CopyOnWriteArrayList<>();
    /** 書き出し通信が進行中か（閉じて開き直した画面でも二重に書き出せないように持つ）。 */
    private final AtomicBoolean exportInFlight = new AtomicBoolean(false);
    /** 台帳が変わった時（背景の書き出し・削除完了）に、開いている画面へ知らせる口。 */
    private final List<Runnable> ledgerListeners = new CopyOnWriteArrayList<>();
    private volatile BackgroundExportListener backgroundExportListener;
    /** ディメンション違いの下見で入れたコードを、接続を離れるまで覚えておく。 */
    private volatile String rememberedImportCode = "";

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

    public boolean isExportInFlight() {
        return exportInFlight.get();
    }

    /** 書き出し中に画面を閉じた時の通知先を設定する（主スレッドで呼ぶ）。 */
    public void setBackgroundExportListener(BackgroundExportListener listener) {
        this.backgroundExportListener = listener;
    }

    /** 台帳の更新と、書き出しの終わり（失敗を含む）の通知を受ける口を足す。 */
    public void addLedgerListener(Runnable listener) {
        if (listener != null) {
            ledgerListeners.add(listener);
        }
    }

    public void removeLedgerListener(Runnable listener) {
        ledgerListeners.remove(listener);
    }

    public boolean isEnabled() {
        return currentSettings().enabled();
    }

    public boolean hasConsent() {
        ShareSettings s = currentSettings();
        return s.hasConsent(s.endpoint());
    }

    public String endpoint() {
        return currentSettings().endpoint();
    }

    public boolean isDefaultEndpoint() {
        return currentSettings().isDefaultEndpoint();
    }

    /** 今の送り先・今の文言番号で同意を記録して保存する。 */
    public void grantConsent() {
        ShareSettings current = currentSettings();
        if (!current.hasConsent(current.endpoint())) {
            settingsSaver.accept(current.withConsentFor(current.endpoint()));
        }
    }

    public String rememberedImportCode() {
        return rememberedImportCode;
    }

    public void setRememberedImportCode(String code) {
        this.rememberedImportCode = code == null ? "" : code;
    }

    /** 接続を離れた時に、接続内だけで覚えていた値を消す。 */
    public void clearSessionMemory() {
        this.rememberedImportCode = "";
    }

    /**
     * メモを共有サーバーへ書き出し、成功したら台帳へ保存して結果を返す。
     * 閉じた後に終わっても台帳へ記録し、{@link BackgroundExportListener} と台帳リスナーへ知らせる。
     */
    public void exportMemos(List<Memo> memos, String dimension, Scope scope,
            Consumer<ShareResult<ExportOutcome>> onDone) {
        ShareSettings settings = currentSettings();
        if (!settings.enabled()) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.DISABLED, "disabled"));
            return;
        }
        String exportEndpoint = ShareClient.validateEndpoint(settings.endpoint());
        if (exportEndpoint == null) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.BAD_REQUEST, "invalid_endpoint"));
            return;
        }
        if (!settings.hasConsent(exportEndpoint)) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.CONSENT_REQUIRED, "consent_required"));
            return;
        }
        ShareContext startContext = contextSupplier.get();
        if (startContext == null || !startContext.active()) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.CONTEXT_CHANGED, "context_inactive"));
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
            deliver(scope, onDone, ShareResult.error(ShareFailure.TOO_LARGE, "request_too_large"));
            return;
        }
        if (!exportInFlight.compareAndSet(false, true)) {
            return;
        }

        // 台帳が壊れている間は、同意の「いつでも消せます」を守れないので送信前に止める
        supplyIo(ledger::read).whenComplete((readResult, ioErr) -> {
            if (ioErr != null || readResult == null || !readResult.status().canWrite()) {
                finishExport();
                if (ioErr != null) {
                    LOGGER.warn("MapScribble: 共有コードの台帳確認に失敗した（{}）", ioErr.getClass().getSimpleName());
                }
                deliverExportResult(scope, onDone, ShareResult.error(ShareFailure.LEDGER_BROKEN, "ledger_broken"));
                return;
            }
            client.create(exportEndpoint, payloadJson).whenComplete((res, err) -> {
                if (err != null) {
                    String name = err.getClass().getSimpleName();
                    LOGGER.warn("MapScribble: 共有書き出しに失敗した（{}）", name);
                    finishExport();
                    deliverExportResult(scope, onDone, ShareResult.error(ShareFailure.NETWORK, name));
                    return;
                }
                if (!res.ok()) {
                    finishExport();
                    deliverExportResult(scope, onDone, res.propagateFailure());
                    return;
                }
                ShareClient.CreatedShare created = res.value();
                ShareLedger.Entry entry = new ShareLedger.Entry(created.code(), created.deleteToken(),
                        exportEndpoint, created.memoCount(), exportDimension,
                        created.createdAt(), created.expiresAt());
                supplyIo(() -> ledger.add(entry)).whenComplete((saved, saveErr) -> {
                    boolean recorded = saveErr == null && Boolean.TRUE.equals(saved);
                    if (!recorded) {
                        sessionUnrecorded.removeIf(e -> e.code().equals(entry.code()));
                        sessionUnrecorded.add(entry);
                        if (saveErr != null) {
                            LOGGER.warn("MapScribble: 共有コードの記録に失敗した（{}）",
                                    saveErr.getClass().getSimpleName());
                        }
                    }
                    finishExport();
                    deliverExportResult(scope, onDone, ShareResult.success(new ExportOutcome(entry, recorded)));
                });
            });
        });
    }

    /** 共有コードから中身を取得して下見を作る。閉じた scope の onDone は呼ばない。 */
    public void previewImport(String rawCode, Scope scope, Consumer<ShareResult<ImportPreview>> onDone) {
        ShareSettings settings = currentSettings();
        if (!settings.enabled()) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.DISABLED, "disabled"));
            return;
        }
        String normalized = ShareCode.normalize(rawCode);
        if (normalized == null) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.BAD_REQUEST, "invalid_code"));
            return;
        }
        ShareContext startContext = contextSupplier.get();
        if (startContext == null || !startContext.active()) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.CONTEXT_CHANGED, "context_inactive"));
            return;
        }
        client.fetch(settings.endpoint(), normalized).whenComplete((res, err) -> {
            if (err != null) {
                String name = err.getClass().getSimpleName();
                LOGGER.warn("MapScribble: 共有下見の取得に失敗した（{}）", name);
                deliverChecked(scope, startContext, onDone, ShareResult.error(ShareFailure.NETWORK, name));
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
     * 下見の結果を今のメモへまとめて追加する（全件か0件・1回の元に戻すで全件消える）。主スレッドから呼ぶ。
     * 下見を取った時から画面閉鎖・ワールド・ディメンション・保存先が変わっていたら取り込まない。
     */
    public ShareResult<Integer> applyImport(ImportPreview preview, Scope scope) {
        if (preview == null) {
            return ShareResult.error(ShareFailure.BAD_REQUEST, "no_preview");
        }
        if (scope != null && !scope.isOpen()) {
            return ShareResult.error(ShareFailure.CONTEXT_CHANGED, "scope_closed");
        }
        ShareContext now = contextSupplier.get();
        if (!preview.originContext().sameDestination(now)) {
            return ShareResult.error(ShareFailure.CONTEXT_CHANGED, "context_changed");
        }
        List<Memo> memos = ShareFormat.reassignIds(preview.memos());
        if (memos.isEmpty()) {
            return ShareResult.success(0);
        }
        boolean applied;
        try {
            applied = importApplier.addAll(memos);
        } catch (RuntimeException e) {
            LOGGER.warn("MapScribble: 共有メモの取り込みに失敗した（{}）", e.getClass().getSimpleName());
            return ShareResult.error(ShareFailure.SAVE_FAILED, e.getClass().getSimpleName());
        }
        if (!applied) {
            return ShareResult.error(ShareFailure.SAVE_FAILED, "apply_failed");
        }
        return ShareResult.success(memos.size());
    }

    /**
     * 台帳（または未記録のセッション内一覧）にある自分の共有コードを削除する。
     * 削除先は「今の設定」ではなく、そのコードを書き出した時の {@link ShareLedger.Entry#endpoint()}。
     * 閉じた後に成功した場合は台帳から外すだけにし、通知は出さない。
     */
    public void deleteShare(String rawCode, Scope scope, Consumer<ShareResult<DeleteOutcome>> onDone) {
        ShareSettings settings = currentSettings();
        if (!settings.enabled()) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.DISABLED, "disabled"));
            return;
        }
        String normalized = ShareCode.normalize(rawCode);
        if (normalized == null) {
            deliver(scope, onDone, ShareResult.error(ShareFailure.BAD_REQUEST, "invalid_code"));
            return;
        }
        findEntryAsync(normalized).whenComplete((found, ioErr) -> {
            if (ioErr != null || found == null) {
                if (ioErr != null) {
                    LOGGER.warn("MapScribble: 削除対象の台帳検索に失敗した（{}）", ioErr.getClass().getSimpleName());
                }
                deliver(scope, onDone, ShareResult.error(ShareFailure.FORBIDDEN, "no_local_token"));
                return;
            }
            ShareLedger.Entry entry = found.entry();
            client.delete(entry.endpoint(), entry.code(), entry.deleteToken()).whenComplete((res, err) -> {
                if (err != null) {
                    String name = err.getClass().getSimpleName();
                    LOGGER.warn("MapScribble: 共有コードの削除に失敗した（{}）", name);
                    deliver(scope, onDone, ShareResult.error(ShareFailure.NETWORK, name));
                    return;
                }
                boolean alreadyGone = !res.ok() && res.failure() == ShareFailure.NOT_FOUND;
                if (!res.ok() && !alreadyGone) {
                    deliver(scope, onDone, res.propagateFailure());
                    return;
                }
                sessionUnrecorded.removeIf(e -> e.code().equals(entry.code()));
                if (found.fromLedger()) {
                    supplyIo(() -> ledger.remove(entry.code()))
                            .whenComplete((ignored, rmErr) -> {
                                notifyLedgerListeners();
                                deliver(scope, onDone,
                                        ShareResult.success(new DeleteOutcome(entry.code(), alreadyGone)));
                            });
                } else {
                    notifyLedgerListeners();
                    deliver(scope, onDone, ShareResult.success(new DeleteOutcome(entry.code(), alreadyGone)));
                }
            });
        });
    }

    /** 台帳の状態と一覧（新しい順。記録に失敗したセッション内コードも含む）を主スレッドで返す。 */
    public void listShares(Consumer<LedgerState> onDone) {
        listShares(null, onDone);
    }

    /** 閉じた {@link Scope} では受け手を呼ばない版。 */
    public void listShares(Scope scope, Consumer<LedgerState> onDone) {
        if (onDone == null) {
            return;
        }
        supplyIo(ledger::read).whenComplete((read, err) -> mainThread.execute(() -> {
            if (scope != null && !scope.isOpen()) {
                return;
            }
            if (err != null || read == null) {
                if (err != null) {
                    LOGGER.warn("MapScribble: 共有コードの一覧読み込みに失敗した（{}）",
                            err.getClass().getSimpleName());
                }
                onDone.accept(new LedgerState(ShareLedger.ReadStatus.BROKEN, List.copyOf(sessionUnrecorded)));
                return;
            }
            List<ShareLedger.Entry> merged = new ArrayList<>(read.entries());
            for (ShareLedger.Entry unrec : sessionUnrecorded) {
                boolean exists = false;
                for (ShareLedger.Entry existing : merged) {
                    if (existing.code().equals(unrec.code())) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    merged.add(unrec);
                }
            }
            merged.sort(Comparator.comparingLong(ShareLedger.Entry::createdAt).reversed());
            onDone.accept(new LedgerState(read.status(), merged));
        }));
    }

    /** 壊れた台帳を別名（{@code .broken-<日時>}）へ移し、空の一覧で始める。結果は主スレッドで返す。 */
    public void resetBrokenLedger(Scope scope, Consumer<ShareResult<Void>> onDone) {
        supplyIo(ledger::resetBroken).whenComplete((ok, err) -> {
            boolean success = err == null && Boolean.TRUE.equals(ok);
            if (!success && err != null) {
                LOGGER.warn("MapScribble: 壊れた台帳の作り直しに失敗した（{}）", err.getClass().getSimpleName());
            }
            if (success) {
                notifyLedgerListeners();
            }
            ShareResult<Void> result = success
                    ? ShareResult.success(null)
                    : ShareResult.error(ShareFailure.SAVE_FAILED, "reset_failed");
            deliver(scope, onDone, result);
        });
    }

    private record FoundEntry(ShareLedger.Entry entry, boolean fromLedger) {
    }

    private CompletableFuture<FoundEntry> findEntryAsync(String normalized) {
        return supplyIo(() -> {
            ShareLedger.Entry fromLedger = ledger.find(normalized);
            if (fromLedger != null) {
                return new FoundEntry(fromLedger, true);
            }
            for (ShareLedger.Entry unrec : sessionUnrecorded) {
                if (unrec.code().equals(normalized)) {
                    return new FoundEntry(unrec, false);
                }
            }
            return null;
        });
    }

    private ShareSettings currentSettings() {
        ShareSettings settings = settingsSupplier.get();
        return settings == null ? ShareSettings.defaults() : settings;
    }

    /** 書き出しの終わり（成功・失敗とも）。開き直した画面が送信中のまま残らないよう、必ず知らせる。 */
    private void finishExport() {
        exportInFlight.set(false);
        notifyLedgerListeners();
    }

    private void notifyLedgerListeners() {
        if (ledgerListeners.isEmpty()) {
            return;
        }
        mainThread.execute(() -> {
            for (Runnable l : ledgerListeners) {
                l.run();
            }
        });
    }

    private void deliverExportResult(Scope scope, Consumer<ShareResult<ExportOutcome>> onDone,
            ShareResult<ExportOutcome> result) {
        mainThread.execute(() -> {
            if (scope != null && !scope.isOpen()) {
                BackgroundExportListener listener = backgroundExportListener;
                if (listener != null) {
                    if (result.ok()) {
                        listener.onExported(result.value());
                    } else {
                        listener.onExportFailed(result);
                    }
                }
                return;
            }
            if (onDone != null) {
                onDone.accept(result);
            }
        });
    }

    private <T> CompletableFuture<T> supplyIo(Supplier<T> task) {
        try {
            return CompletableFuture.supplyAsync(task, ioExecutor);
        } catch (RejectedExecutionException e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    private <T> void deliver(Scope scope, Consumer<ShareResult<T>> onDone, ShareResult<T> result) {
        if (onDone == null) {
            return;
        }
        mainThread.execute(() -> {
            if (scope != null && !scope.isOpen()) {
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
                return;
            }
            ShareContext now = contextSupplier.get();
            if (startContext != null && !startContext.sameDestination(now)) {
                onDone.accept(ShareResult.error(ShareFailure.CONTEXT_CHANGED, "context_changed"));
                return;
            }
            onDone.accept(result);
        });
    }
}
