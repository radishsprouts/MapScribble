package io.github.radishsprouts.mapscribble.map.xmm;

import io.github.radishsprouts.mapscribble.map.api.XaeroMinimapView;

/**
 * Xaero's Minimap 新経路の形の入口（隔離用。設計書 13.5）。main は {@code MapGate.allowed(XAERO_MINIMAP)} が真の時だけ
 * {@link #create()} を呼ぶ。戻りの型は mapapi の View なので、Xaero's Minimap の型は main から見えない。
 *
 * <p>新経路は、設定を xaero.lib の設定（{@code HudMod#getHudConfigs}）から読む版（25.3.2 以降）。
 */
public final class XaeroMinimapEntry {
    private XaeroMinimapEntry() {
    }

    public static XaeroMinimapView create() {
        return new XaeroMinimapNewView();
    }
}
