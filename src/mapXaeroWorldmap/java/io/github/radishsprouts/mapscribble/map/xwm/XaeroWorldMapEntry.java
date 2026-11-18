package io.github.radishsprouts.mapscribble.map.xwm;

import io.github.radishsprouts.mapscribble.map.api.XaeroWorldMapView;

/**
 * Xaero's World Map の形の入口（隔離用。設計書 13.5）。main は {@code MapGate.allowed(XAERO_WORLDMAP)} が真の時だけ
 * {@link #create()} を呼ぶので、地図 MOD が入っていない時にこの形のクラスは読み込まれない。
 * 戻りの型は mapapi の View なので、main は地図 MOD の型に触れない。
 *
 * <p>雛形: View の実装（{@code GuiMapAccessor} を使う型付きの呼び出し）は U8b が書く。それまでは null を返し、
 * main は今の adapter のまま動く。
 */
public final class XaeroWorldMapEntry {
    private XaeroWorldMapEntry() {
    }

    public static XaeroWorldMapView create() {
        return null;
    }
}
