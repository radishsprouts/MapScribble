package io.github.radishsprouts.mapscribble.share;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.radishsprouts.mapscribble.store.MemoFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 自分が書き出した共有コードの台帳（{@code mapscribble/shares.json}）の読み書きを担う。
 *
 * <p>一時ファイルからの置き換えで書く。壊れていて読めない・知らない形式の時は、
 * 勝手に退避・上書き・削除をせず {@link ReadStatus#BROKEN} を返す。
 * 利用者が画面の「一覧を作り直す…」で確定した時だけ、{@link #resetBroken()} が別名（{@code .broken-<日時>}）へ移す。
 * 共有コード・deleteToken・送り先の詳細はログにも {@link Entry#toString()} にも出さない。Minecraft に依存しない。
 */
public final class ShareLedger {
    private static final Logger LOGGER = LoggerFactory.getLogger("mapscribble");
    public static final String FILE_NAME = "shares.json";
    public static final int FORMAT = 1;
    private static final DateTimeFormatter BACKUP_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final Path file;

    /** 台帳ファイルの読み込み状態。 */
    public enum ReadStatus {
        /** ファイルがまだ無い。空として書き出してよい。 */
        MISSING,
        /** 正常に読めた。 */
        OK,
        /** 読めない・壊れている・知らない形式。自動で上書き・退避しない。 */
        BROKEN;

        public boolean canWrite() {
            return this != BROKEN;
        }
    }

    /** 読み込み結果（状態と項目の一覧）。新しい順に並べる。 */
    public record ReadResult(ReadStatus status, List<Entry> entries) {
        public ReadResult {
            entries = List.copyOf(entries);
        }
    }

    /** 台帳 1 件。共有コードと {@code deleteToken} を {@link #toString()} に出さない。 */
    public record Entry(String code, String deleteToken, String endpoint, int memoCount, String dimension,
            long createdAt, long expiresAt) {
        public Entry {
            String normalized = ShareCode.normalize(code);
            if (normalized == null) {
                throw new IllegalArgumentException("invalid_code");
            }
            if (deleteToken == null || deleteToken.isBlank()) {
                throw new IllegalArgumentException("empty_token");
            }
            String cleanEndpoint = ShareSettings.normalizeEndpoint(endpoint);
            if (cleanEndpoint.isEmpty()) {
                throw new IllegalArgumentException("empty_endpoint");
            }
            code = normalized;
            endpoint = cleanEndpoint;
            dimension = dimension == null ? "" : dimension;
        }

        public String formattedCode() {
            return ShareCode.format(code);
        }

        public boolean isExpired(long nowMs) {
            return expiresAt <= nowMs;
        }

        @Override
        public String toString() {
            return "Entry[code=***, deleteToken=***, memoCount=" + memoCount
                    + ", dimension=" + dimension + ", createdAt=" + createdAt + ", expiresAt=" + expiresAt + "]";
        }
    }

    public ShareLedger(Path file) {
        this.file = file;
    }

    public Path file() {
        return file;
    }

    /** 台帳を読む（壊れていてもファイルに触らない）。 */
    public synchronized ReadResult read() {
        if (!Files.exists(file)) {
            return new ReadResult(ReadStatus.MISSING, List.of());
        }
        String text;
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("MapScribble: 共有コードの台帳を読めなかった（{}）: {}", file.getFileName(), e.getClass().getSimpleName());
            return new ReadResult(ReadStatus.BROKEN, List.of());
        }
        List<Entry> parsed = parseEntries(text);
        if (parsed == null) {
            LOGGER.warn("MapScribble: 共有コードの台帳が壊れているか知らない形式のため読み込めない（{}）", file.getFileName());
            return new ReadResult(ReadStatus.BROKEN, List.of());
        }
        parsed.sort(Comparator.comparingLong(Entry::createdAt).reversed());
        return new ReadResult(ReadStatus.OK, parsed);
    }

    /** 読めた一覧を返す（壊れていた時は空リストだがファイルには触らない）。 */
    public synchronized List<Entry> list() {
        return read().entries();
    }

    /** 正規化したコードに一致する 1 件を探す。無ければ null。 */
    public synchronized Entry find(String rawCode) {
        String code = ShareCode.normalize(rawCode);
        if (code == null) {
            return null;
        }
        for (Entry entry : read().entries()) {
            if (entry.code().equals(code)) {
                return entry;
            }
        }
        return null;
    }

    /** 台帳に 1 件足す（同じコードがあれば置き換える）。壊れている時は書かずに false を返す。 */
    public synchronized boolean add(Entry entry) {
        ReadResult current = read();
        if (!current.status().canWrite()) {
            return false;
        }
        List<Entry> entries = new ArrayList<>(current.entries());
        entries.removeIf(e -> e.code().equals(entry.code()));
        entries.add(entry);
        return saveEntries(entries);
    }

    /** 指定コードの項目を台帳から消す。壊れている時・書けなかった時は false を返す。 */
    public synchronized boolean remove(String rawCode) {
        String code = ShareCode.normalize(rawCode);
        if (code == null) {
            return false;
        }
        ReadResult current = read();
        if (!current.status().canWrite()) {
            return false;
        }
        List<Entry> entries = new ArrayList<>(current.entries());
        boolean removed = entries.removeIf(e -> e.code().equals(code));
        if (!removed) {
            return false;
        }
        return saveEntries(entries);
    }

    /**
     * 壊れた台帳ファイルを {@code shares.json.broken-<日時>} へ名前を変えて残し、空の一覧で始められるようにする。
     * 元のファイルは削除しない。失敗時は false を返す。
     */
    public synchronized boolean resetBroken() {
        return resetBroken(Instant.now());
    }

    /** 日時指定版（試験用）。 */
    public synchronized boolean resetBroken(Instant now) {
        if (!Files.exists(file)) {
            return true;
        }
        try {
            Path dir = file.toAbsolutePath().getParent();
            String stamp = BACKUP_TIME.format(now.atZone(ZoneId.systemDefault()));
            String baseName = file.getFileName() + ".broken-" + stamp;
            Path target = dir.resolve(baseName);
            int index = 1;
            while (Files.exists(target)) {
                target = dir.resolve(baseName + "-" + index);
                index++;
            }
            Files.move(file, target);
            return true;
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("MapScribble: 壊れた共有コードの台帳を退避できなかった（{}）: {}",
                    file.getFileName(), e.getClass().getSimpleName());
            return false;
        }
    }

    private List<Entry> parseEntries(String text) {
        try {
            JsonElement root = JsonParser.parseString(text);
            if (!root.isJsonObject()) {
                return null;
            }
            JsonObject obj = root.getAsJsonObject();
            Integer format = readExactInt(obj, "format");
            if (format == null || format != FORMAT) {
                return null;
            }
            if (!obj.has("shares") || !obj.get("shares").isJsonArray()) {
                return null;
            }
            JsonArray arr = obj.getAsJsonArray("shares");
            List<Entry> result = new ArrayList<>(arr.size());
            for (JsonElement el : arr) {
                if (!el.isJsonObject()) {
                    return null;
                }
                JsonObject o = el.getAsJsonObject();
                String code = ShareCode.normalize(readString(o, "code"));
                String deleteToken = readString(o, "deleteToken");
                String endpoint = ShareSettings.normalizeEndpoint(readString(o, "endpoint"));
                Integer memoCount = readExactInt(o, "memoCount");
                String dimension = readString(o, "dimension");
                Long createdAt = readExactLong(o, "createdAt");
                Long expiresAt = readExactLong(o, "expiresAt");
                if (code == null || deleteToken == null || deleteToken.isBlank()
                        || endpoint.isEmpty() || ShareClient.validateEndpoint(endpoint) == null
                        || memoCount == null || memoCount < 0
                        || dimension == null || createdAt == null || expiresAt == null) {
                    return null;
                }
                result.add(new Entry(code, deleteToken, endpoint, memoCount, dimension, createdAt, expiresAt));
            }
            return result;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private boolean saveEntries(List<Entry> entries) {
        JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT);
        JsonArray arr = new JsonArray();
        for (Entry e : entries) {
            JsonObject o = new JsonObject();
            o.addProperty("code", e.code());
            o.addProperty("deleteToken", e.deleteToken());
            o.addProperty("endpoint", e.endpoint());
            o.addProperty("memoCount", e.memoCount());
            o.addProperty("dimension", e.dimension());
            o.addProperty("createdAt", e.createdAt());
            o.addProperty("expiresAt", e.expiresAt());
            arr.add(o);
        }
        root.add("shares", arr);
        try {
            MemoFile.writeAtomic(file, GSON.toJson(root) + "\n");
            return true;
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("MapScribble: 共有コードの台帳を書けなかった（{}）: {}",
                    file.getFileName(), e.getClass().getSimpleName());
            return false;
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
}
