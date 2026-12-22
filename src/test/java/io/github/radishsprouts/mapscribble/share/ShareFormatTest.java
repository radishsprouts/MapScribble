package io.github.radishsprouts.mapscribble.share;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.radishsprouts.mapscribble.geom.Rect;
import io.github.radishsprouts.mapscribble.model.MapPoint;
import io.github.radishsprouts.mapscribble.model.Memo;
import io.github.radishsprouts.mapscribble.model.MemoKind;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShareFormatTest {
    private static Memo sample(UUID id, String text, int width, float fillOpacity, float textScale,
            List<MapPoint> points) {
        return new Memo(id, MemoKind.REGION, points, 0x12AB34, width, fillOpacity, text, textScale, true,
                Instant.parse("2026-10-20T01:02:03Z"), Instant.parse("2026-10-20T04:05:06Z"));
    }

    private static Memo simple() {
        return sample(UUID.randomUUID(), "村の名前", 2, 0.30f, 0.75f,
                List.of(new MapPoint(10.126, -20.5), new MapPoint(30, -40)));
    }

    @Test
    void 往復できてidが新しいUUIDに振り直される() {
        Memo original = simple();
        String json = ShareFormat.toJson("minecraft:overworld", "0.6.0", List.of(original));
        assertTrue(json.contains("\"kind\":\"mapscribble-share\""));
        assertTrue(json.contains("\"format\":1"));
        assertTrue(json.contains("\"dimension\":\"minecraft:overworld\""));
        assertTrue(json.contains("\"mod\":\"0.6.0\""));

        ShareResult<ShareFormat.SharePayload> parsed = ShareFormat.parse(json);
        assertTrue(parsed.ok());
        ShareFormat.SharePayload payload = parsed.value();
        assertEquals("minecraft:overworld", payload.dimension());
        assertEquals("0.6.0", payload.mod());
        assertEquals(1, payload.memos().size());
        Memo back = payload.memos().get(0);
        assertNotEquals(original.id(), back.id());
        assertEquals(new MapPoint(10.13, -20.5), back.points().get(0));
        assertEquals(original.text(), back.text());
        assertEquals(original.color(), back.color());
        assertEquals(original.width(), back.width());
        assertEquals(original.fillOpacity(), back.fillOpacity());
        assertEquals(original.textScale(), back.textScale());
        assertEquals(original.onMinimap(), back.onMinimap());
        assertEquals(new Rect(10.13, -40, 30, -20.5), payload.bounds());
    }

    @Test
    void 壊れたJSONやkindとformat違いは区別して失敗にする() {
        assertEquals(ShareFailure.INVALID_RESPONSE, ShareFormat.parse("{bad").failure());
        assertEquals(ShareFailure.INVALID_RESPONSE, ShareFormat.parse("[]").failure());
        assertEquals(ShareFailure.INVALID_FORMAT,
                ShareFormat.parse("{\"kind\":\"other\",\"format\":1,\"dimension\":\"minecraft:overworld\",\"mod\":\"0.6.0\",\"memos\":[]}").failure());
        assertEquals(ShareFailure.INVALID_FORMAT,
                ShareFormat.parse("{\"kind\":\"mapscribble-share\",\"dimension\":\"minecraft:overworld\",\"mod\":\"0.6.0\",\"memos\":[]}").failure());
        assertEquals(ShareFailure.UNSUPPORTED_FORMAT,
                ShareFormat.parse("{\"kind\":\"mapscribble-share\",\"format\":2,\"dimension\":\"minecraft:overworld\",\"mod\":\"0.6.0\",\"memos\":[]}").failure());
        assertEquals(ShareFailure.UNSUPPORTED_FORMAT,
                parseModified(m -> m.addProperty("kind", "FUTURE_KIND")).failure());
    }

    @Test
    void 件数と文字数と点数と数値の上限と範囲を検査する() {
        // 2,000 件は成功、2,001 件は失敗
        List<Memo> maxMemos = new ArrayList<>();
        for (int i = 0; i < ShareFormat.MAX_MEMOS; i++) {
            maxMemos.add(sample(UUID.randomUUID(), "", 1, 0f, 0.5f, List.of(new MapPoint(0, 0))));
        }
        assertTrue(ShareFormat.parse(ShareFormat.toJson("minecraft:overworld", "0.6.0", maxMemos)).ok());
        maxMemos.add(simple());
        assertEquals(ShareFailure.INVALID_RESPONSE,
                ShareFormat.parse(ShareFormat.toJson("minecraft:overworld", "0.6.0", maxMemos)).failure());

        // 文字 2,000 は成功、2,001 は失敗
        Memo okText = sample(UUID.randomUUID(), "a".repeat(ShareFormat.MAX_TEXT_LENGTH), 2, 0.5f, 1.0f,
                List.of(new MapPoint(0, 0)));
        assertTrue(ShareFormat.parse(ShareFormat.toJson("minecraft:overworld", "0.6.0", List.of(okText))).ok());
        Memo ngText = sample(UUID.randomUUID(), "a".repeat(ShareFormat.MAX_TEXT_LENGTH + 1), 2, 0.5f, 1.0f,
                List.of(new MapPoint(0, 0)));
        assertEquals(ShareFailure.INVALID_RESPONSE,
                ShareFormat.parse(ShareFormat.toJson("minecraft:overworld", "0.6.0", List.of(ngText))).failure());

        // 点 20,000 は成功、20,001 は失敗
        List<MapPoint> pts = new ArrayList<>(ShareFormat.MAX_POINTS_PER_MEMO + 1);
        for (int i = 0; i < ShareFormat.MAX_POINTS_PER_MEMO; i++) {
            pts.add(new MapPoint(i, 0));
        }
        Memo okPts = sample(UUID.randomUUID(), "", 3, 1.0f, 2.0f, pts);
        assertTrue(ShareFormat.parse(ShareFormat.toJson("minecraft:overworld", "0.6.0", List.of(okPts))).ok());
        pts.add(new MapPoint(99, 0));
        Memo ngPts = sample(UUID.randomUUID(), "", 3, 1.0f, 2.0f, pts);
        assertEquals(ShareFailure.INVALID_RESPONSE,
                ShareFormat.parse(ShareFormat.toJson("minecraft:overworld", "0.6.0", List.of(ngPts))).failure());

        // 512KB 超過は受信時にも INVALID_RESPONSE
        String huge = "{\"kind\":\"mapscribble-share\",\"format\":1,\"dimension\":\"minecraft:overworld\",\"mod\":\"0.6.0\",\"pad\":\""
                + "x".repeat(ShareFormat.MAX_PAYLOAD_BYTES) + "\",\"memos\":[]}";
        assertEquals(ShareFailure.INVALID_RESPONSE, ShareFormat.parse(huge).failure());
    }

    @Test
    void 範囲外のスタイル値や有限でない数は拒否する() {
        assertEquals(ShareFailure.INVALID_RESPONSE, parseModified(m -> m.addProperty("width", 0)).failure());
        assertEquals(ShareFailure.INVALID_RESPONSE, parseModified(m -> m.addProperty("width", 4)).failure());
        assertEquals(ShareFailure.INVALID_RESPONSE, parseModified(m -> m.addProperty("width", 1.5)).failure());
        assertEquals(ShareFailure.INVALID_RESPONSE, parseModified(m -> m.addProperty("fillOpacity", -0.01)).failure());
        assertEquals(ShareFailure.INVALID_RESPONSE, parseModified(m -> m.addProperty("fillOpacity", 1.01)).failure());
        assertEquals(ShareFailure.INVALID_RESPONSE, parseModified(m -> m.addProperty("textScale", 0.4)).failure());
        assertEquals(ShareFailure.INVALID_RESPONSE, parseModified(m -> m.addProperty("textScale", 2.1)).failure());
        assertEquals(ShareFailure.INVALID_RESPONSE, parseModified(m -> m.add("points",
                com.google.gson.JsonParser.parseString("[[1e309,0]]").getAsJsonArray())).failure());
        assertEquals(ShareFailure.INVALID_RESPONSE, parseModified(m -> {
            JsonArray p = new JsonArray();
            JsonArray xy = new JsonArray();
            xy.add("NaN");
            xy.add(0);
            p.add(xy);
            m.add("points", p);
        }).failure());
        assertEquals(ShareFailure.INVALID_RESPONSE, parseModified(m -> m.addProperty("fillOpacity", "0.5")).failure());
    }

    @Test
    void 座標が無いメモだけのboundsはnull() {
        Memo empty = sample(UUID.randomUUID(), "", 1, 0f, 0.5f, List.of());
        assertNull(ShareFormat.bounds(List.of(empty)));
        assertNotNull(ShareFormat.bounds(List.of(simple())));
    }

    private interface Mutator {
        void mutate(JsonObject memo);
    }

    private static ShareResult<ShareFormat.SharePayload> parseModified(Mutator mutator) {
        JsonObject root = ShareFormat.toJsonObject("minecraft:overworld", "0.6.0", List.of(simple()));
        JsonObject memo = root.getAsJsonArray("memos").get(0).getAsJsonObject();
        mutator.mutate(memo);
        ShareResult<ShareFormat.SharePayload> result = ShareFormat.parse(root.toString());
        assertFalse(result.ok());
        return result;
    }
}
