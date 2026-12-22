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
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShareLedgerTest {
    @TempDir
    Path dir;

    @Test
    void 追加_一覧_検索_削除ができ_送り先を保持し_toStringに秘密を出さない() {
        Path file = dir.resolve(ShareLedger.FILE_NAME);
        ShareLedger ledger = new ShareLedger(file);
        assertEquals(ShareLedger.ReadStatus.MISSING, ledger.read().status());
        assertTrue(ledger.list().isEmpty());

        ShareLedger.Entry oldEntry = new ShareLedger.Entry("k7qx-m2pd", "super-secret-token",
                "https://mapscribble.kaiware.games/", 3, "minecraft:overworld", 1000L, 9000L);
        ShareLedger.Entry newEntry = new ShareLedger.Entry("r4tn-8whc", "another-secret",
                "https://custom.example.com", 5, "minecraft:the_nether", 2000L, 9500L);
        assertFalse(oldEntry.toString().contains("super-secret-token"));
        assertFalse(oldEntry.toString().contains("K7QXM2PD"));
        assertEquals("https://mapscribble.kaiware.games", oldEntry.endpoint());
        assertTrue(ledger.add(oldEntry));
        assertTrue(ledger.add(newEntry));
        assertFalse(Files.exists(dir.resolve(ShareLedger.FILE_NAME + ".tmp")));

        // 新しい順に並ぶ
        List<ShareLedger.Entry> list = ledger.list();
        assertEquals(2, list.size());
        assertEquals("R4TN8WHC", list.get(0).code());
        assertEquals("https://custom.example.com", list.get(0).endpoint());
        assertEquals("K7QXM2PD", list.get(1).code());
        assertEquals("super-secret-token", ledger.find("K7QX-M2PD").deleteToken());
        assertNotNull(ledger.find("k7qxm2pd"));

        assertTrue(ledger.remove("K7QX-M2PD"));
        assertNull(ledger.find("K7QXM2PD"));
        assertEquals(1, ledger.list().size());
    }

    @Test
    void 壊れた台帳は自動で退避や上書きをせず_明示リセットで別名に残る() throws IOException {
        Path file = dir.resolve(ShareLedger.FILE_NAME);
        Files.writeString(file, "{ broken json", StandardCharsets.UTF_8);

        ShareLedger ledger = new ShareLedger(file);
        ShareLedger.ReadResult res = ledger.read();
        assertEquals(ShareLedger.ReadStatus.BROKEN, res.status());
        assertTrue(res.entries().isEmpty());
        // 元ファイルがそのまま残っている
        assertTrue(Files.exists(file));
        assertEquals("{ broken json", Files.readString(file, StandardCharsets.UTF_8));

        // 壊れている間は追加・削除を拒否する
        ShareLedger.Entry e = new ShareLedger.Entry("K7QXM2PD", "tok", "https://mapscribble.kaiware.games",
                1, "minecraft:overworld", 1L, 2L);
        assertFalse(ledger.add(e));
        assertFalse(ledger.remove("K7QXM2PD"));
        assertEquals("{ broken json", Files.readString(file, StandardCharsets.UTF_8));

        // 明示的な作り直しで .broken-<日時> へ移して空で始める
        Instant now = Instant.parse("2026-12-22T01:02:03Z");
        assertTrue(ledger.resetBroken(now));
        assertFalse(Files.exists(file));
        long brokenFiles = Files.list(dir).filter(p -> p.getFileName().toString().startsWith("shares.json.broken-")).count();
        assertEquals(1, brokenFiles);
        assertEquals(ShareLedger.ReadStatus.MISSING, ledger.read().status());
        assertTrue(ledger.add(e));
    }
}
