package io.github.radishsprouts.mapscribble.share;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.radishsprouts.mapscribble.model.MapPoint;
import io.github.radishsprouts.mapscribble.model.Memo;
import io.github.radishsprouts.mapscribble.model.MemoKind;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ShareClientTest {
    private HttpServer server;
    private String baseUrl;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private static Memo sampleMemo() {
        return new Memo(UUID.randomUUID(), MemoKind.TEXT, List.of(new MapPoint(1, 2)), 0xFFFFFF, 2, 0.3f,
                "こんにちは", 0.75f, true,
                Instant.parse("2026-10-20T01:02:03Z"), Instant.parse("2026-10-20T01:02:03Z"));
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
    void 接続先はhttpsかループバックのhttpだけ許可する() {
        assertEquals("https://mapscribble.kaiware.games",
                ShareClient.validateEndpoint("https://mapscribble.kaiware.games/"));
        assertEquals("http://localhost:8787", ShareClient.validateEndpoint("http://localhost:8787/"));
        assertEquals("http://127.0.0.1:8787", ShareClient.validateEndpoint("http://127.0.0.1:8787"));
        assertEquals("http://[::1]:8787", ShareClient.validateEndpoint("http://[::1]:8787/"));
        assertNull(ShareClient.validateEndpoint("http://example.com"));
        assertNull(ShareClient.validateEndpoint("ftp://localhost"));
        assertNull(ShareClient.validateEndpoint("https://example.com?x=1"));
        assertNull(ShareClient.validateEndpoint(""));
    }

    @Test
    void 作成_取得_削除が成功する() {
        Memo memo = sampleMemo();
        String payloadJson = ShareFormat.toJson("minecraft:overworld", "0.6.0", List.of(memo));
        AtomicReference<String> receivedToken = new AtomicReference<>();

        server.createContext("/v1/shares", ex -> {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            if ("POST".equals(method) && "/v1/shares".equals(path)) {
                send(ex, 201, "{\"code\":\"K7QXM2PD\",\"deleteToken\":\"secret-token\",\"memoCount\":1,\"createdAt\":100,\"expiresAt\":200}");
            } else if ("GET".equals(method) && "/v1/shares/K7QXM2PD".equals(path)) {
                send(ex, 200, "{\"code\":\"K7QXM2PD\",\"memoCount\":1,\"createdAt\":100,\"expiresAt\":200,\"payload\":"
                        + payloadJson + "}");
            } else if ("DELETE".equals(method) && "/v1/shares/K7QXM2PD".equals(path)) {
                receivedToken.set(ex.getRequestHeaders().getFirst("X-Delete-Token"));
                send(ex, 204, null);
            } else {
                send(ex, 404, "{\"error\":{\"code\":\"not_found\",\"message\":\"none\"}}");
            }
        });

        ShareClient client = new ShareClient(Duration.ofSeconds(3), 1024 * 1024);

        ShareResult<ShareClient.CreatedShare> created = client.create(baseUrl, payloadJson).join();
        assertTrue(created.ok());
        assertEquals("K7QXM2PD", created.value().code());
        assertEquals("secret-token", created.value().deleteToken());
        assertFalse(created.value().toString().contains("secret-token"));
        assertFalse(created.value().toString().contains("K7QXM2PD"));

        ShareResult<ShareClient.FetchedShare> fetched = client.fetch(baseUrl, "k7qx-m2pd").join();
        assertTrue(fetched.ok());
        assertEquals("K7QXM2PD", fetched.value().code());
        assertFalse(fetched.value().toString().contains("K7QXM2PD"));
        assertEquals(1, fetched.value().payload().memos().size());
        assertNotEquals(memo.id(), fetched.value().payload().memos().get(0).id());

        ShareResult<Void> deleted = client.delete(baseUrl, "K7QX-M2PD", "secret-token").join();
        assertTrue(deleted.ok());
        assertEquals("secret-token", receivedToken.get());
    }

    @Test
    void サーバーの各エラーコードを理由の列挙へ写す() {
        record Case(int status, String code, ShareFailure expected) {
        }
        List<Case> cases = List.of(
                new Case(400, "bad_request", ShareFailure.BAD_REQUEST),
                new Case(400, "unsupported_format", ShareFailure.UNSUPPORTED_FORMAT),
                new Case(403, "forbidden", ShareFailure.FORBIDDEN),
                new Case(404, "not_found", ShareFailure.NOT_FOUND),
                new Case(413, "too_large", ShareFailure.TOO_LARGE),
                new Case(429, "rate_limited", ShareFailure.RATE_LIMITED),
                new Case(503, "unavailable", ShareFailure.UNAVAILABLE));

        AtomicReference<Case> current = new AtomicReference<>();
        server.createContext("/v1/shares/K7QXM2PD", ex -> {
            Case c = current.get();
            send(ex, c.status(), "{\"error\":{\"code\":\"" + c.code() + "\",\"message\":\"msg\"}}");
        });

        ShareClient client = new ShareClient(Duration.ofSeconds(3), 1024 * 1024);
        for (Case c : cases) {
            current.set(c);
            ShareResult<ShareClient.FetchedShare> r = client.fetch(baseUrl, "K7QXM2PD").join();
            assertFalse(r.ok(), c.code());
            assertEquals(c.expected(), r.failure(), c.code());
        }
    }

    @Test
    void リダイレクトは追わず失敗にする() {
        server.createContext("/v1/shares/K7QXM2PD", ex -> {
            ex.getResponseHeaders().set("Location", baseUrl + "/other");
            send(ex, 302, "");
        });
        ShareClient client = new ShareClient(Duration.ofSeconds(3), 1024 * 1024);
        ShareResult<ShareClient.FetchedShare> r = client.fetch(baseUrl, "K7QXM2PD").join();
        assertFalse(r.ok());
        assertEquals(ShareFailure.INVALID_RESPONSE, r.failure());
    }

    @Test
    void 壊れた応答JSONはINVALID_RESPONSEになる() {
        server.createContext("/v1/shares/K7QXM2PD", ex -> send(ex, 200, "{broken"));
        ShareClient client = new ShareClient(Duration.ofSeconds(3), 1024 * 1024);
        ShareResult<ShareClient.FetchedShare> r = client.fetch(baseUrl, "K7QXM2PD").join();
        assertEquals(ShareFailure.INVALID_RESPONSE, r.failure());
    }

    @Test
    void タイムアウトはNETWORKになる() {
        server.createContext("/v1/shares/K7QXM2PD", ex -> {
            try {
                Thread.sleep(600);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            send(ex, 200, "{}");
        });
        ShareClient client = new ShareClient(Duration.ofMillis(150), 1024 * 1024);
        ShareResult<ShareClient.FetchedShare> r = client.fetch(baseUrl, "K7QXM2PD").join();
        assertFalse(r.ok());
        assertEquals(ShareFailure.NETWORK, r.failure());
    }

    @Test
    void 本文の途中で止まるサーバーも全体タイムアウトで打ち切る() {
        server.createContext("/v1/shares/K7QXM2PD", ex -> {
            ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            ex.sendResponseHeaders(200, 100);
            OutputStream out = ex.getResponseBody();
            out.write("{\"partial\":".getBytes(StandardCharsets.UTF_8));
            out.flush();
            try {
                Thread.sleep(800);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            ex.close();
        });
        long startNs = System.nanoTime();
        ShareClient client = new ShareClient(Duration.ofMillis(150), 1024 * 1024);
        ShareResult<ShareClient.FetchedShare> r = client.fetch(baseUrl, "K7QXM2PD").join();
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
        assertFalse(r.ok());
        assertEquals(ShareFailure.NETWORK, r.failure());
        assertTrue(elapsedMs < 1000L, "elapsedMs=" + elapsedMs);
    }

    @Test
    void 大きすぎる応答は打ち切ってTOO_LARGEになる() {
        String big = "x".repeat(4096);
        server.createContext("/v1/shares/K7QXM2PD", ex -> send(ex, 200, big));
        ShareClient client = new ShareClient(Duration.ofSeconds(3), 1024);
        ShareResult<ShareClient.FetchedShare> r = client.fetch(baseUrl, "K7QXM2PD").join();
        assertFalse(r.ok());
        assertEquals(ShareFailure.TOO_LARGE, r.failure());
        assertNotNull(r.detail());
    }
}
