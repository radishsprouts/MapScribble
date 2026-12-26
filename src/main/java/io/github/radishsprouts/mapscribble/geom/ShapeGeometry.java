package io.github.radishsprouts.mapscribble.geom;

import io.github.radishsprouts.mapscribble.model.MapPoint;
import io.github.radishsprouts.mapscribble.model.ShapeKind;
import java.util.ArrayList;
import java.util.List;

/**
 * 図形ツールの点列生成（0.7.0）。ドラッグの始点と終点から、保存する点列を作る純粋な計算。
 *
 * <p>四角と円は対角2点で決まる（円はドラッグ矩形に内接する楕円）。矢印と直線は始点から終点へ引く。
 * 生成した点列は間引きや重複除去を通さない（矢印の終点の再訪が壊れるため）。
 */
public final class ShapeGeometry {
    /** 円の輪郭を近似する点の数。半径500pxでも誤差は約1pxに収まる。 */
    public static final int CIRCLE_POINTS = 48;
    /** 矢印の羽根の長さの、軸の長さに対する割合。 */
    public static final double ARROW_HEAD_RATIO = 0.25;
    /** 矢印の羽根の長さの上限（作成時の画面上の物理ピクセル）。ズームアウト時に羽根だけ巨大にならないため。 */
    public static final double ARROW_HEAD_MAX_PIXELS = 28.0;
    /** 羽根が軸と作る角度（度）。終点から後ろへ開く。 */
    private static final double ARROW_HEAD_ANGLE_DEGREES = 30.0;
    /** 図形として成立する最小の大きさ（画面上の物理ピクセル）。 */
    public static final double MIN_SIZE_PIXELS = 5.0;

    private ShapeGeometry() {
    }

    /**
     * ドラッグの始点と終点から点列を作る。
     *
     * @param headMaxWorld 矢印の羽根の長さの上限（ワールド座標）。作成時の画面倍率から換算して渡す
     */
    public static List<MapPoint> points(ShapeKind kind, MapPoint start, MapPoint end, double headMaxWorld) {
        return switch (kind) {
            case LINE -> List.of(start, end);
            case ARROW -> arrow(start, end, headMaxWorld);
            case RECT -> List.of(
                    new MapPoint(start.x(), start.z()),
                    new MapPoint(end.x(), start.z()),
                    new MapPoint(end.x(), end.z()),
                    new MapPoint(start.x(), end.z()));
            case CIRCLE -> circle(start, end);
        };
    }

    private static List<MapPoint> arrow(MapPoint start, MapPoint end, double headMaxWorld) {
        double dx = end.x() - start.x();
        double dz = end.z() - start.z();
        double length = Math.hypot(dx, dz);
        if (length == 0) {
            return List.of(start, end);
        }
        double head = Math.min(length * ARROW_HEAD_RATIO, headMaxWorld);
        double angle = Math.atan2(dz, dx);
        double spread = Math.toRadians(ARROW_HEAD_ANGLE_DEGREES);
        MapPoint wing1 = new MapPoint(
                end.x() - head * Math.cos(angle - spread),
                end.z() - head * Math.sin(angle - spread));
        MapPoint wing2 = new MapPoint(
                end.x() - head * Math.cos(angle + spread),
                end.z() - head * Math.sin(angle + spread));
        // 終点を再訪して両方の羽根を1本の折れ線で描く
        return List.of(start, end, wing1, end, wing2);
    }

    private static List<MapPoint> circle(MapPoint start, MapPoint end) {
        double cx = (start.x() + end.x()) / 2.0;
        double cz = (start.z() + end.z()) / 2.0;
        double rx = Math.abs(end.x() - start.x()) / 2.0;
        double rz = Math.abs(end.z() - start.z()) / 2.0;
        List<MapPoint> points = new ArrayList<>(CIRCLE_POINTS);
        for (int i = 0; i < CIRCLE_POINTS; i++) {
            double angle = 2.0 * Math.PI * i / CIRCLE_POINTS;
            points.add(new MapPoint(cx + rx * Math.cos(angle), cz + rz * Math.sin(angle)));
        }
        return List.copyOf(points);
    }

    /**
     * ドラッグの大きさが図形として成立するか。四角・円は幅と高さの両方、矢印・直線は長さで判定する
     * （面積だけだと潰れた図形が通るため）。
     *
     * @param widthPixels  ドラッグの横の大きさ（画面上の物理ピクセル）
     * @param heightPixels ドラッグの縦の大きさ（画面上の物理ピクセル）
     */
    public static boolean isValid(ShapeKind kind, double widthPixels, double heightPixels) {
        return switch (kind) {
            case RECT, CIRCLE -> widthPixels >= MIN_SIZE_PIXELS && heightPixels >= MIN_SIZE_PIXELS;
            case ARROW, LINE -> Math.hypot(widthPixels, heightPixels) >= MIN_SIZE_PIXELS;
        };
    }
}
