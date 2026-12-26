package io.github.radishsprouts.mapscribble.share;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.radishsprouts.mapscribble.geom.Rect;
import io.github.radishsprouts.mapscribble.model.MapPoint;
import io.github.radishsprouts.mapscribble.model.Memo;
import io.github.radishsprouts.mapscribble.model.MemoKind;
import io.github.radishsprouts.mapscribble.store.MemoFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 共有 JSON（{@code kind: "mapscribble-share", format: 1}）の生成・検証付き読み込み・ID の振り直しを担う。
 * メモ 1 件の JSON 変換は {@link MemoFile#memoToJson} / {@link MemoFile#memoFromJson} を再利用する。
 * Minecraft に依存しない。
 */
public final class ShareFormat {
    public static final String KIND = "mapscribble-share";
    public static final int FORMAT = 1;

    /** 共有 1 件の最大メモ件数。 */
    public static final int MAX_MEMOS = 2_000;
    /** メモ 1 件の最大文字数（UTF-16 長）。 */
    public static final int MAX_TEXT_LENGTH = 2_000;
    /** メモ 1 件の最大点数。 */
    public static final int MAX_POINTS_PER_MEMO = 20_000;
    /** 共有 JSON 本体の最大バイト数（UTF-8）。送信・受信ともに 512KB 上限で検査する。 */
    public static final int MAX_PAYLOAD_BYTES = 512 * 1024;
    /** dimension の最大文字数。 */
    public static final int MAX_DIMENSION_LENGTH = 256;
    /** mod バージョンの最大文字数。 */
    public static final int MAX_MOD_VERSION_LENGTH = 64;

    /** MOD が作りうる width の範囲（{@code DrawingState#setWidth}）。 */
    public static final int MIN_WIDTH = 1;
    public static final int MAX_WIDTH = 3;
    /** MOD が作りうる fillOpacity の範囲（{@code DrawingState#setFillOpacity}）。 */
    public static final float MIN_FILL_OPACITY = 0.0f;
    public static final float MAX_FILL_OPACITY = 1.0f;
    /** MOD が作りうる textScale の範囲（旧版 1.0〜2.0 と現行 0.5〜1.0 を含む）。 */
    public static final float MIN_TEXT_SCALE = 0.5f;
    public static final float MAX_TEXT_SCALE = 2.0f;

    private ShareFormat() {
    }

    /** 共有 JSON の中身。読み込み時は全メモの ID が新しい UUID に振り直されている。 */
    public record SharePayload(String dimension, String mod, List<Memo> memos) {
        public SharePayload {
            memos = List.copyOf(memos);
        }

        /** 全メモの点のワールド座標の外接矩形。点が 1 つも無ければ null。 */
        public Rect bounds() {
            return ShareFormat.bounds(memos);
        }
    }

    /** メモ一覧を共有 JSON 文字列にする。 */
    public static String toJson(String dimension, String modVersion, List<Memo> memos) {
        return toJsonObject(dimension, modVersion, memos).toString();
    }

    /** メモ一覧を共有 JSON オブジェクトにする。 */
    public static JsonObject toJsonObject(String dimension, String modVersion, List<Memo> memos) {
        String safeDimension = dimension == null || dimension.isBlank() ? "minecraft:overworld" : dimension;
        String safeMod = modVersion == null || modVersion.isBlank() ? "unknown" : modVersion;
        JsonObject root = new JsonObject();
        root.addProperty("kind", KIND);
        root.addProperty("format", FORMAT);
        root.addProperty("dimension", safeDimension);
        root.addProperty("mod", safeMod);
        JsonArray arr = new JsonArray();
        if (memos != null) {
            for (Memo m : memos) {
                arr.add(MemoFile.memoToJson(m));
            }
        }
        root.add("memos", arr);
        return root;
    }

    /** UTF-8 でのバイト長が {@link #MAX_PAYLOAD_BYTES} を超えていないか。 */
    public static boolean exceedsMaxBytes(String json) {
        return json != null && json.getBytes(StandardCharsets.UTF_8).length > MAX_PAYLOAD_BYTES;
    }

    /**
     * 共有 JSON 文字列を厳密に検査して読む。
     * <ul>
     *   <li>JSON 破損・サイズ超過・件数/文字数/点数/値域違反 → {@link ShareFailure#INVALID_RESPONSE}</li>
     *   <li>format が新しい・知らない MemoKind → {@link ShareFailure#UNSUPPORTED_FORMAT}</li>
     *   <li>kind 不一致・format 欠落/旧形式 → {@link ShareFailure#INVALID_FORMAT}</li>
     * </ul>
     */
    public static ShareResult<SharePayload> parse(String json) {
        if (json == null || json.isBlank()) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "empty");
        }
        if (exceedsMaxBytes(json)) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "payload_too_large");
        }
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (RuntimeException e) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "json_syntax");
        }
        if (!root.isJsonObject()) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "not_object");
        }
        return parseObject(root.getAsJsonObject());
    }

    /** 共有 JSON オブジェクトを厳密に検査して読む。全メモの id を新しい UUID に振り直す。 */
    public static ShareResult<SharePayload> parseObject(JsonObject obj) {
        if (obj == null) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "null_object");
        }
        if (exceedsMaxBytes(obj.toString())) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "payload_too_large");
        }
        String kind = readString(obj, "kind");
        if (!KIND.equals(kind)) {
            return ShareResult.error(ShareFailure.INVALID_FORMAT, "bad_kind");
        }
        Integer format = readExactInt(obj, "format");
        if (format == null) {
            return ShareResult.error(ShareFailure.INVALID_FORMAT, "missing_format");
        }
        if (format > FORMAT) {
            return ShareResult.error(ShareFailure.UNSUPPORTED_FORMAT, "newer_format");
        }
        if (format != FORMAT) {
            return ShareResult.error(ShareFailure.INVALID_FORMAT, "bad_format");
        }
        String dimension = readString(obj, "dimension");
        if (dimension == null || dimension.isBlank() || dimension.length() > MAX_DIMENSION_LENGTH) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_dimension");
        }
        String mod = readString(obj, "mod");
        if (mod == null || mod.length() > MAX_MOD_VERSION_LENGTH) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_mod");
        }
        if (!obj.has("memos") || !obj.get("memos").isJsonArray()) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_memos");
        }
        JsonArray arr = obj.getAsJsonArray("memos");
        if (arr.size() > MAX_MEMOS) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "too_many_memos");
        }
        List<Memo> memos = new ArrayList<>(arr.size());
        for (int i = 0; i < arr.size(); i++) {
            JsonElement el = arr.get(i);
            if (!el.isJsonObject()) {
                return ShareResult.error(ShareFailure.INVALID_RESPONSE, "memo_not_object");
            }
            ShareResult<Memo> parsed = parseMemo(el.getAsJsonObject());
            if (!parsed.ok()) {
                return parsed.propagateFailure();
            }
            memos.add(parsed.value());
        }
        return ShareResult.success(new SharePayload(dimension, mod, memos));
    }

    /** 送信前のローカル検証（件数・文字数・点数・数値範囲）。 */
    public static ShareResult<Void> validateForExport(List<Memo> memos) {
        if (memos == null || memos.isEmpty()) {
            return ShareResult.error(ShareFailure.BAD_REQUEST, "empty_export");
        }
        if (memos.size() > MAX_MEMOS) {
            return ShareResult.error(ShareFailure.TOO_LARGE, "too_many_memos");
        }
        for (Memo m : memos) {
            if (m == null) {
                return ShareResult.error(ShareFailure.BAD_REQUEST, "null_memo");
            }
            if (m.text().length() > MAX_TEXT_LENGTH) {
                return ShareResult.error(ShareFailure.TOO_LARGE, "text_too_long");
            }
            if (m.points().size() > MAX_POINTS_PER_MEMO) {
                return ShareResult.error(ShareFailure.TOO_LARGE, "too_many_points");
            }
            for (MapPoint p : m.points()) {
                if (!Double.isFinite(p.x()) || !Double.isFinite(p.z())) {
                    return ShareResult.error(ShareFailure.INVALID_FORMAT, "non_finite_point");
                }
            }
            if (m.width() < MIN_WIDTH || m.width() > MAX_WIDTH) {
                return ShareResult.error(ShareFailure.INVALID_FORMAT, "bad_width");
            }
            if (!Float.isFinite(m.fillOpacity())
                    || m.fillOpacity() < MIN_FILL_OPACITY || m.fillOpacity() > MAX_FILL_OPACITY) {
                return ShareResult.error(ShareFailure.INVALID_FORMAT, "bad_fill_opacity");
            }
            if (!Float.isFinite(m.textScale())
                    || m.textScale() < MIN_TEXT_SCALE || m.textScale() > MAX_TEXT_SCALE) {
                return ShareResult.error(ShareFailure.INVALID_FORMAT, "bad_text_scale");
            }
        }
        return ShareResult.success(null);
    }

    /** 全メモの点のワールド座標の外接矩形。点が 1 つも無ければ null。 */
    public static Rect bounds(List<Memo> memos) {
        if (memos == null || memos.isEmpty()) {
            return null;
        }
        double minX = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        boolean found = false;
        for (Memo m : memos) {
            for (MapPoint p : m.points()) {
                found = true;
                minX = Math.min(minX, p.x());
                minZ = Math.min(minZ, p.z());
                maxX = Math.max(maxX, p.x());
                maxZ = Math.max(maxZ, p.z());
            }
        }
        return found ? new Rect(minX, minZ, maxX, maxZ) : null;
    }

    /** 各メモに新しい UUID を振り直す（取り込みの重複適用を防ぐ）。 */
    public static List<Memo> reassignIds(List<Memo> memos) {
        List<Memo> out = new ArrayList<>(memos.size());
        for (Memo m : memos) {
            out.add(new Memo(UUID.randomUUID(), m.kind(), m.points(), m.color(), m.width(), m.fillOpacity(),
                    m.text(), m.textScale(), m.onMinimap(), m.created(), m.updated(), m.shape()));
        }
        return List.copyOf(out);
    }

    private static ShareResult<Memo> parseMemo(JsonObject o) {
        String kindName = readString(o, "kind");
        if (readString(o, "id") == null || kindName == null
                || readString(o, "color") == null || readString(o, "created") == null
                || readString(o, "updated") == null) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "missing_memo_field");
        }
        if (!isKnownKind(kindName)) {
            return ShareResult.error(ShareFailure.UNSUPPORTED_FORMAT, "unknown_memo_kind");
        }
        if (o.has("text")) {
            String text = readString(o, "text");
            if (text == null || text.length() > MAX_TEXT_LENGTH) {
                return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_text");
            }
        }
        if (!isBoolean(o, "onMinimap")) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_on_minimap");
        }
        Integer width = readExactInt(o, "width");
        if (width == null || width < MIN_WIDTH || width > MAX_WIDTH) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_width");
        }
        Float fillOpacity = readFiniteFloat(o, "fillOpacity");
        if (fillOpacity == null || fillOpacity < MIN_FILL_OPACITY || fillOpacity > MAX_FILL_OPACITY) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_fill_opacity");
        }
        Float textScale = readFiniteFloat(o, "textScale");
        if (textScale == null || textScale < MIN_TEXT_SCALE || textScale > MAX_TEXT_SCALE) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_text_scale");
        }
        if (!o.has("points") || !o.get("points").isJsonArray()) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "bad_points");
        }
        JsonArray points = o.getAsJsonArray("points");
        if (points.size() > MAX_POINTS_PER_MEMO) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "too_many_points");
        }
        for (int i = 0; i < points.size(); i++) {
            JsonElement pe = points.get(i);
            if (!pe.isJsonArray()) {
                return ShareResult.error(ShareFailure.INVALID_RESPONSE, "point_not_array");
            }
            JsonArray xz = pe.getAsJsonArray();
            if (xz.size() != 2 || !isFiniteNumber(xz.get(0)) || !isFiniteNumber(xz.get(1))) {
                return ShareResult.error(ShareFailure.INVALID_RESPONSE, "non_finite_point");
            }
        }
        try {
            Memo parsed = MemoFile.memoFromJson(o);
            Memo reassigned = new Memo(UUID.randomUUID(), parsed.kind(), parsed.points(), parsed.color(),
                    parsed.width(), parsed.fillOpacity(), parsed.text(), parsed.textScale(), parsed.onMinimap(),
                    parsed.created(), parsed.updated(), parsed.shape());
            return ShareResult.success(reassigned);
        } catch (RuntimeException e) {
            return ShareResult.error(ShareFailure.INVALID_RESPONSE, "invalid_memo_value");
        }
    }

    private static boolean isKnownKind(String name) {
        for (MemoKind kind : MemoKind.values()) {
            if (kind.name().equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static String readString(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive() || !o.get(key).getAsJsonPrimitive().isString()) {
            return null;
        }
        return o.get(key).getAsString();
    }

    private static boolean isBoolean(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isBoolean();
    }

    private static boolean isFiniteNumber(JsonElement el) {
        if (el == null || !el.isJsonPrimitive() || !el.getAsJsonPrimitive().isNumber()) {
            return false;
        }
        try {
            return Double.isFinite(el.getAsDouble());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static Integer readExactInt(JsonObject o, String key) {
        if (!o.has(key) || !isFiniteNumber(o.get(key))) {
            return null;
        }
        double d = o.get(key).getAsDouble();
        if (Math.rint(d) != d || d < Integer.MIN_VALUE || d > Integer.MAX_VALUE) {
            return null;
        }
        return (int) d;
    }

    private static Float readFiniteFloat(JsonObject o, String key) {
        if (!o.has(key) || !isFiniteNumber(o.get(key))) {
            return null;
        }
        double d = o.get(key).getAsDouble();
        float f = (float) d;
        return Float.isFinite(f) ? f : null;
    }
}
