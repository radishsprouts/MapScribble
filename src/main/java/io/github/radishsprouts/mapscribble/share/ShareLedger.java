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
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 自分が書き出した共有コードの台帳（{@code mapscribble/shares.json}）の読み書きを担う。
 *
 * <p>一時ファイルからの置き換えで書き、壊れていた場合は上書きせずに {@code .bak} へ退避してから空で始める。
 * {@code deleteToken} はログにも {@link Entry#toString()} にも出さない。Minecraft に依存しない。
 */
public final class ShareLedger {
    private static final Logger LOGGER = LoggerFactory.getLogger("mapscribble");
    public static final String FILE_NAME = "shares.json";
    public static final int FORMAT = 1;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final Path file;

    /** 台帳 1 件。{@code deleteToken} を {@link #toString()} に出さない。 */
    public record Entry(String code, String deleteToken, int memoCount, String dimension,
            long createdAt, long expiresAt) {
        public Entry {
            String normalized = ShareCode.normalize(code);
            if (normalized == null) {
                throw new IllegalArgumentException("共有コードの形が不正");
            }
            if (deleteToken == null || deleteToken.isBlank()) {
                throw new IllegalArgumentException("deleteToken が空");
            }
            code = normalized;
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
            return "Entry[code=" + code + ", deleteToken=***, memoCount=" + memoCount
                    + ", dimension=" + dimension + ", createdAt=" + createdAt + ", expiresAt=" + expiresAt + "]";
        }
    }

    public ShareLedger(Path file) {
        this.file = file;
    }

    public Path file() {
        return file;
    }

    /** 台帳を読み、全件を返す（壊れていたら退避して空リスト）。 */
    public synchronized List<Entry> list() {
        return List.copyOf(loadEntries());
    }

    /** 正規化したコードに一致する 1 件を探す。無ければ null。 */
    public synchronized Entry find(String rawCode) {
        String code = ShareCode.normalize(rawCode);
        if (code == null) {
            return null;
        }
        for (Entry entry : loadEntries()) {
            if (entry.code().equals(code)) {
                return entry;
            }
        }
        return null;
    }

    /** 台帳に 1 件足す（同じコードがあれば置き換える）。書き込んだら true。 */
    public synchronized boolean add(Entry entry) {
        List<Entry> entries = loadEntries();
        entries.removeIf(e -> e.code().equals(entry.code()));
        entries.add(entry);
        return saveEntries(entries);
    }

    /** 指定コードの項目を台帳から消す。実際に消して書けたら true。 */
    public synchronized boolean remove(String rawCode) {
        String code = ShareCode.normalize(rawCode);
        if (code == null) {
            return false;
        }
        List<Entry> entries = loadEntries();
        boolean removed = entries.removeIf(e -> e.code().equals(code));
        if (!removed) {
            return false;
        }
        return saveEntries(entries);
    }

    private List<Entry> loadEntries() {
        if (!Files.exists(file)) {
            return new ArrayList<>();
        }
        String text;
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("MapScribble: 共有コードの台帳を読めないため退避して空で始める: {}", file.getFileName());
            backupCorruptFile();
            return new ArrayList<>();
        }
        List<Entry> parsed = parseEntries(text);
        if (parsed == null) {
            LOGGER.warn("MapScribble: 共有コードの台帳が壊れているため退避して空で始める: {}", file.getFileName());
            backupCorruptFile();
            return new ArrayList<>();
        }
        return parsed;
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
                Integer memoCount = readExactInt(o, "memoCount");
                String dimension = readString(o, "dimension");
                Long createdAt = readExactLong(o, "createdAt");
                Long expiresAt = readExactLong(o, "expiresAt");
                if (code == null || deleteToken == null || deleteToken.isBlank()
                        || memoCount == null || memoCount < 0
                        || dimension == null || createdAt == null || expiresAt == null) {
                    return null;
                }
                result.add(new Entry(code, deleteToken, memoCount, dimension, createdAt, expiresAt));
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
            LOGGER.warn("MapScribble: 共有コードの台帳を書けなかった: {}", file.getFileName());
            return false;
        }
    }

    private void backupCorruptFile() {
        try {
            Path dir = file.toAbsolutePath().getParent();
            String baseName = file.getFileName() + ".bak";
            Path target = dir.resolve(baseName);
            int index = 1;
            while (Files.exists(target)) {
                target = dir.resolve(baseName + "." + index);
                index++;
            }
            Files.move(file, target);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("MapScribble: 壊れた共有コードの台帳を退避できなかった: {}", file.getFileName());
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
