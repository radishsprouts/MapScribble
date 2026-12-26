package io.github.radishsprouts.mapscribble.geom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.radishsprouts.mapscribble.model.MapPoint;
import io.github.radishsprouts.mapscribble.model.ShapeKind;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShapeGeometryTest {
    private static final MapPoint START = new MapPoint(0, 0);
    private static final MapPoint END = new MapPoint(40, 20);

    @Test
    void 直線は始点と終点の2点() {
        assertEquals(List.of(START, END), ShapeGeometry.points(ShapeKind.LINE, START, END, 100));
    }

    @Test
    void 四角は対角2点から4隅を作る() {
        assertEquals(List.of(
                new MapPoint(0, 0), new MapPoint(40, 0), new MapPoint(40, 20), new MapPoint(0, 20)),
                ShapeGeometry.points(ShapeKind.RECT, START, END, 100));
        // 逆向きにドラッグしても同じ4隅（順序は始点基準）
        assertEquals(List.of(
                new MapPoint(40, 20), new MapPoint(0, 20), new MapPoint(0, 0), new MapPoint(40, 0)),
                ShapeGeometry.points(ShapeKind.RECT, END, START, 100));
    }

    @Test
    void 円はドラッグ矩形に内接する楕円() {
        List<MapPoint> points = ShapeGeometry.points(ShapeKind.CIRCLE, START, END, 100);
        assertEquals(ShapeGeometry.CIRCLE_POINTS, points.size());
        // 中心 (20, 10)、半径 x 20 / z 10。角度0の点は右端
        assertEquals(40.0, points.get(0).x(), 1e-9);
        assertEquals(10.0, points.get(0).z(), 1e-9);
        double minX = points.stream().mapToDouble(MapPoint::x).min().orElseThrow();
        double maxZ = points.stream().mapToDouble(MapPoint::z).max().orElseThrow();
        assertEquals(0.0, minX, 1e-9);
        assertEquals(20.0, maxZ, 1e-9);
    }

    @Test
    void 矢印は終点に羽根が付く() {
        List<MapPoint> points = ShapeGeometry.points(ShapeKind.ARROW, START, new MapPoint(100, 0), 1000);
        assertEquals(5, points.size());
        assertEquals(START, points.get(0));
        assertEquals(new MapPoint(100, 0), points.get(1));
        assertEquals(points.get(1), points.get(3), "終点を再訪して両方の羽根を描く");
        // 羽根の長さは軸の25%、終点から後ろへ開く
        for (int i : new int[] {2, 4}) {
            MapPoint wing = points.get(i);
            assertEquals(25.0, Math.hypot(wing.x() - 100, wing.z()), 1e-9);
            assertTrue(wing.x() < 100, "羽根は終点より後ろ");
        }
        assertTrue(points.get(2).z() > 0 && points.get(4).z() < 0, "羽根は軸の両側");
    }

    @Test
    void 矢印の羽根には上限がある() {
        List<MapPoint> points = ShapeGeometry.points(ShapeKind.ARROW, START, new MapPoint(1000, 0), 28);
        MapPoint wing = points.get(2);
        assertEquals(28.0, Math.hypot(wing.x() - 1000, wing.z()), 1e-9);
    }

    @Test
    void 成立判定は画面ピクセルの大きさで決まる() {
        // 四角・円は幅と高さの両方が5px以上
        assertTrue(ShapeGeometry.isValid(ShapeKind.RECT, 5, 5));
        assertFalse(ShapeGeometry.isValid(ShapeKind.RECT, 4.9, 100));
        assertFalse(ShapeGeometry.isValid(ShapeKind.CIRCLE, 100, 4.9));
        // 矢印・直線は長さが5px以上（斜めでもよい）
        assertTrue(ShapeGeometry.isValid(ShapeKind.LINE, 3, 4));
        assertFalse(ShapeGeometry.isValid(ShapeKind.ARROW, 3, 3));
        assertFalse(ShapeGeometry.isValid(ShapeKind.LINE, 0, 0));
    }
}
