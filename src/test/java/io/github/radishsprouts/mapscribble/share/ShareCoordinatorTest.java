package io.github.radishsprouts.mapscribble.share;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.radishsprouts.mapscribble.draw.DrawingController;
import io.github.radishsprouts.mapscribble.draw.DrawingState;
import io.github.radishsprouts.mapscribble.model.MapPoint;
import io.github.radishsprouts.mapscribble.model.Memo;
import io.github.radishsprouts.mapscribble.model.MemoKind;
import io.github.radishsprouts.mapscribble.store.MemoRepository;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShareCoordinatorTest {
    private static final class FakeRepo implements MemoRepository {
        final List<Memo> list = new ArrayList<>();
        long generation = 1;
        boolean failAddAll;

        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public List<Memo> memos() {
            return List.copyOf(list);
        }

        @Override
        public void add(Memo memo) {
            list.add(memo);
        }

        @Override
        public boolean addAll(Collection<Memo> memos) {
            if (failAddAll) {
                return false;
            }
            list.addAll(memos);
            return true;
        }

        @Override
        public void update(Memo memo) {
        }

        @Override
        public void remove(UUID id) {
            list.removeIf(m -> m.id().equals(id));
        }

        @Override
        public boolean removeAll(Collection<UUID> ids) {
            list.removeIf(m -> ids.contains(m.id()));
            return true;
        }

        @Override
        public void addListener(Runnable listener) {
        }

        @Override
        public long generation() {
            return generation;
        }
    }

    @TempDir
    Path dir;

    private HttpServer server;
    private HttpServer secondServer;
    private String baseUrl;
    private String secondUrl;
    private ExecutorService ioExecutor;
    private FakeRepo repo;
    private DrawingController controller;
    private AtomicReference<ShareSettings> settings;
    private AtomicReference<ShareCoordinator.ShareContext> context;
    private ShareLedger ledger;
    private ShareCoordinator coordinator;
    private final AtomicInteger mainThreadCalls = new AtomicInteger();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        secondServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        secondServer.start();
        secondUrl = "http://127.0.0.1:" + secondServer.getAddress().getPort();
        ioExecutor = Executors.newSingleThreadExecutor();
        repo = new FakeRepo();
        DrawingState state = new DrawingState();
        state.setModeOn(true);
        controller = new DrawingController(state, () -> repo);
        settings = new AtomicReference<>(new ShareSettings(baseUrl, true, "", 0));
        context = new AtomicReference<>(new ShareCoordinator.ShareContext("world-a", "minecraft:overworld", 1L, true));
        ledger = new ShareLedger(dir.resolve(ShareLedger.FILE_NAME));
        coordinator = new ShareCoordinator(
                new ShareClient(Duration.ofSeconds(3), 1024 * 1024),
                ledger,
                r -> {
                    mainThreadCalls.incrementAndGet();
                    r.run();
                },
                ioExecutor,
                settings::get,
                settings::set,
                () -> "0.6.0",
                context::get,
                memos -> controller.addImported(memos) != null);
    }

    @AfterEach
    void tearDown() {
        ioExecutor.shutdownNow();
        server.stop(0);
        secondServer.stop(0);
    }

    /** 非同期の処理が終わるのを、時間を決め打ちせずに待つ（負荷が高い時も落ちない）。 */
    private static void awaitTrue(java.util.function.BooleanSupplier condition) {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < deadline, "10秒待っても終わらない");
            Thread.onSpinWait();
        }
    }

    private static Memo memo(String text, double x, double z) {
        return new Memo(UUID.randomUUID(), MemoKind.TEXT, List.of(new MapPoint(x, z)), 0xFF6E61, 2, 0.3f, text,
                0.75f, true, Instant.parse("2026-10-20T01:02:03Z"), Instant.parse("2026-10-20T01:02:03Z"));
    }

    private static void send(HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        if (status == 204) {
            ex.sendResponseHeaders(status, -1);
        } else {
            ex.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = ex.getResponseBody()) {
                out.write(bytes);
            }
        }
        ex.close();
    }

    @Test
    void 同意は送り先と文言番号の両方で判定する() {
        CompletableFuture<ShareResult<ShareCoordinator.ExportOutcome>> r1 = new CompletableFuture<>();
        coordinator.exportMemos(List.of(memo("a", 0, 0)), "minecraft:overworld", coordinator.newScope(), r1::complete);
        assertEquals(ShareFailure.CONSENT_REQUIRED, r1.join().failure());

        coordinator.grantConsent();
        assertTrue(coordinator.hasConsent());

        // 送り先が変わったら再同意
        settings.set(settings.get().withEndpoint(secondUrl));
        assertFalse(coordinator.hasConsent());

        // 文言番号が古ければ再同意
        settings.set(new ShareSettings(baseUrl, true, baseUrl, ShareSettings.CURRENT_CONSENT_VERSION + 1));
        assertFalse(coordinator.hasConsent());
    }

    @Test
    void 削除は書き出した時の送り先へ送り_404でも一覧から外す() {
        AtomicInteger firstDeletes = new AtomicInteger();
        AtomicInteger secondDeletes = new AtomicInteger();
        server.createContext("/v1/shares", ex -> {
            if ("POST".equals(ex.getRequestMethod())) {
                send(ex, 201, "{\"code\":\"K7QXM2PD\",\"deleteToken\":\"tok123\",\"memoCount\":1,\"createdAt\":10,\"expiresAt\":20}");
            } else if ("DELETE".equals(ex.getRequestMethod())) {
                int n = firstDeletes.incrementAndGet();
                if (n == 1) {
                    send(ex, 204, null);
                } else {
                    send(ex, 404, "{\"error\":{\"code\":\"not_found\",\"message\":\"gone\"}}");
                }
            }
        });
        secondServer.createContext("/v1/shares", ex -> {
            secondDeletes.incrementAndGet();
            send(ex, 204, null);
        });

        coordinator.grantConsent();
        CompletableFuture<ShareResult<ShareCoordinator.ExportOutcome>> exported = new CompletableFuture<>();
        coordinator.exportMemos(List.of(memo("a", 0, 0)), "minecraft:overworld", coordinator.newScope(),
                exported::complete);
        assertTrue(exported.join().ok());
        assertTrue(exported.join().value().recorded());

        // 今の送り先を2台目に変えても、削除は書き出した1台目へ送られる
        settings.set(settings.get().withEndpoint(secondUrl).withConsentFor(secondUrl));
        CompletableFuture<ShareResult<ShareCoordinator.DeleteOutcome>> deleted = new CompletableFuture<>();
        coordinator.deleteShare("K7QX-M2PD", coordinator.newScope(), deleted::complete);
        assertTrue(deleted.join().ok());
        assertFalse(deleted.join().value().alreadyGone());
        assertEquals(1, firstDeletes.get());
        assertEquals(0, secondDeletes.get());

        // 404 の時も alreadyGone=true で一覧から外す
        ledger.add(new ShareLedger.Entry("K7QXM2PD", "tok123", baseUrl, 1, "minecraft:overworld", 10, 20));
        CompletableFuture<ShareResult<ShareCoordinator.DeleteOutcome>> gone = new CompletableFuture<>();
        coordinator.deleteShare("K7QX-M2PD", coordinator.newScope(), gone::complete);
        assertTrue(gone.join().ok());
        assertTrue(gone.join().value().alreadyGone());
        assertTrue(ledger.list().isEmpty());
    }

    @Test
    void 台帳が壊れている間は書き出しを止め_通信しない() throws IOException {
        Files.writeString(dir.resolve(ShareLedger.FILE_NAME), "{broken", StandardCharsets.UTF_8);
        AtomicInteger hits = new AtomicInteger();
        server.createContext("/v1/shares", ex -> {
            hits.incrementAndGet();
            send(ex, 201, "{}");
        });
        coordinator.grantConsent();

        CompletableFuture<ShareResult<ShareCoordinator.ExportOutcome>> exp = new CompletableFuture<>();
        coordinator.exportMemos(List.of(memo("a", 0, 0)), "minecraft:overworld", coordinator.newScope(), exp::complete);
        assertEquals(ShareFailure.LEDGER_BROKEN, exp.join().failure());
        assertEquals(0, hits.get());

        CompletableFuture<ShareCoordinator.LedgerState> state = new CompletableFuture<>();
        coordinator.listShares(state::complete);
        assertEquals(ShareLedger.ReadStatus.BROKEN, state.join().status());
    }

    @Test
    void 台帳記録に失敗してもコードは返してrecordedFalseとし_ゲーム中は消せる() throws IOException {
        ExecutorService failingIo = Executors.newSingleThreadExecutor();
        server.createContext("/v1/shares", ex -> {
            if ("POST".equals(ex.getRequestMethod())) {
                send(ex, 201, "{\"code\":\"K7QXM2PD\",\"deleteToken\":\"tok\",\"memoCount\":1,\"createdAt\":1,\"expiresAt\":2}");
            } else if ("DELETE".equals(ex.getRequestMethod())) {
                send(ex, 204, null);
            }
        });
        Path readonlyTarget = dir.resolve("missing_parent").resolve("shares.json");
        // missing_parent をファイルにして createDirectories を必ず失敗させる
        Files.writeString(dir.resolve("missing_parent"), "block", StandardCharsets.UTF_8);
        ShareLedger badLedger = new ShareLedger(readonlyTarget);
        ShareCoordinator c = new ShareCoordinator(
                new ShareClient(Duration.ofSeconds(3), 1024 * 1024),
                badLedger,
                Runnable::run,
                failingIo,
                settings::get,
                settings::set,
                () -> "0.6.0",
                context::get,
                memos -> controller.addImported(memos) != null);
        c.grantConsent();
        try {
            CompletableFuture<ShareResult<ShareCoordinator.ExportOutcome>> exp = new CompletableFuture<>();
            c.exportMemos(List.of(memo("a", 0, 0)), "minecraft:overworld", c.newScope(), exp::complete);
            assertTrue(exp.join().ok());
            assertFalse(exp.join().value().recorded());
            assertEquals("K7QXM2PD", exp.join().value().entry().code());

            // ゲームを閉じるまでは「自分のコード」に出て削除もできる
            CompletableFuture<ShareCoordinator.LedgerState> listed = new CompletableFuture<>();
            c.listShares(listed::complete);
            assertEquals(1, listed.join().entries().size());
            CompletableFuture<ShareResult<ShareCoordinator.DeleteOutcome>> del = new CompletableFuture<>();
            c.deleteShare("K7QXM2PD", c.newScope(), del::complete);
            assertTrue(del.join().ok());
            CompletableFuture<ShareCoordinator.LedgerState> after = new CompletableFuture<>();
            c.listShares(after::complete);
            assertTrue(after.join().entries().isEmpty());
        } finally {
            failingIo.shutdownNow();
        }
    }

    @Test
    void 書き出し中に画面を閉じても背景通知へ届く() {
        CompletableFuture<Void> gate = new CompletableFuture<>();
        server.createContext("/v1/shares", ex -> {
            gate.join();
            send(ex, 201, "{\"code\":\"K7QXM2PD\",\"deleteToken\":\"tok\",\"memoCount\":1,\"createdAt\":1,\"expiresAt\":2}");
        });
        CompletableFuture<ShareCoordinator.ExportOutcome> bg = new CompletableFuture<>();
        coordinator.setBackgroundExportListener(new ShareCoordinator.BackgroundExportListener() {
            @Override
            public void onExported(ShareCoordinator.ExportOutcome outcome) {
                bg.complete(outcome);
            }

            @Override
            public void onExportFailed(ShareResult<ShareCoordinator.ExportOutcome> failure) {
                bg.completeExceptionally(new AssertionError("should succeed"));
            }
        });
        coordinator.grantConsent();
        ShareCoordinator.Scope scope = coordinator.newScope();
        AtomicBoolean screenCallback = new AtomicBoolean();
        coordinator.exportMemos(List.of(memo("a", 0, 0)), "minecraft:overworld", scope,
                res -> screenCallback.set(true));
        scope.close();
        gate.complete(null);

        assertEquals("K7QXM2PD", bg.join().entry().code());
        assertFalse(screenCallback.get());
        assertEquals(1, ledger.list().size());
    }

    @Test
    void 下見からの取り込みは全件か0件で1回の元に戻すで全件消える() {
        Memo m1 = memo("村", 10, 20);
        Memo m2 = memo("港", 30, 40);
        String payload = ShareFormat.toJson("minecraft:overworld", "0.6.0", List.of(m1, m2));
        server.createContext("/v1/shares/K7QXM2PD", ex ->
                send(ex, 200, "{\"code\":\"K7QXM2PD\",\"memoCount\":2,\"createdAt\":1,\"expiresAt\":2,\"payload\":"
                        + payload + "}"));

        ShareCoordinator.Scope scope = coordinator.newScope();
        CompletableFuture<ShareResult<ShareCoordinator.ImportPreview>> prev = new CompletableFuture<>();
        coordinator.previewImport("ｋ７ｑｘ－ｍ２ｐｄ", scope, prev::complete);
        assertTrue(prev.join().ok());
        ShareCoordinator.ImportPreview preview = prev.join().value();

        // 保存に失敗したら 0 件のまま
        repo.failAddAll = true;
        ShareResult<Integer> failed = coordinator.applyImport(preview, scope);
        assertEquals(ShareFailure.SAVE_FAILED, failed.failure());
        assertTrue(repo.list.isEmpty());

        repo.failAddAll = false;
        ShareResult<Integer> applied = coordinator.applyImport(preview, scope);
        assertTrue(applied.ok());
        assertEquals(2, applied.value());
        assertEquals(2, repo.list.size());
        assertNotEquals(m1.id(), repo.list.get(0).id());

        assertTrue(controller.undo());
        assertTrue(repo.list.isEmpty());
        assertTrue(controller.redo());
        assertEquals(2, repo.list.size());
    }

    @Test
    void 通信中に画面を閉じた結果はonDoneを呼ばず_ディメンション変更はCONTEXT_CHANGEDで返す() {
        Memo m1 = memo("村", 10, 20);
        String payload = ShareFormat.toJson("minecraft:overworld", "0.6.0", List.of(m1));
        AtomicReference<CompletableFuture<Void>> gate = new AtomicReference<>(new CompletableFuture<>());
        server.createContext("/v1/shares/K7QXM2PD", ex -> {
            gate.get().join();
            send(ex, 200, "{\"code\":\"K7QXM2PD\",\"memoCount\":1,\"createdAt\":1,\"expiresAt\":2,\"payload\":"
                    + payload + "}");
        });

        // 閉じた scope の onDone は呼ばない（次の画面の busy を解かない）
        ShareCoordinator.Scope closing = coordinator.newScope();
        AtomicBoolean closedCalled = new AtomicBoolean();
        int before = mainThreadCalls.get();
        coordinator.previewImport("K7QXM2PD", closing, res -> closedCalled.set(true));
        closing.close();
        gate.get().complete(null);
        awaitTrue(() -> mainThreadCalls.get() > before);
        assertFalse(closedCalled.get());

        // ディメンション変化は開いたままの画面へ CONTEXT_CHANGED で返す
        gate.set(new CompletableFuture<>());
        ShareCoordinator.Scope open = coordinator.newScope();
        CompletableFuture<ShareResult<ShareCoordinator.ImportPreview>> r2 = new CompletableFuture<>();
        coordinator.previewImport("K7QXM2PD", open, r2::complete);
        context.set(new ShareCoordinator.ShareContext("world-a", "minecraft:the_nether", 1L, true));
        gate.get().complete(null);
        assertEquals(ShareFailure.CONTEXT_CHANGED, r2.join().failure());
        assertTrue(repo.list.isEmpty());
    }

    @Test
    void 書き出し進行中フラグと台帳リスナーと閉じた後の削除が動く() {
        CompletableFuture<Void> gate = new CompletableFuture<>();
        CompletableFuture<Void> deleteGate = new CompletableFuture<>();
        server.createContext("/v1/shares", ex -> {
            if ("POST".equals(ex.getRequestMethod())) {
                gate.join();
                send(ex, 201, "{\"code\":\"K7QXM2PD\",\"deleteToken\":\"tok\",\"memoCount\":1,\"createdAt\":1,\"expiresAt\":2}");
            } else if ("DELETE".equals(ex.getRequestMethod())) {
                deleteGate.join();
                send(ex, 204, null);
            }
        });
        AtomicInteger ledgerEvents = new AtomicInteger();
        coordinator.addLedgerListener(ledgerEvents::incrementAndGet);
        coordinator.grantConsent();

        ShareCoordinator.Scope s1 = coordinator.newScope();
        CompletableFuture<ShareResult<ShareCoordinator.ExportOutcome>> first = new CompletableFuture<>();
        coordinator.exportMemos(List.of(memo("a", 0, 0)), "minecraft:overworld", s1, first::complete);
        assertTrue(coordinator.isExportInFlight());
        // 二重送信は無視される
        AtomicBoolean secondCalled = new AtomicBoolean();
        coordinator.exportMemos(List.of(memo("b", 0, 0)), "minecraft:overworld", s1, r -> secondCalled.set(true));
        assertFalse(secondCalled.get());
        gate.complete(null);
        assertTrue(first.join().ok());
        assertFalse(coordinator.isExportInFlight());
        assertTrue(ledgerEvents.get() >= 1);

        // 削除中に画面を閉じても onDone は呼ばず台帳から外す
        ShareCoordinator.Scope s2 = coordinator.newScope();
        AtomicBoolean deleteCallback = new AtomicBoolean();
        int eventsBeforeDelete = ledgerEvents.get();
        coordinator.deleteShare("K7QXM2PD", s2, r -> deleteCallback.set(true));
        s2.close();
        deleteGate.complete(null);
        awaitTrue(() -> ledgerEvents.get() > eventsBeforeDelete);
        assertFalse(deleteCallback.get());
        assertTrue(ledger.list().isEmpty());
    }

    @Test
    void 閉じた後に書き出しが失敗しても進行中が解けて通知が届く() {
        CompletableFuture<Void> gate = new CompletableFuture<>();
        server.createContext("/v1/shares", ex -> {
            gate.join();
            send(ex, 503, "{\"error\":\"unavailable\"}");
        });
        CompletableFuture<Boolean> inFlightAtNotice = new CompletableFuture<>();
        coordinator.addLedgerListener(() -> inFlightAtNotice.complete(coordinator.isExportInFlight()));
        coordinator.grantConsent();

        ShareCoordinator.Scope scope = coordinator.newScope();
        AtomicBoolean called = new AtomicBoolean();
        coordinator.exportMemos(List.of(memo("a", 0, 0)), "minecraft:overworld", scope, r -> called.set(true));
        assertTrue(coordinator.isExportInFlight());
        scope.close();
        gate.complete(null);
        assertFalse(inFlightAtNotice.orTimeout(5, java.util.concurrent.TimeUnit.SECONDS).join());
        assertFalse(called.get());
    }
}
