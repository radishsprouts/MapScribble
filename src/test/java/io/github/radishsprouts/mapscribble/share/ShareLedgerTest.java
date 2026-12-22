package io.github.radishsprouts.mapscribble.share;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShareLedgerTest {
    @TempDir
    Path dir;

    @Test
    void 追加_一覧_検索_削除ができ_toStringにトークンを出さない() {
        Path file = dir.resolve(ShareLedger.FILE_NAME);
        ShareLedger ledger = new ShareLedger(file);
        assertTrue(ledger.list().isEmpty());

        ShareLedger.Entry entry = new ShareLedger.Entry("k7qx-m2pd", "super-secret-token", 3,
                "minecraft:overworld", 1000L, 9000L);
        assertFalse(entry.toString().contains("super-secret-token"));
        assertTrue(ledger.add(entry));
        assertFalse(Files.exists(dir.resolve(ShareLedger.FILE_NAME + ".tmp")));

        List<ShareLedger.Entry> list = ledger.list();
        assertEquals(1, list.size());
        assertEquals("K7QXM2PD", list.get(0).code());
        assertEquals("K7QX-M2PD", list.get(0).formattedCode());
        assertEquals("super-secret-token", ledger.find("K7QX-M2PD").deleteToken());
        assertNotNull(ledger.find("k7qxm2pd"));

        assertTrue(ledger.remove("K7QX-M2PD"));
        assertNull(ledger.find("K7QXM2PD"));
        assertTrue(ledger.list().isEmpty());
    }

    @Test
    void 壊れた台帳は上書きせずbakへ退避してから空で始める() throws IOException {
        Path file = dir.resolve(ShareLedger.FILE_NAME);
        Files.writeString(file, "{ broken json", StandardCharsets.UTF_8);

        ShareLedger ledger = new ShareLedger(file);
        assertTrue(ledger.list().isEmpty());
        Path bak = dir.resolve(ShareLedger.FILE_NAME + ".bak");
        assertTrue(Files.exists(bak));
        assertEquals("{ broken json", Files.readString(bak, StandardCharsets.UTF_8));
        assertFalse(Files.exists(file));

        // 2 回目の破損でも既存 .bak を上書きしない
        Files.writeString(file, "{\"format\":99,\"shares\":[]}", StandardCharsets.UTF_8);
        assertTrue(ledger.list().isEmpty());
        Path bak1 = dir.resolve(ShareLedger.FILE_NAME + ".bak.1");
        assertTrue(Files.exists(bak1));
        assertEquals("{ broken json", Files.readString(bak, StandardCharsets.UTF_8));
    }
}
