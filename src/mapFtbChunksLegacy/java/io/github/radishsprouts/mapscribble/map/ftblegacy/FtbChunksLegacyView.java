package io.github.radishsprouts.mapscribble.map.ftblegacy;

import dev.ftb.mods.ftbchunks.client.LargeMapScreen;
import dev.ftb.mods.ftbchunks.client.RegionMapPanel;
import dev.ftb.mods.ftblibrary.ui.ScreenWrapper;
import io.github.radishsprouts.mapscribble.map.api.FtbLargeMapView;
import net.minecraft.client.gui.screens.Screen;

// FTB Chunks の古い形（〜2001.1.2。1802・1902・2001.1.2 以前）の View。
// 読む・書くメンバーは全部 public なので Mixin は使わず、型付きで直接呼ぶ（設計書 13.4.6 (4)）。
final class FtbChunksLegacyView implements FtbLargeMapView {
    private static LargeMapScreen largeMap(Screen screen) {
        if (screen instanceof ScreenWrapper wrapper && wrapper.getGui() instanceof LargeMapScreen large) {
            return large;
        }
        return null;
    }

    @Override
    public boolean handles(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        return large != null && large.regionPanel != null;
    }

    @Override
    public int regionTileSize(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        // getRegionButtonSize は新しい形の getRegionTileSize と同じ式（zoom * 2）
        return large == null ? 0 : large.getRegionButtonSize();
    }

    @Override
    public double panelScrollX(Screen screen) {
        RegionMapPanel panel = panel(screen);
        return panel == null ? 0 : panel.getScrollX() - panel.getX();
    }

    @Override
    public double panelScrollY(Screen screen) {
        RegionMapPanel panel = panel(screen);
        return panel == null ? 0 : panel.getScrollY() - panel.getY();
    }

    @Override
    public int regionMinX(Screen screen) {
        RegionMapPanel panel = panel(screen);
        return panel == null ? 0 : panel.regionMinX;
    }

    @Override
    public int regionMinZ(Screen screen) {
        RegionMapPanel panel = panel(screen);
        return panel == null ? 0 : panel.regionMinZ;
    }

    @Override
    public Object dimension(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        return large == null || large.dimension == null ? null : large.dimension.dimension;
    }

    @Override
    public void scrollBy(Screen screen, double dx, double dy) {
        RegionMapPanel panel = panel(screen);
        if (panel != null) {
            panel.scrollTo(panel.getScrollX() - dx, panel.getScrollY() - dy);
        }
    }

    @Override
    public void stopGrab(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        if (large != null) {
            large.grabbed = 0;
        }
    }

    private static RegionMapPanel panel(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        return large == null ? null : large.regionPanel;
    }
}
