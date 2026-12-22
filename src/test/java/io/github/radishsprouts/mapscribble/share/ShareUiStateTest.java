package io.github.radishsprouts.mapscribble.share;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.radishsprouts.mapscribble.model.MapPoint;
import io.github.radishsprouts.mapscribble.model.Memo;
import io.github.radishsprouts.mapscribble.model.MemoKind;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShareUiStateTest {
    private static ShareLedger.Entry entry(String code, long createdAt) {
        return new ShareLedger.Entry(code, "tok", "https://mapscribble.kaiware.games",
                1, "minecraft:overworld", createdAt, createdAt + 1000L);
    }

    private static Memo memo() {
        return new Memo(UUID.randomUUID(), MemoKind.TEXT, List.of(new MapPoint(0, 0)), 0xFFFFFF, 2, 0.3f, "a",
                0.75f, true, Instant.EPOCH, Instant.EPOCH);
    }

    @Test
    void 消した後は同じ位置の行を選び_末尾なら最後を選ぶ() {
        ShareUiState ui = new ShareUiState();
        ShareLedger.Entry e1 = entry("AAAA0001", 300);
        ShareLedger.Entry e2 = entry("BBBB0002", 200);
        ShareLedger.Entry e3 = entry("CCCC0003", 100);
        ui.setLedgerState(new ShareCoordinator.LedgerState(ShareLedger.ReadStatus.OK, List.of(e1, e2, e3)));
        assertEquals("AAAA0001", ui.selectedCode());

        // 真ん中を消したら同じ位置（e3）へ
        ui.setSelectedCode("BBBB0002");
        ui.setLedgerState(new ShareCoordinator.LedgerState(ShareLedger.ReadStatus.OK, List.of(e1, e3)));
        assertEquals("CCCC0003", ui.selectedCode());

        // 末尾を消したら最後の行（e1）へ
        ui.setLedgerState(new ShareCoordinator.LedgerState(ShareLedger.ReadStatus.OK, List.of(e1)));
        assertEquals("AAAA0001", ui.selectedCode());

        // 最後の 1 件を消したら null
        ui.setLedgerState(new ShareCoordinator.LedgerState(ShareLedger.ReadStatus.OK, List.of()));
        assertNull(ui.selectedCode());
    }

    @Test
    void 自分のコードを開いた時は一番新しい行を選び_開いている間は選んだ行を保つ() {
        ShareUiState ui = new ShareUiState();
        ShareLedger.Entry e1 = entry("AAAA0001", 100);
        ShareLedger.Entry e2 = entry("BBBB0002", 200);
        ui.setLedgerState(new ShareCoordinator.LedgerState(ShareLedger.ReadStatus.OK, List.of(e1)));
        ui.setLedgerState(new ShareCoordinator.LedgerState(ShareLedger.ReadStatus.OK, List.of(e2, e1)));
        ui.setTab(ShareText.Tab.CODES);
        assertEquals("BBBB0002", ui.selectedCode());

        ui.setSelectedCode("AAAA0001");
        ui.setTab(ShareText.Tab.CODES);
        assertEquals("AAAA0001", ui.selectedCode());

        ui.setTab(ShareText.Tab.EXPORT);
        ui.setTab(ShareText.Tab.CODES);
        assertEquals("BBBB0002", ui.selectedCode());
    }

    @Test
    void 共有から地図の選択モードを経て戻る往復で状態が残り_地図閉鎖では捨てる() {
        ShareSession.onDisconnect();
        Memo m = memo();
        ShareSession.uiState().setTab(ShareText.Tab.EXPORT);
        ShareSession.pickState().begin(List.of(m));
        ShareSession.pickState().toggle(m.id());

        // 印付き遷移では選択とタブ記憶を捨てない
        ShareSession.transitionToShare(ShareSession::onMapScreenClosed);
        assertTrue(ShareSession.pickState().isActive());
        assertTrue(ShareSession.pickState().isPicked(m.id()));

        // 選び終えてもう一度印付き遷移で戻っても残る
        ShareSession.pickState().finish();
        ShareSession.uiState().setExportScope(ShareText.ExportScope.PICKED);
        ShareSession.transitionToShare(ShareSession::onMapScreenClosed);
        assertTrue(ShareSession.pickState().isPicked(m.id()));
        assertEquals(ShareText.ExportScope.PICKED, ShareSession.uiState().exportScope());

        // 印なしで地図が閉じたら選択モード中でも捨てる
        ShareSession.pickState().begin(List.of(m));
        ShareSession.uiState().setTab(ShareText.Tab.CODES);
        ShareSession.onMapScreenClosed();
        assertFalse(ShareSession.pickState().isActive());
        assertEquals(0, ShareSession.pickState().count());
        assertEquals(ShareText.Tab.EXPORT, ShareSession.uiState().tab());

        ShareSession.onDisconnect();
    }

    @Test
    void 画面を閉じた時の掃除でbusyや取り込み件数を消す() {
        ShareUiState ui = new ShareUiState();
        ui.setTab(ShareText.Tab.IMPORT);
        ui.setBusy(true, "preview");
        ui.setImportedCount(3);
        ui.setCodesMessage(new ShareUiState.StatusMessage("x", ShareUiState.MessageTone.ERROR));
        ui.clearTransientOnClose("");
        assertFalse(ui.isBusy());
        assertEquals(0, ui.importedCount());
        assertNull(ui.importedToken());
        assertNull(ui.codesMessage());
        assertEquals(ShareText.Tab.IMPORT, ui.tab());
    }
}
