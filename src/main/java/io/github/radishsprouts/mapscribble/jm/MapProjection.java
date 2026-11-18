package io.github.radishsprouts.mapscribble.jm;

import com.mojang.blaze3d.platform.Window;
import io.github.radishsprouts.mapscribble.geom.Projection;
import io.github.radishsprouts.mapscribble.map.api.MapModRanges;
import io.github.radishsprouts.mapscribble.map.api.ModVersions;
import io.github.radishsprouts.mapscribble.map.api.VersionCompare;
import java.util.Optional;
import journeymap.client.ui.fullscreen.Fullscreen;
import journeymap.api.v2.client.fullscreen.IFullscreen;
import journeymap.api.v2.client.util.UIState;
import net.minecraft.client.Minecraft;

/**
 * JourneyMap の全画面マップから、画面座標とワールド座標の変換（{@link Projection}）を作る。
 * 変換の式そのものは geom/Projection にあり、ここは材料を JourneyMap から取るだけ。
 */
final class MapProjection {
    /**
     * 型付きの getCenterBlockX(boolean) が使えるか。null は未判定。
     * 使えない版（jm6_center_min 未満）と、呼んだら LinkageError になった版は、UIState から読む経路に落とす。
     */
    private static volatile Boolean typedCenter;

    private MapProjection() {
    }

    private static boolean typedCenterAvailable() {
        Boolean cached = typedCenter;
        if (cached != null) {
            return cached;
        }
        boolean ok = true;
        String min = MapModRanges.JM6_CENTER_MIN;
        if (min != null) {
            Optional<String> version = ModVersions.version("journeymap");
            // 版が読めない・解釈できない時は型付きで試す（呼べなければ下の LinkageError で落とす）
            if (version.isPresent() && VersionCompare.isParsable(version.get())) {
                ok = VersionCompare.inRange(version.get(), min, null);
            }
        }
        typedCenter = ok;
        return ok;
    }

    /** 型付きで読む。使えない時は NaN。 */
    private static double typedCenter(IFullscreen fullscreen, boolean z) {
        if (!typedCenterAvailable() || !(fullscreen instanceof Fullscreen)) {
            return Double.NaN;
        }
        try {
            Fullscreen fs = (Fullscreen) fullscreen;
            return z ? fs.getCenterBlockZ(true) : fs.getCenterBlockX(true);
        } catch (LinkageError e) {
            typedCenter = Boolean.FALSE;
            return Double.NaN;
        }
    }

    static double getCenterBlockX(IFullscreen fullscreen) {
        if (fullscreen == null) {
            return 0.0;
        }
        double typed = typedCenter(fullscreen, false);
        if (!Double.isNaN(typed)) {
            return typed;
        }
        UIState state = fullscreen.getUiState();
        if (state != null) {
            if (state.blockBounds != null) {
                return (state.blockBounds.minX + state.blockBounds.maxX) / 2.0;
            }
            if (state.mapCenter != null) {
                return state.mapCenter.getX() + 0.5;
            }
        }
        return 0.0;
    }

    static double getCenterBlockZ(IFullscreen fullscreen) {
        if (fullscreen == null) {
            return 0.0;
        }
        double typed = typedCenter(fullscreen, true);
        if (!Double.isNaN(typed)) {
            return typed;
        }
        UIState state = fullscreen.getUiState();
        if (state != null) {
            if (state.blockBounds != null) {
                return (state.blockBounds.minZ + state.blockBounds.maxZ) / 2.0;
            }
            if (state.mapCenter != null) {
                return state.mapCenter.getZ() + 0.5;
            }
        }
        return 0.0;
    }

    static Projection of(IFullscreen fullscreen) {
        Window window = Minecraft.getInstance().getWindow();
        return new Projection(
                getCenterBlockX(fullscreen),
                getCenterBlockZ(fullscreen),
                fullscreen.getUiState().blockSize,
                window.getWidth(),
                window.getHeight());
    }

    /** GUI 倍率（物理ピクセル / GUI ピクセル）。 */
    static int guiScale() {
        return (int) Math.max(1.0, (double) Minecraft.getInstance().getWindow().getGuiScale());
    }
}
