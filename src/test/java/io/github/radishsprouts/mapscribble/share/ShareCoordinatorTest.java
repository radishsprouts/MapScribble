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
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
        public void update(Memo memo) {
        }

        @Override
        public void remove(UUID id) {
            list.removeIf(m -> m.id().equals(id));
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
    private String baseUrl;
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
        ioExecutor = Executors.newSingleThreadExecutor();
        repo = new FakeRepo();
        DrawingState state = new DrawingState();
        state.setModeOn(true);
        controller = new DrawingController(state, () -> repo);
        settings = new AtomicReference<>(new ShareSettings(baseUrl, true, false));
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
                memos -> {
                    controller.addAll(memos);
                    return true;
                });
    }

    @AfterEach
    void tearDown() {
        ioExecutor.shutdownNow();
        server.stop(0);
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
    void 未同意なら書き出しを断り_同意後は台帳に保存して削除できる() {
        CompletableFuture<ShareResult<ShareLedger.Entry>> refused = new CompletableFuture<>();
        coordinator.exportMemos(List.of(memo("a", 0, 0)), "minecraft:overworld", coordinator.newScope(),
                refused::complete);
        assertEquals(ShareFailure.CONSENT_REQUIRED, refused.join().failure());

        server.createContext("/v1/shares", ex -> {
            if ("POST".equals(ex.getRequestMethod())) {
                send(ex, 201, "{\"code\":\"K7QXM2PD\",\"deleteToken\":\"tok123\",\"memoCount\":1,\"createdAt\":10,\"expiresAt\":20}");
            } else if ("DELETE".equals(ex.getRequestMethod())) {
                send(ex, 204, null);
            } else {
                send(ex, 404, "{}");
            }
        });

        coordinator.grantConsent();
        assertTrue(coordinator.hasConsent());

        CompletableFuture<ShareResult<ShareLedger.Entry>> exported = new CompletableFuture<>();
        coordinator.exportMemos(List.of(memo("a", 0, 0)), "minecraft:overworld", coordinator.newScope(),
                exported::complete);
        assertTrue(exported.join().ok());
        assertEquals("K7QXM2PD", exported.join().value().code());

        CompletableFuture<List<ShareLedger.Entry>> listed = new CompletableFuture<>();
        coordinator.listShares(listed::complete);
        assertEquals(1, listed.join().size());

        CompletableFuture<ShareResult<Void>> deleted = new CompletableFuture<>();
        coordinator.deleteShare("K7QX-M2PD", coordinator.newScope(), deleted::complete);
        assertTrue(deleted.join().ok());
        assertTrue(ledger.list().isEmpty());
        assertTrue(mainThreadCalls.get() >= 3);
    }

    @Test
    void 共有オフでは一切通信しない() {
        AtomicInteger hits = new AtomicInteger();
        server.createContext("/v1/shares", ex -> {
            hits.incrementAndGet();
            send(ex, 200, "{}");
        });
        settings.set(new ShareSettings(baseUrl, false, true));

        CompletableFuture<ShareResult<ShareLedger.Entry>> exp = new CompletableFuture<>();
        coordinator.exportMemos(List.of(memo("a", 0, 0)), "minecraft:overworld", coordinator.newScope(), exp::complete);
        assertEquals(ShareFailure.DISABLED, exp.join().failure());

        CompletableFuture<ShareResult<ShareCoordinator.ImportPreview>> prev = new CompletableFuture<>();
        coordinator.previewImport("K7QXM2PD", coordinator.newScope(), prev::complete);
        assertEquals(ShareFailure.DISABLED, prev.join().failure());

        CompletableFuture<ShareResult<Void>> del = new CompletableFuture<>();
        coordinator.deleteShare("K7QXM2PD", coordinator.newScope(), del::complete);
        assertEquals(ShareFailure.DISABLED, del.join().failure());
        assertEquals(0, hits.get());
    }

    @Test
    void 下見からの取り込みは1回の元に戻すで全件消える() {
        Memo m1 = memo("村", 10, 20);
        Memo m2 = memo("港", 30, 40);
        String payload = ShareFormat.toJson("minecraft:overworld", "0.6.0", List.of(m1, m2));
        server.createContext("/v1/shares/K7QXM2PD", ex ->
                send(ex, 200, "{\"code\":\"K7QXM2PD\",\"memoCount\":2,\"createdAt\":1,\"expiresAt\":2,\"payload\":"
                        + payload + "}"));

        ShareCoordinator.Scope scope = coordinator.newScope();
        CompletableFuture<ShareResult<ShareCoordinator.ImportPreview>> prev = new CompletableFuture<>();
        coordinator.previewImport("k7qx-m2pd", scope, prev::complete);
        assertTrue(prev.join().ok());
        ShareCoordinator.ImportPreview preview = prev.join().value();
        assertEquals(2, preview.memoCount());
        assertEquals("minecraft:overworld", preview.dimension());

        ShareResult<Integer> applied = coordinator.applyImport(preview, scope);
        assertTrue(applied.ok());
        assertEquals(2, applied.value());
        assertEquals(2, repo.list.size());
        assertNotEquals(m1.id(), repo.list.get(0).id());
        assertNotEquals(m2.id(), repo.list.get(1).id());

        assertTrue(controller.undo());
        assertTrue(repo.list.isEmpty());
        assertTrue(controller.redo());
        assertEquals(2, repo.list.size());
    }

    @Test
    void 通信中に画面を閉じるかディメンションが変わったら取り込まない() {
        Memo m1 = memo("村", 10, 20);
        String payload = ShareFormat.toJson("minecraft:overworld", "0.6.0", List.of(m1));
        server.createContext("/v1/shares/K7QXM2PD", ex -> {
            try {
                Thread.sleep(150);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            send(ex, 200, "{\"code\":\"K7QXM2PD\",\"memoCount\":1,\"createdAt\":1,\"expiresAt\":2,\"payload\":"
                    + payload + "}");
        });

        // 画面閉鎖
        ShareCoordinator.Scope closing = coordinator.newScope();
        CompletableFuture<ShareResult<ShareCoordinator.ImportPreview>> r1 = new CompletableFuture<>();
        coordinator.previewImport("K7QXM2PD", closing, r1::complete);
        closing.close();
        assertEquals(ShareFailure.CONTEXT_CHANGED, r1.join().failure());

        // ディメンション変化
        ShareCoordinator.Scope open = coordinator.newScope();
        CompletableFuture<ShareResult<ShareCoordinator.ImportPreview>> r2 = new CompletableFuture<>();
        coordinator.previewImport("K7QXM2PD", open, r2::complete);
        context.set(new ShareCoordinator.ShareContext("world-a", "minecraft:the_nether", 1L, true));
        assertEquals(ShareFailure.CONTEXT_CHANGED, r2.join().failure());

        // 下見後に保存先が変わった時の applyImport も拒否
        ShareCoordinator.ShareContext origin = new ShareCoordinator.ShareContext("world-a", "minecraft:overworld", 1L, true);
        ShareCoordinator.ImportPreview preview = new ShareCoordinator.ImportPreview(
                "K7QXM2PD", "minecraft:overworld", "0.6.0", 1, null, 1, 2, List.of(m1), origin);
        assertFalse(coordinator.applyImport(preview, open).ok());
        assertEquals(ShareFailure.CONTEXT_CHANGED, coordinator.applyImport(preview, open).failure());
        assertTrue(repo.list.isEmpty());
    }
}
