package io.github.radishsprouts.mapscribble.ui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.radishsprouts.mapscribble.draw.DrawingState;
import io.github.radishsprouts.mapscribble.draw.Tool;
import io.github.radishsprouts.mapscribble.geom.ToggleButtonPlacement;
import io.github.radishsprouts.mapscribble.model.ShapeKind;
import io.github.radishsprouts.mapscribble.share.ShareSettings;
import io.github.radishsprouts.mapscribble.store.MemoFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * 最後に使った値（ツール・色・太さ・塗り・文字の大きさ・ミニマップ）を、ゲームを再起動しても覚えておく
 * （画面設計書 3.2）。設定フォルダの小さな JSON 1 つ。読み書きは起動時と、値を決めた時だけで、毎フレームは触らない。
 */
public final class UiPrefs {
    public static final String FILE_NAME = "mapscribble-ui.json";

    private UiPrefs() {
    }

    /** 状態を JSON にする。 */
    public static String toJson(DrawingState state) {
        JsonObject o = new JsonObject();
        o.addProperty("tool", state.tool().name());
        o.addProperty("shapeKind", state.shapeKind().name());
        o.addProperty("color", state.color());
        o.addProperty("width", state.width());
        o.addProperty("fillOpacity", state.fillOpacity());
        o.addProperty("textScale", state.textScale());
        o.addProperty("onMinimap", state.onMinimap());
        o.addProperty("textVisible", state.isTextVisible());
        o.addProperty("bandX", state.bandX());
        o.addProperty("bandY", state.bandY());
        ShareSettings share = state.shareSettings();
        o.addProperty("shareEndpoint", share.endpoint());
        o.addProperty("shareEnabled", share.enabled());
        if (!share.consentedEndpoint().isEmpty() && share.consentVersion() > 0) {
            o.addProperty("shareConsentedEndpoint", share.consentedEndpoint());
            o.addProperty("shareConsentVersion", share.consentVersion());
        }
        // 動かした地図 MOD の切替ボタンだけ書く（動かしていなければキー自体を書かない）
        if (!state.toggleButtons().isEmpty()) {
            JsonObject buttons = new JsonObject();
            for (Map.Entry<String, ToggleButtonPlacement.Saved> e : state.toggleButtons().entrySet()) {
                JsonObject b = new JsonObject();
                b.addProperty("right", e.getValue().right());
                b.addProperty("bottom", e.getValue().bottom());
                b.addProperty("dx", e.getValue().dx());
                b.addProperty("dy", e.getValue().dy());
                buttons.add(e.getKey(), b);
            }
            o.add("toggleButtons", buttons);
        }
        return o.toString();
    }

    /** toggleButtons を読む。壊れた値の地図 MOD だけ既定の位置のまま（他は読む）。 */
    private static void applyToggleButtons(JsonObject o, DrawingState state) {
        if (!o.has("toggleButtons") || !o.get("toggleButtons").isJsonObject()) {
            return;
        }
        JsonObject buttons = o.getAsJsonObject("toggleButtons");
        for (String key : ToggleButtonPlacement.KEYS) {
            if (!buttons.has(key) || !buttons.get(key).isJsonObject()) {
                continue;
            }
            JsonObject b = buttons.getAsJsonObject(key);
            if (!isBoolean(b, "right") || !isBoolean(b, "bottom") || !isNumber(b, "dx") || !isNumber(b, "dy")) {
                continue;
            }
            double dx = b.get("dx").getAsDouble();
            double dy = b.get("dy").getAsDouble();
            if (!(dx >= 0) || !(dy >= 0)) {
                continue;
            }
            state.setToggleButton(key, new ToggleButtonPlacement.Saved(b.get("right").getAsBoolean(),
                    b.get("bottom").getAsBoolean(), (int) Math.min(dx, Integer.MAX_VALUE),
                    (int) Math.min(dy, Integer.MAX_VALUE)));
        }
    }

    /** JSON の値を状態へ入れる。読めない項目・不正な値は既定のまま。壊れた JSON 全体は何も変えない。 */
    public static void apply(String json, DrawingState state) {
        JsonObject o;
        try {
            o = JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException e) {
            return;
        }
        try {
            if (o.has("tool")) {
                state.setTool(Tool.valueOf(o.get("tool").getAsString()));
            }
        } catch (RuntimeException ignored) {
            // 知らないツール名は無視
        }
        if (isString(o, "shapeKind")) {
            ShapeKind shapeKind = ShapeKind.fromName(o.get("shapeKind").getAsString());
            if (shapeKind != null) {
                state.setShapeKind(shapeKind);
            }
        }
        if (isNumber(o, "color")) {
            state.setColor(o.get("color").getAsInt());
        }
        if (isNumber(o, "width")) {
            state.setWidth(o.get("width").getAsInt());
        }
        if (isNumber(o, "fillOpacity")) {
            state.setFillOpacity(FillLevel.nearest(o.get("fillOpacity").getAsFloat()).opacity());
        }
        if (isNumber(o, "textScale")) {
            state.setTextScale(TextSize.nearest(o.get("textScale").getAsFloat()).scale());
        }
        if (o.has("onMinimap") && o.get("onMinimap").isJsonPrimitive()) {
            state.setOnMinimap(o.get("onMinimap").getAsBoolean());
        }
        // 新しいキーを優先し、旧バージョンの設定ファイル（regionTextVisible）の値も引き継ぐ
        if (isBoolean(o, "textVisible")) {
            state.setTextVisible(o.get("textVisible").getAsBoolean());
        } else if (isBoolean(o, "regionTextVisible")) {
            state.setTextVisible(o.get("regionTextVisible").getAsBoolean());
        }
        if (isNumber(o, "bandX") && isNumber(o, "bandY")) {
            state.setBandPosition(o.get("bandX").getAsInt(), o.get("bandY").getAsInt());
        }
        ShareSettings share = state.shareSettings();
        if (isString(o, "shareEndpoint")) {
            share = share.withEndpoint(o.get("shareEndpoint").getAsString());
        }
        if (isBoolean(o, "shareEnabled")) {
            share = share.withEnabled(o.get("shareEnabled").getAsBoolean());
        }
        // 同意は「同意した送り先」と「同意した文言番号」の組がそろっている時だけ採用する（旧 shareConsent 真偽値は使わない）
        if (isString(o, "shareConsentedEndpoint") && isNumber(o, "shareConsentVersion")) {
            double v = o.get("shareConsentVersion").getAsDouble();
            if (Double.isFinite(v) && Math.rint(v) == v && v > 0 && v <= Integer.MAX_VALUE) {
                share = share.withConsentFor(o.get("shareConsentedEndpoint").getAsString(), (int) v);
            }
        }
        state.setShareSettings(share);
        applyToggleButtons(o, state);
    }

    private static boolean isString(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isString();
    }

    private static boolean isBoolean(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isBoolean();
    }

    private static boolean isNumber(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isNumber();
    }

    /** ファイルから読んで状態へ入れる。無い・読めない時は何もしない。 */
    public static void load(Path file, DrawingState state) {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            apply(Files.readString(file, StandardCharsets.UTF_8), state);
        } catch (IOException | RuntimeException e) {
            // 設定が読めなくても既定で動く
        }
    }

    /** 状態をファイルへ書く。書けなくても手書きは続けられるので、例外は呼び出し側へ出さず false を返す。 */
    public static boolean save(Path file, DrawingState state) {
        try {
            MemoFile.writeAtomic(file, toJson(state));
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
