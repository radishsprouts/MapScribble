package io.github.radishsprouts.mapscribble.map.xmmlegacy;

import io.github.radishsprouts.mapscribble.map.api.XaeroMinimapView;

/**
 * Xaero's Minimap 旧経路の形の入口（隔離用。設計書 13.5）。main は {@code MapGate.allowed(XAERO_MINIMAP_LEGACY)} が
 * 真の時だけ {@link #create()} を呼ぶ。戻りの型は mapapi の View なので、Xaero's Minimap の型は main から見えない。
 *
 * <p>旧経路は、設定を旧い {@code ModSettings}（{@code HudMod#getSettings}）から読む版（24.6.1〜25.2.x）。
 */
public final class XaeroMinimapLegacyEntry {
    private XaeroMinimapLegacyEntry() {
    }

    public static XaeroMinimapView create() {
        return new XaeroMinimapLegacyView();
    }
}
