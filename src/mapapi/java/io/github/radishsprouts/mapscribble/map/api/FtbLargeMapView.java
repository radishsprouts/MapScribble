package io.github.radishsprouts.mapscribble.map.api;

import net.minecraft.client.gui.screens.Screen;

/**
 * FTB Chunks の大きな地図（{@code LargeMapScreen}）から、生の値を読む・書く入口（設計書 13.5）。
 * 古い形（〜2001.1.2）と新しい形（2001.1.3〜）は同じインターフェースを別のソースセットで実装する。
 * 領域の大きさ・原点からワールド座標への換算（{@code Projection}）は main の adapter が行う。
 */
public interface FtbLargeMapView {
    /** この画面は FTB Chunks の大きな地図（ScreenWrapper の中身が LargeMapScreen）か。 */
    boolean handles(Screen screen);

    /** 領域 1 枚の GUI 上の大きさ（{@code getRegionTileSize} / {@code getRegionButtonSize}）。 */
    int regionTileSize(Screen screen);

    /** 領域パネルの、スクロール位置から画面上の位置を引いた X（{@code getScrollX() - getX()}）。 */
    double panelScrollX(Screen screen);

    /** 領域パネルの、スクロール位置から画面上の位置を引いた Y。 */
    double panelScrollY(Screen screen);

    /** 領域パネルの原点の領域 X（{@code regionMinX}）。 */
    int regionMinX(Screen screen);

    /** 領域パネルの原点の領域 Z（{@code regionMinZ}）。 */
    int regionMinZ(Screen screen);

    /** 表示中のディメンション。取れなければ null。 */
    Object dimension(Screen screen);

    /** 領域パネルをスクロールする（GUI 座標の差）。 */
    void scrollBy(Screen screen, double dx, double dy);

    /** 地図自身のドラッグを止める（{@code grabbed} を 0 に戻す）。 */
    void stopGrab(Screen screen);
}
