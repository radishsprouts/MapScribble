package io.github.radishsprouts.mapscribble.map.xmm;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Xaero's Minimap 1.21.11 以降（25.3.0 以降）の {@code MinimapPipRenderState} の private のフィールドを読む Accessor
 * （設計書 13.2.1）。{@code getBoxSize()}・{@code getMinimapScale()} は public なので Accessor は要らない。
 *
 * <p>対象を型ではなく名前で指定し {@code @Pseudo} にしているのは、このクラスを全構成で同じ形でコンパイルするため。
 * {@code MinimapPipRenderState} が無い版（1.21.4 以前の Xaero's Minimap）では、対象が見つからなくても
 * Mixin は何もせず飛ばす。{@code MinimapPipRenderState$Enlarged} は子クラスなので、同じ Accessor で読める。
 * 当てるかどうかは {@code MapMixinPlugin} が {@code MapGate} で決める。
 */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.render.MinimapPipRenderState", remap = false)
public interface MinimapPipRenderStateAccessor {
    @Accessor(value = "x", remap = false)
    int mapscribble$getX();

    @Accessor(value = "y", remap = false)
    int mapscribble$getY();

    @Accessor(value = "shouldRender", remap = false)
    boolean mapscribble$getShouldRender();
}
