package io.github.radishsprouts.mapscribble.map.jm5.mixin;

import journeymap.client.render.map.GridRenderer;
import journeymap.client.ui.fullscreen.Fullscreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * JourneyMap 5 の {@code Fullscreen} の非公開メンバーを開ける Accessor（設計書 13.2.1・13.2.3）。
 * 地図 MOD 自身のフィールド名を当てるので {@code remap = false}（refmap は使わない）。
 * 適用の可否は {@code MapMixinPlugin} が {@code MapGate} で決める。
 */
@Mixin(value = Fullscreen.class, remap = false)
public interface FullscreenAccessor {
    /** {@code private static final GridRenderer gridRenderer}（中心・倍率・ディメンションの取得元）。 */
    @Accessor("gridRenderer")
    static GridRenderer mapscribble$gridRenderer() {
        throw new AssertionError();
    }

    /** {@code private Boolean isScrolling}。偽を書いて地図自身のドラッグを止める。 */
    @Accessor("isScrolling")
    void mapscribble$setIsScrolling(Boolean value);
}
