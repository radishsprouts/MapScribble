package io.github.radishsprouts.mapscribble.share;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.radishsprouts.mapscribble.geom.Rect;
import io.github.radishsprouts.mapscribble.model.MapPoint;
import io.github.radishsprouts.mapscribble.model.Memo;
import io.github.radishsprouts.mapscribble.model.MemoKind;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShareTextTest {
    private static Memo memo(MemoKind kind, double x, double z) {
        return new Memo(UUID.randomUUID(), kind, List.of(new MapPoint(x, z)), 0xFFFFFF, 2, 0.3f, "", 0.75f, true,
                Instant.EPOCH, Instant.EPOCH);
    }

    @Test
    void 失敗理由を操作別の文言キーへ写す() {
        assertEquals("mapscribble.share.error.network",
                ShareText.errorKey(ShareText.Operation.EXPORT, ShareFailure.NETWORK));
        assertEquals("mapscribble.share.error.not_found",
                ShareText.errorKey(ShareText.Operation.IMPORT, ShareFailure.NOT_FOUND));
        assertEquals("mapscribble.share.deleted.gone",
                ShareText.errorKey(ShareText.Operation.DELETE, ShareFailure.NOT_FOUND));
        assertEquals("mapscribble.share.error.token",
                ShareText.errorKey(ShareText.Operation.DELETE, ShareFailure.FORBIDDEN));
        assertEquals("mapscribble.share.error.newer",
                ShareText.errorKey(ShareText.Operation.IMPORT, ShareFailure.UNSUPPORTED_FORMAT));
        assertEquals("mapscribble.share.error.format",
                ShareText.errorKey(ShareText.Operation.IMPORT, ShareFailure.INVALID_FORMAT));
        assertEquals("mapscribble.share.error.reply_export",
                ShareText.errorKey(ShareText.Operation.EXPORT, ShareFailure.INVALID_RESPONSE));
        assertEquals("mapscribble.share.error.reply_import",
                ShareText.errorKey(ShareText.Operation.IMPORT, ShareFailure.INVALID_RESPONSE));
        assertEquals("mapscribble.share.error.ledger",
                ShareText.errorKey(ShareText.Operation.EXPORT, ShareFailure.LEDGER_BROKEN));
        assertEquals("mapscribble.share.error.save",
                ShareText.errorKey(ShareText.Operation.IMPORT, ShareFailure.SAVE_FAILED));
        assertEquals("mapscribble.share.error.off",
                ShareText.errorKey(ShareText.Operation.EXPORT, ShareFailure.DISABLED));
        assertEquals("mapscribble.share.error.reply_import",
                ShareText.errorKey(ShareText.Operation.IMPORT, ShareFailure.TOO_LARGE));
        assertNull(ShareText.errorKey(ShareText.Operation.IMPORT, ShareFailure.CONTEXT_CHANGED));
    }

    @Test
    void 種類別内訳と範囲フィルタとディメンション名() {
        List<Memo> memos = List.of(
                memo(MemoKind.REGION, 0, 0),
                memo(MemoKind.REGION, 100, 100),
                memo(MemoKind.TEXT, 5, 5));
        ShareText.KindCounts kc = ShareText.countKinds(memos);
        assertEquals(new ShareText.KindCounts(3, 2, 0, 1), kc);
        assertEquals(2, ShareText.filterVisible(memos, new Rect(-10, -10, 10, 10)).size());
        assertEquals("mapscribble.dimension.overworld", ShareText.dimensionTranslationKey("minecraft:overworld"));
        assertEquals("mapscribble.dimension.the_nether", ShareText.dimensionTranslationKey("minecraft:the_nether"));
        assertEquals("mapscribble.dimension.the_end", ShareText.dimensionTranslationKey("minecraft:the_end"));
        assertNull(ShareText.dimensionTranslationKey("twilightforest:twilight_forest"));
    }

    @Test
    void 日英の言語ファイルに6章の共有キーが全部ある() throws IOException {
        JsonObject ja = loadLang("/assets/mapscribble/lang/ja_jp.json");
        JsonObject en = loadLang("/assets/mapscribble/lang/en_us.json");
        String[] required = {
                "mapscribble.menu.share", "mapscribble.menu.share.off", "mapscribble.share.off.desc",
                "mapscribble.share.title", "mapscribble.share.tab.export", "mapscribble.share.tab.import",
                "mapscribble.share.tab.codes", "mapscribble.share.tab.selected",
                "mapscribble.share.consent.title", "mapscribble.share.consent.reaches.custom",
                "mapscribble.share.consent.kept.custom", "mapscribble.share.consent.delete.custom",
                "mapscribble.share.consent.more.custom", "mapscribble.share.preview.note",
                "mapscribble.share.error.record", "mapscribble.share.error.ledger", "mapscribble.share.error.reset",
                "mapscribble.msg.share_exported", "mapscribble.msg.share_export_failed",
                "mapscribble.msg.share_imported", "mapscribble.msg.share_import_undone"
        };
        // 全角空白は 1.18.2 の標準の文字に無く、四角い記号で出る
        assertFalse(ja.toString().contains("\u3000"), "ja_jp に全角空白がある");
        for (String key : required) {
            assertTrue(ja.has(key), "ja_jp missing: " + key);
            assertTrue(en.has(key), "en_us missing: " + key);
            assertFalse(ja.get(key).getAsString().isBlank(), "ja_jp blank: " + key);
            assertFalse(en.get(key).getAsString().isBlank(), "en_us blank: " + key);
        }
        assertEquals(ja.keySet(), en.keySet());
    }

    private static JsonObject loadLang(String resourcePath) throws IOException {
        try (InputStream in = ShareTextTest.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("resource not found: " + resourcePath);
            }
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return JsonParser.parseString(text).getAsJsonObject();
        }
    }
}
