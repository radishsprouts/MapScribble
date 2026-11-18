package io.github.radishsprouts.mapscribble.map.api;

import net.minecraft.client.gui.screens.Screen;

/**
 * Xaero's World Map の画面から、生の値を読む・書く入口（設計書 13.5）。
 * 実装は {@code mapXaeroWorldmap} のソースセットが、地図 MOD の型を型付きで呼んで書く。
 * 物理ピクセルへの換算（{@code Projection}）は main の adapter が行う。
 */
public interface XaeroWorldMapView {
    /** この画面は Xaero's World Map の地図画面か。 */
    boolean handles(Screen screen);

    /** 画面の中心のワールド X。 */
    double cameraX(Screen screen);

    /** 画面の中心のワールド Z。 */
    double cameraZ(Screen screen);

    /** 倍率（1 ブロックあたりの物理ピクセル数）。 */
    double scale(Screen screen);

    /** 表示中のディメンション。次元の Accessor を当てていない版（{@link MapGate#xaeroWorldmapDimensionApplied()} が偽）では null。 */
    Object dimension(Screen screen);

    /** 地図の中心を動かす。 */
    void setCamera(Screen screen, double x, double z);

    /** 地図自身のドラッグ処理を止める（マウスを押した位置を -1 に戻す）。 */
    void clearMouseDown(Screen screen);
}
