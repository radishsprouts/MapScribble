package io.github.radishsprouts.mapscribble.map.xmm;

import io.github.radishsprouts.mapscribble.map.api.XaeroMinimapView;

/**
 * Xaero's Minimap 新経路の形の入口（隔離用。設計書 13.5）。main は {@code MapGate.allowed(XAERO_MINIMAP)} が真の時だけ
 * {@link #create()} を呼ぶ。戻りの型は mapapi の View。
 *
 * <p>雛形: View の実装は U8c が書く。それまでは null を返し、main は今の取得経路のまま動く。
 */
public final class XaeroMinimapEntry {
    private XaeroMinimapEntry() {
    }

    public static XaeroMinimapView create() {
        return null;
    }
}
