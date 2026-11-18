package io.github.radishsprouts.mapscribble.map.api;

/**
 * Xaero's Minimap から、生の値を読む入口（設計書 13.5）。
 * 新経路（{@code mapXaeroMinimap}）と旧経路（{@code mapXaeroMinimapLegacy}）が、それぞれ別のソースセットで実装する。
 * 枠の幾何への換算（{@code MinimapGeometry}）は main の {@code XaeroMinimapSource} が行う。
 */
public interface XaeroMinimapView {
    /** ある瞬間のミニマップの生の値。 */
    record Frame(
            /** 枠の左上 X（GUI 座標）。 */
            double frameXGui,
            /** 枠の左上 Y（GUI 座標）。 */
            double frameYGui,
            /** 枠の一辺（GUI 座標）。 */
            double frameSideGui,
            /** ミニマップの倍率。 */
            double minimapScale,
            /** 設定のミニマップの大きさ。 */
            int minimapSize,
            /** ズーム。 */
            double zoom,
            /** 形（0 なら四角）。 */
            int shape,
            /** 北固定か。 */
            boolean northLocked,
            /** 中心のワールド X。 */
            double worldX,
            /** 中心のワールド Z。 */
            double worldZ,
            /** ミニマップが見せているディメンション。 */
            Object dimension) {
    }

    /** この環境で使えるか。 */
    boolean isAvailable();

    /** 今のフレームの生の値。描くべきでない時（隠れている・無効・取れない）は null。 */
    Frame frame(float partialTicks);
}
