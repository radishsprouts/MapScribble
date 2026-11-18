package io.github.radishsprouts.mapscribble.map.ftb.mixin;

//? if >=1.21.11 {
import dev.ftb.mods.ftbchunks.client.gui.map.RegionMapPanel;
//?} else {
/*import dev.ftb.mods.ftbchunks.client.gui.RegionMapPanel;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// FTB Chunks の新しい形の RegionMapPanel のパッケージ可視のフィールド（地図の原点の領域）を読む入口（設計書 13.2.1）
@Mixin(value = RegionMapPanel.class, remap = false)
public interface RegionMapPanelAccessor {
    @Accessor("regionMinX")
    int mapscribble$getRegionMinX();

    @Accessor("regionMinZ")
    int mapscribble$getRegionMinZ();
}
