package io.github.radishsprouts.mapscribble.map.ftb.mixin;

//? if >=1.21.11 {
import dev.ftb.mods.ftbchunks.client.gui.map.LargeMapScreen;
import dev.ftb.mods.ftbchunks.client.gui.map.RegionMapPanel;
//?} else {
/*import dev.ftb.mods.ftbchunks.client.gui.LargeMapScreen;
import dev.ftb.mods.ftbchunks.client.gui.RegionMapPanel;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// FTB Chunks の新しい形（2001.1.3 以降）の LargeMapScreen の非公開メンバーを、型付きで読む・書く入口（設計書 13.2.1）。
// regionPanel は private final（getter だけ）、grabbed はパッケージ可視で final ではない（setter。@Mutable は要らない）。
// 2111 以降は LargeMapScreen / RegionMapPanel が client.gui.map に移っている（上の Stonecutter の分岐）。
// remap = false: 当てる先のフィールドは FTB 自身の名前で、Minecraft の難読化名を持たない（設計書 13.2.3）
@Mixin(value = LargeMapScreen.class, remap = false)
public interface LargeMapScreenAccessor {
    @Accessor("regionPanel")
    RegionMapPanel mapscribble$getRegionPanel();

    @Accessor("grabbed")
    void mapscribble$setGrabbed(int value);
}
