package io.github.radishsprouts.mapscribble.map.xwm.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import xaero.map.gui.GuiMap;

/**
 * 表示中のディメンション（{@code lastNonNullViewedDimensionId}）を読む Accessor。
 * このフィールドは Xaero's World Map 1.37.0 から（それ未満には無い）ので、{@code GuiMapAccessor} とは別にし、
 * {@code MapMixinPlugin} が版が {@code map_xwm_dim_min} 以上の時だけ当てる（設計書 13.2.1・13.2.4）。
 */
@Mixin(value = GuiMap.class, remap = false)
public interface GuiMapDimensionAccessor {
    @Accessor("lastNonNullViewedDimensionId")
    ResourceKey<Level> mapscribble$getDimension();
}
