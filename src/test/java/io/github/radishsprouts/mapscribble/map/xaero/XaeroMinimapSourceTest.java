package io.github.radishsprouts.mapscribble.map.xaero;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.radishsprouts.mapscribble.geom.MinimapGeometry;
import io.github.radishsprouts.mapscribble.map.api.XaeroMinimapView.Frame;
import org.junit.jupiter.api.Test;

/** View が返す生の値から、枠の幾何（物理ピクセル）への換算。リフレクションをやめた後も換算の結果が変わらないことを固定する。 */
class XaeroMinimapSourceTest {
    private static final Object DIM = new Object();

    @Test
    void 設定サイズと枠の実寸が合っていれば設定サイズの半辺を使い北固定は90度() {
        // padPhys = 9 * 1.5 = 13.5、innerFromSize = 128 * 1.5 / 4 = 48、innerFromFrame = (61.5 * 2 - 27) / 2 = 48
        Frame frame = new Frame(10, 20, 61.5, 1.5, 128, 2.0, 1, true, 100.5, -200.25, DIM);
        MinimapGeometry g = XaeroMinimapSource.toGeometry(frame, 2.0, 30.0);
        assertEquals(10 * 2 + 13.5 + 48, g.centerPhysX(), 1e-9);
        assertEquals(20 * 2 + 13.5 + 48, g.centerPhysY(), 1e-9);
        assertEquals(48.0, g.innerHalfPhys(), 1e-9);
        assertEquals(2.0 * 1.5 / 2.0, g.blockPxPhys(), 1e-9);
        assertEquals(90.0, g.renderAngle(), 1e-9);
        assertTrue(g.circular());
        assertEquals(100.5, g.worldX(), 1e-9);
        assertEquals(-200.25, g.worldZ(), 1e-9);
        assertSame(DIM, g.dimension());
    }

    @Test
    void 食い違いが許容を超えたら枠の実寸の半辺を採り北固定でなければカメラの向きから決める() {
        // innerFromFrame = (40 * 2 - 27) / 2 = 26.5。innerFromSize の 48 とは 2 以上離れる
        Frame frame = new Frame(10, 20, 40, 1.5, 128, 2.0, 0, false, 0, 0, DIM);
        MinimapGeometry g = XaeroMinimapSource.toGeometry(frame, 2.0, 30.0);
        assertEquals(26.5, g.innerHalfPhys(), 1e-9);
        assertEquals(10 * 2 + 13.5 + 26.5, g.centerPhysX(), 1e-9);
        assertEquals(-90.0 - 30.0, g.renderAngle(), 1e-9);
        assertFalse(g.circular());
    }

    @Test
    void 食い違いが許容の内なら設定サイズの半辺を採る() {
        // innerFromFrame = (60.5 * 2 - 27) / 2 = 47。innerFromSize の 48 との差は 1 で、許容の 2 未満
        Frame frame = new Frame(0, 0, 60.5, 1.5, 128, 1.0, 0, true, 0, 0, null);
        assertEquals(48.0, XaeroMinimapSource.toGeometry(frame, 2.0, 0.0).innerHalfPhys(), 1e-9);
    }

    @Test
    void ズームが0なら使えない値として捨てる() {
        Frame frame = new Frame(10, 20, 61.5, 1.5, 128, 0.0, 0, true, 0, 0, DIM);
        assertNull(XaeroMinimapSource.toGeometry(frame, 2.0, 0.0));
    }

    @Test
    void 枠が無いほど小さければ使えない値として捨てる() {
        // 枠の実寸の半辺は (13.5 * 2 - 27) / 2 = 0、設定サイズの半辺も 0
        Frame frame = new Frame(10, 20, 13.5, 1.5, 0, 2.0, 0, true, 0, 0, DIM);
        assertNull(XaeroMinimapSource.toGeometry(frame, 2.0, 0.0));
    }

    @Test
    void NaNの座標は使えない値として捨てる() {
        Frame frame = new Frame(10, 20, 61.5, 1.5, 128, 2.0, 0, true, Double.NaN, 0, DIM);
        assertNull(XaeroMinimapSource.toGeometry(frame, 2.0, 0.0));
    }
}
