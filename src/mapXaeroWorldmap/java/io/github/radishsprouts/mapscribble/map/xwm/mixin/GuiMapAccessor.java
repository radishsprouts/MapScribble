package io.github.radishsprouts.mapscribble.map.xwm.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import xaero.map.gui.GuiMap;

/**
 * Xaero's World Map の {@code GuiMap} の非公開フィールドを開ける Accessor（設計書 13.2.1・13.2.3）。
 * 地図 MOD 自身のフィールド名を当てるので {@code remap = false}（refmap は使わない）。
 * 適用の可否は {@code MapMixinPlugin} が {@code MapGate} で決める。
 */
@Mixin(value = GuiMap.class, remap = false)
public interface GuiMapAccessor {
    @Accessor("cameraX")
    double mapscribble$getCameraX();

    @Accessor("cameraX")
    void mapscribble$setCameraX(double value);

    @Accessor("cameraZ")
    double mapscribble$getCameraZ();

    @Accessor("cameraZ")
    void mapscribble$setCameraZ(double value);

    @Accessor("scale")
    double mapscribble$getScale();

    @Accessor("mouseDownPosX")
    void mapscribble$setMouseDownPosX(int value);

    @Accessor("mouseDownPosY")
    void mapscribble$setMouseDownPosY(int value);
}
