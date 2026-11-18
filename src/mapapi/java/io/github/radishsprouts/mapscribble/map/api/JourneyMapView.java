package io.github.radishsprouts.mapscribble.map.api;

import net.minecraft.client.gui.screens.Screen;

/**
 * JourneyMap 5 の全画面マップから、生の値を読む・書く入口（設計書 13.5）。
 * 実装は {@code mapJourneymap5} のソースセットが、地図 MOD の型を型付きで呼んで書く。
 */
public interface JourneyMapView {
    /** この画面は JourneyMap 5 の全画面マップか。 */
    boolean handles(Screen screen);

    /** 中心のワールド X。 */
    double centerX(Screen screen);

    /** 中心のワールド Z。 */
    double centerZ(Screen screen);

    /** 1 ブロックあたりのピクセル数（{@code UIState.blockSize}）。 */
    double blockSize(Screen screen);

    /** 表示中のディメンション。取れなければ null。 */
    Object dimension(Screen screen);

    /** 地図の中心をワールド座標で動かす（{@code centerOn}）。 */
    void centerOn(Screen screen, double x, double z);

    /** 地図自身のドラッグを止める（{@code isScrolling} を偽に戻す）。 */
    void stopScrolling(Screen screen);
}
