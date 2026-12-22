package io.github.radishsprouts.mapscribble.share;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.radishsprouts.mapscribble.geom.Rect;
import io.github.radishsprouts.mapscribble.model.MapPoint;
import io.github.radishsprouts.mapscribble.model.Memo;
import io.github.radishsprouts.mapscribble.model.MemoKind;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SharePickStateTest {
    private static Memo pointMemo(double x, double z) {
        return new Memo(UUID.randomUUID(), MemoKind.TEXT, List.of(new MapPoint(x, z)), 0xFFFFFF, 2, 0.3f, "a",
                0.75f, true, Instant.EPOCH, Instant.EPOCH);
    }

    @Test
    void クリック切替_ドラッグ追加_確定_キャンセルが正しく動く() {
        Memo m1 = pointMemo(10, 10);
        Memo m2 = pointMemo(20, 20);
        Memo m3 = pointMemo(100, 100);
        List<Memo> all = List.of(m1, m2, m3);
        SharePickState pick = new SharePickState();

        pick.begin(all);
        assertTrue(pick.isActive());
        pick.toggle(m1.id());
        assertEquals(1, pick.count());
        pick.toggle(m1.id());
        assertEquals(0, pick.count());

        pick.toggle(m1.id());
        pick.finish();
        assertFalse(pick.isActive());
        assertEquals(1, pick.count());

        // 2 回目はキャンセルで 1 件目だけに戻る
        pick.begin(all);
        assertEquals(2, pick.addInRect(all, new Rect(0, 0, 50, 50)) + (pick.isPicked(m1.id()) ? 1 : 0));
        assertTrue(pick.isPicked(m1.id()));
        assertTrue(pick.isPicked(m2.id()));
        pick.cancel();
        assertFalse(pick.isActive());
        assertTrue(pick.isPicked(m1.id()));
        assertFalse(pick.isPicked(m2.id()));
    }

    @Test
    void ドラッグしきい値は4画面ピクセルで_削除メモと切替で外れる() {
        SharePickState pick = new SharePickState();
        Memo m1 = pointMemo(0, 0);
        pick.begin(List.of(m1));
        pick.toggle(m1.id());

        pick.onPointerDown(10, 10);
        pick.onPointerMove(11, 10, 2); // 2 物理 px
        assertFalse(pick.isDragging());
        pick.onPointerMove(12, 10, 2); // 4 物理 px
        assertTrue(pick.isDragging());
        assertTrue(pick.onPointerUp(12, 10, 2));

        // 消えたメモは prune で外れる
        pick.prune(List.of());
        assertEquals(0, pick.count());

        pick.toggle(m1.id());
        pick.discardAll();
        assertFalse(pick.isActive());
        assertEquals(0, pick.count());
    }
}
