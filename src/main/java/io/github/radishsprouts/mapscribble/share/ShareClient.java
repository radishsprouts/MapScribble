package io.github.radishsprouts.mapscribble.share;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.Flow;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 共有 API（{@code /v1/shares}）と非同期通信するクライアント。Minecraft に依存しない。
 *
 * <p>{@link HttpClient} は最初の通信時に 1 つだけ作って使い回す。起動時の通信やポーリングは行わない。
 * リダイレクトは追わず、応答本文が 1MB を超えたらその時点で受信を打ち切る。
 * 共有コード・deleteToken・URL はログや例外メッセージへ出さない。
 */
public final class ShareClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("mapscribble");
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);
    public static final int MAX_RESPONSE_BYTES = 1024 * 1024;
    private static final String HEADER_DELETE_TOKEN = "X-Delete-Token";
    /** 接続〜本文受信の全体タイムアウトを数えるデーモンスレッド。 */
    private static final ScheduledExecutorService TIMEOUT_SCHEDULER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "MapScribble-ShareTimeout");
        t.setDaemon(true);
        return t;
    });

    private final Duration timeout;
    private final int maxResponseBytes;
    private volatile HttpClient httpClient;

    /** {@code POST /v1/shares} の成功応答。共有コードと削除トークンを {@link #toString()} に出さない。 */
    public record CreatedShare(String code, String deleteToken, int memoCount, long createdAt, long expiresAt) {
        @Override
        public String toString() {
            return "CreatedShare[code=***, deleteToken=***, memoCount=" + memoCount
                    + ", createdAt=" + createdAt + ", expiresAt=" + expiresAt + "]";
        }
    }

    /** {@code GET /v1/shares/:code} の成功応答。共有コードを {@link #toString()} に出さない。 */
    public record FetchedShare(String code, int memoCount, long createdAt, long expiresAt,
            ShareFormat.SharePayload payload) {
        @Override
        public String toString() {
            return "FetchedShare[code=***, memoCount=" + memoCount
                    + ", createdAt=" + createdAt + ", expiresAt=" + expiresAt + "]";
        }
    }

    public ShareClient() {
        this(DEFAULT_TIMEOUT, MAX_RESPONSE_BYTES);
    }

    /** 試験でタイムアウトや応答サイズ上限を短くするためのコンストラクタ。 */
    public ShareClient(Duration timeout, int maxResponseBytes) {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout は正の長さが必要");
        }
        if (maxResponseBytes <= 0) {
            throw new IllegalArgumentException("maxResponseBytes は正の値が必要");
        }
        this.timeout = timeout;
        this.maxResponseBytes = maxResponseBytes;
    }

    /** 共有 JSON をアップロードする（{@code POST /v1/shares}）。 */
    public CompletableFuture<ShareResult<CreatedShare>> create(String endpoint, String payloadJson) {
        String baseUrl = validateEndpoint(endpoint);
        if (baseUrl == null) {
            return completedError(ShareFailure.BAD_REQUEST, "invalid_endpoint");
        }
        if (payloadJson == null || payloadJson.isBlank()) {
            return completedError(ShareFailure.BAD_REQUEST, "empty_body");
        }
        byte[] bodyBytes = payloadJson.getBytes(StandardCharsets.UTF_8);
        if (bodyBytes.length > ShareFormat.MAX_PAYLOAD_BYTES) {
            return completedError(ShareFailure.TOO_LARGE, "request_too_large");
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/v1/shares"))
                .timeout(timeout)
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(bodyBytes))
                .build();
        return send(request).thenApply(resp -> {
            if (!resp.ok()) {
                return resp.propagateFailure();
            }
            HttpResult http = resp.value();
            if (http.statusCode() != 201 && http.statusCode() != 200) {
                return mapErrorResponse(http.statusCode(), http.body());
            }
            return parseCreated(http.body());
        });
    }

    /** 共有コードからメモを取得する（{@code GET /v1/shares/:code}）。 */
    public CompletableFuture<ShareResult<FetchedShare>> fetch(String endpoint, String rawCode) {
        String baseUrl = validateEndpoint(endpoint);
        if (baseUrl == null) {
            return completedError(ShareFailure.BAD_REQUEST, "invalid_endpoint");
        }
        String code = ShareCode.normalize(rawCode);
        if (code == null) {
            return completedError(ShareFailure.BAD_REQUEST, "invalid_code");
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/v1/shares/" + code))
                .timeout(timeout)
                .header("Accept", "application/json")
                .GET()
                .build();
        return send(request).thenApply(resp -> {
            if (!resp.ok()) {
                return resp.propagateFailure();
            }
            HttpResult http = resp.value();
            if (http.statusCode() != 200) {
                return mapErrorResponse(http.statusCode(), http.body());
            }
            return parseFetched(http.body());
        });
    }

    /** 共有コードを削除する（{@code DELETE /v1/shares/:code}）。2xx は本文が読めなくても成功として扱う。 */
    public CompletableFuture<ShareResult<Void>> delete(String endpoint, String rawCode, String deleteToken) {
        String baseUrl = validateEndpoint(endpoint);
        if (baseUrl == null) {
            return completedError(ShareFailure.BAD_REQUEST, "invalid_endpoint");
        }
        String code = ShareCode.normalize(rawCode);
        if (code == null) {
            return completedError(ShareFailure.BAD_REQUEST, "invalid_code");
        }
        if (deleteToken == null || deleteToken.isBlank() || containsControlChar(deleteToken)) {
            return completedError(ShareFailure.FORBIDDEN, "invalid_token");
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/v1/shares/" + code))
                .timeout(timeout)
                .header(HEADER_DELETE_TOKEN, deleteToken)
                .header("Accept", "application/json")
                .DELETE()
                .build();
        return send(request).thenApply(resp -> {
            if (!resp.ok()) {
                return resp.propagateFailure();
            }
            HttpResult http = resp.value();
            if (http.statusCode() >= 200 && http.statusCode() < 300) {
                return ShareResult.success(null);
            }
            return mapErrorResponse(http.statusCode(), http.body());
        });
    }

    /**
     * 接続先の URL を検証・正規化（末尾の {@code /} を除去）する。
     * https のみ許可（ただし {@code localhost}・{@code 127.0.0.1}・{@code [::1]} は http も可）。不正なら null。
     */
    public static String validateEndpoint(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = ShareSettings.normalizeEndpoint(raw);
        if (trimmed.isEmpty()) {
            return null;
        }
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException e) {
            return null;
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null || host.isBlank()) {
            return null;
        }
        if (uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            return null;
        }
        String lowerScheme = scheme.toLowerCase(Locale.ROOT);
        if ("https".equals(lowerScheme)) {
            return trimmed;
        }
        if ("http".equals(lowerScheme) && isLoopbackHost(host)) {
            return trimmed;
        }
        return null;
    }

    /** 同意画面や説明に表示するホスト名を取り出す。 */
    public static String hostOf(String endpoint) {
        String normalized = ShareSettings.normalizeEndpoint(endpoint);
        try {
            URI uri = new URI(normalized);
            String host = uri.getHost();
            if (host != null && !host.isBlank()) {
                return uri.getPort() > 0 ? host + ":" + uri.getPort() : host;
            }
        } catch (URISyntaxException ignored) {
            // 下で元の文字列を返す
        }
        return normalized;
    }

    private static boolean isLoopbackHost(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        return "localhost".equals(h) || "127.0.0.1".equals(h) || "::1".equals(h);
    }

    private static boolean containsControlChar(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                return true;
            }
        }
        return false;
    }

    private HttpClient client() {
        HttpClient existing = httpClient;
        if (existing != null) {
            return existing;
        }
        synchronized (this) {
            if (httpClient == null) {
                httpClient = HttpClient.newBuilder()
                        .connectTimeout(timeout)
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build();
            }
            return httpClient;
        }
    }

    private CompletableFuture<ShareResult<HttpResult>> send(HttpRequest request) {
        AtomicReference<LimitedBodySubscriber> subscriberRef = new AtomicReference<>();
        CompletableFuture<ShareResult<HttpResult>> out = new CompletableFuture<>();
        try {
            CompletableFuture<HttpResponse<byte[]>> httpFuture = client()
                    .sendAsync(request, info -> {
                        LimitedBodySubscriber sub = new LimitedBodySubscriber(maxResponseBytes);
                        subscriberRef.set(sub);
                        return sub;
                    });
            // HttpRequest.timeout はヘッダ受信後の本文途中の停止で効かない経路があるため、全体を打ち切る
            ScheduledFuture<?> timer = TIMEOUT_SCHEDULER.schedule(() -> {
                LimitedBodySubscriber sub = subscriberRef.get();
                if (sub != null) {
                    sub.cancelForTimeout();
                }
                httpFuture.cancel(true);
                if (out.complete(ShareResult.error(ShareFailure.NETWORK, "timeout"))) {
                    LOGGER.warn("MapScribble: 共有サーバーへの通信が時間切れになった");
                }
            }, Math.max(1L, timeout.toMillis()), TimeUnit.MILLISECONDS);
            httpFuture.whenComplete((response, error) -> {
                timer.cancel(false);
                if (out.isDone()) {
                    return;
                }
                if (error != null) {
                    out.complete(mapThrowable(error));
                } else {
                    out.complete(ShareResult.success(new HttpResult(response.statusCode(),
                            new String(response.body(), StandardCharsets.UTF_8))));
                }
            });
            return out;
        } catch (RuntimeException e) {
            // URL・コード・トークンを含めないようクラス名だけをログと detail に置く
            LOGGER.warn("MapScribble: 共有サーバーへの通信に失敗した（{}）", e.getClass().getSimpleName());
            return completedError(ShareFailure.NETWORK, e.getClass().getSimpleName());
        }
    }

    private static ShareResult<HttpResult> mapThrowable(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof BodyTooLargeException) {
            LOGGER.warn("MapScribble: 共有サーバーの応答が上限サイズを超えた");
            return ShareResult.error(ShareFailure.TOO_LARGE, "response_too_large");
        }
        if (cause instanceof BodyTimeoutException) {
            LOGGER.warn("MapScribble: 共有サーバーの本文受信が時間切れになった");
            return ShareResult.error(ShareFailure.NETWORK, "timeout");
        }
        String name = cause.getClass().getSimpleName();
        LOGGER.warn("MapScribble: 共有サーバーへの通信に失敗した（{}）", name);
        return ShareResult.error(ShareFailure.NETWORK, name);
    }

    private static <T> ShareResult<T> mapErrorResponse(int statusCode, String body) {
        LOGGER.warn("MapScribble: 共有サーバーからエラー応答（HTTP {}）", statusCode);
        if (statusCode >= 300 && statusCode < 400) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "http_" + statusCode);
        }
        String errorCode = readServerErrorCode(body);
        if (errorCode != null) {
            return switch (errorCode) {
                case "bad_request" -> ShareResult.error(ShareFailure.BAD_REQUEST, "http_" + statusCode);
                case "unsupported_format" -> ShareResult.error(ShareFailure.UNSUPPORTED_FORMAT, "http_" + statusCode);
                case "forbidden" -> ShareResult.error(ShareFailure.FORBIDDEN, "http_" + statusCode);
                case "not_found" -> ShareResult.error(ShareFailure.NOT_FOUND, "http_" + statusCode);
                case "too_large" -> ShareResult.error(ShareFailure.TOO_LARGE, "http_" + statusCode);
                case "rate_limited" -> ShareResult.error(ShareFailure.RATE_LIMITED, "http_" + statusCode);
                case "unavailable" -> ShareResult.error(ShareFailure.UNAVAILABLE, "http_" + statusCode);
                default -> fallbackByStatus(statusCode);
            };
        }
        return fallbackByStatus(statusCode);
    }

    private static <T> ShareResult<T> fallbackByStatus(int statusCode) {
        if (statusCode == 400) {
            return ShareResult.error(ShareFailure.BAD_REQUEST, "http_400");
        }
        if (statusCode == 403) {
            return ShareResult.error(ShareFailure.FORBIDDEN, "http_403");
        }
        if (statusCode == 404) {
            return ShareResult.error(ShareFailure.NOT_FOUND, "http_404");
        }
        if (statusCode == 413) {
            return ShareResult.error(ShareFailure.TOO_LARGE, "http_413");
        }
        if (statusCode == 429) {
            return ShareResult.error(ShareFailure.RATE_LIMITED, "http_429");
        }
        if (statusCode >= 500 && statusCode < 600) {
            return ShareResult.error(ShareFailure.UNAVAILABLE, "http_" + statusCode);
        }
        return ShareResult.error(ShareFailure.UNAVAILABLE, "http_" + statusCode);
    }

    private static String readServerErrorCode(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonElement root = JsonParser.parseString(body);
            if (!root.isJsonObject()) {
                return null;
            }
            JsonObject obj = root.getAsJsonObject();
            if (!obj.has("error") || !obj.get("error").isJsonObject()) {
                return null;
            }
            return readString(obj.getAsJsonObject("error"), "code");
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static ShareResult<CreatedShare> parseCreated(String body) {
        JsonObject obj = parseObject(body);
        if (obj == null) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_created_json");
        }
        String code = ShareCode.normalize(readString(obj, "code"));
        String deleteToken = readString(obj, "deleteToken");
        Integer memoCount = readExactInt(obj, "memoCount");
        Long createdAt = readExactLong(obj, "createdAt");
        Long expiresAt = readExactLong(obj, "expiresAt");
        if (code == null || deleteToken == null || deleteToken.isBlank()
                || memoCount == null || memoCount < 0
                || createdAt == null || expiresAt == null) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_created_fields");
        }
        return ShareResult.success(new CreatedShare(code, deleteToken, memoCount, createdAt, expiresAt));
    }

    private static ShareResult<FetchedShare> parseFetched(String body) {
        JsonObject obj = parseObject(body);
        if (obj == null) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_fetched_json");
        }
        String code = ShareCode.normalize(readString(obj, "code"));
        Integer memoCount = readExactInt(obj, "memoCount");
        Long createdAt = readExactLong(obj, "createdAt");
        Long expiresAt = readExactLong(obj, "expiresAt");
        if (code == null || memoCount == null || memoCount < 0
                || createdAt == null || expiresAt == null
                || !obj.has("payload") || !obj.get("payload").isJsonObject()) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_fetched_fields");
        }
        ShareResult<ShareFormat.SharePayload> parsed = ShareFormat.parseObject(obj.getAsJsonObject("payload"));
        if (!parsed.ok()) {
            return parsed.propagateFailure();
        }
        return ShareResult.success(new FetchedShare(code, memoCount, createdAt, expiresAt, parsed.value()));
    }

    private static JsonObject parseObject(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonElement root = JsonParser.parseString(body);
            return root.isJsonObject() ? root.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String readString(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive() || !o.get(key).getAsJsonPrimitive().isString()) {
            return null;
        }
        return o.get(key).getAsString();
    }

    private static Integer readExactInt(JsonObject o, String key) {
        Long value = readExactLong(o, key);
        if (value == null || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            return null;
        }
        return value.intValue();
    }

    private static Long readExactLong(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive() || !o.get(key).getAsJsonPrimitive().isNumber()) {
            return null;
        }
        try {
            double d = o.get(key).getAsDouble();
            if (!Double.isFinite(d) || Math.rint(d) != d) {
                return null;
            }
            return o.get(key).getAsLong();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static <T> CompletableFuture<ShareResult<T>> completedError(ShareFailure failure, String detail) {
        return CompletableFuture.completedFuture(ShareResult.error(failure, detail));
    }

    private record HttpResult(int statusCode, String body) {
    }

    private static final class BodyTooLargeException extends IOException {
        BodyTooLargeException() {
            super("response_too_large");
        }
    }

    private static final class BodyTimeoutException extends IOException {
        BodyTimeoutException() {
            super("timeout");
        }
    }

    /** 受信バイト数を数え、上限を超えた瞬間に購読を打ち切る BodySubscriber。 */
    private static final class LimitedBodySubscriber implements HttpResponse.BodySubscriber<byte[]> {
        private final int maxBytes;
        private final CompletableFuture<byte[]> result = new CompletableFuture<>();
        private ByteArrayOutputStream out = new ByteArrayOutputStream();
        private volatile Flow.Subscription subscription;
        private long total;
        private volatile boolean cancelled;

        LimitedBodySubscriber(int maxBytes) {
            this.maxBytes = maxBytes;
        }

        void cancelForTimeout() {
            cancelled = true;
            out = null;
            Flow.Subscription sub = subscription;
            if (sub != null) {
                sub.cancel();
            }
            result.completeExceptionally(new BodyTimeoutException());
        }

        @Override
        public CompletionStage<byte[]> getBody() {
            return result;
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(Long.MAX_VALUE);
        }

        @Override
        public void onNext(List<ByteBuffer> items) {
            if (cancelled) {
                return;
            }
            for (ByteBuffer buf : items) {
                int remaining = buf.remaining();
                if (total + remaining > maxBytes) {
                    cancelled = true;
                    out = null;
                    if (subscription != null) {
                        subscription.cancel();
                    }
                    result.completeExceptionally(new BodyTooLargeException());
                    return;
                }
                byte[] chunk = new byte[remaining];
                buf.get(chunk);
                out.write(chunk, 0, chunk.length);
                total += remaining;
            }
        }

        @Override
        public void onError(Throwable throwable) {
            if (!cancelled) {
                out = null;
                result.completeExceptionally(throwable);
            }
        }

        @Override
        public void onComplete() {
            if (!cancelled) {
                byte[] bytes = out == null ? new byte[0] : out.toByteArray();
                out = null;
                result.complete(bytes);
            }
        }
    }
}
