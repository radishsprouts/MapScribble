package io.github.radishsprouts.mapscribble.map.api;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * 地図 MOD の Accessor（Mixin）を、版の範囲の中でだけ当てる（設計書 13.2.4）。
 *
 * <p>Mixin の設定ファイルは形ごとに 1 つ（{@code mapscribble.jm5.mixins.json} 等）で、全部が
 * このクラスを {@code "plugin"} に指定する。{@link #onLoad} で、設定の Mixin パッケージから自分がどの形かを決め、
 * {@link #shouldApplyMixin} で {@link MapGate#allowed} を返す。クラスの有無は名前で探さず、版だけで決める。
 *
 * <p>ローダーの版の情報がまだ読めない時は {@link MapGate} が false を返すので、Accessor は当たらず連携は無効になる
 * （設定は {@code "required": false} なので、ゲームは止まらない）。
 */
public final class MapMixinPlugin implements IMixinConfigPlugin {
    private MapShape shape;

    @Override
    public void onLoad(String mixinPackage) {
        shape = shapeOf(mixinPackage);
    }

    /** Mixin のパッケージ名（{@code ....map.xwm} 等）の区切りから形を決める。決められなければ null（何も当てない）。 */
    static MapShape shapeOf(String mixinPackage) {
        if (mixinPackage == null) {
            return null;
        }
        for (String part : mixinPackage.split("\\.")) {
            switch (part) {
                case "jm5":
                    return MapShape.JOURNEYMAP5;
                case "xwm":
                    return MapShape.XAERO_WORLDMAP;
                case "xmm":
                    return MapShape.XAERO_MINIMAP;
                case "ftb":
                    return MapShape.FTB_CHUNKS;
                default:
                    break;
            }
        }
        return null;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (shape == null || !MapGate.allowed(shape)) {
            return false;
        }
        // Xaero's World Map の次元の Accessor は、フィールドのある版（map_xwm_dim_min 以上）でだけ当てる
        if (shape == MapShape.XAERO_WORLDMAP && mixinClassName.endsWith(".GuiMapDimensionAccessor")) {
            return MapGate.shouldApplyXaeroWorldmapDimension();
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
