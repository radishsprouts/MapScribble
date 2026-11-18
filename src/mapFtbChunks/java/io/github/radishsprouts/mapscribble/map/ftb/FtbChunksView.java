package io.github.radishsprouts.mapscribble.map.ftb;

//? if >=1.21.11 {
import dev.ftb.mods.ftbchunks.client.gui.map.LargeMapScreen;
import dev.ftb.mods.ftbchunks.client.gui.map.RegionMapPanel;
import dev.ftb.mods.ftblibrary.client.gui.widget.ScreenWrapper;
//?} else {
/*import dev.ftb.mods.ftbchunks.client.gui.LargeMapScreen;
import dev.ftb.mods.ftbchunks.client.gui.RegionMapPanel;
import dev.ftb.mods.ftblibrary.ui.ScreenWrapper;
*///?}
import io.github.radishsprouts.mapscribble.map.api.FtbLargeMapView;
import io.github.radishsprouts.mapscribble.map.ftb.mixin.LargeMapScreenAccessor;
import io.github.radishsprouts.mapscribble.map.ftb.mixin.RegionMapPanelAccessor;
import net.minecraft.client.gui.screens.Screen;

// FTB Chunks の新しい形（2001.1.3 以降）の View。公開メンバーは型付きで直接呼び、
// 非公開の regionPanel・grabbed・regionMinX/Z は Mixin の Accessor 経由で読む・書く（設計書 13.2.1・13.5）。
final class FtbChunksView implements FtbLargeMapView {
    // 画面が LargeMapScreen で、Accessor が当たっている時だけ返す。Accessor が当たっていない版（Mixin が飛ばされた時）は
    // null にして「この画面は扱わない」とし、クラスの読み込みエラーや ClassCastException を出さない
    private static LargeMapScreen largeMap(Screen screen) {
        if (screen instanceof ScreenWrapper wrapper && wrapper.getGui() instanceof LargeMapScreen large
                && large instanceof LargeMapScreenAccessor) {
            return large;
        }
        return null;
    }

    private static RegionMapPanel panel(LargeMapScreen large) {
        return ((LargeMapScreenAccessor) large).mapscribble$getRegionPanel();
    }

    @Override
    public boolean handles(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        return large != null && panel(large) instanceof RegionMapPanelAccessor;
    }

    @Override
    public int regionTileSize(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        return large == null ? 0 : large.getRegionTileSize();
    }

    @Override
    public double panelScrollX(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        if (large == null) {
            return 0;
        }
        RegionMapPanel panel = panel(large);
        return panel == null ? 0 : panel.getScrollX() - panel.getX();
    }

    @Override
    public double panelScrollY(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        if (large == null) {
            return 0;
        }
        RegionMapPanel panel = panel(large);
        return panel == null ? 0 : panel.getScrollY() - panel.getY();
    }

    @Override
    public int regionMinX(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        if (large == null) {
            return 0;
        }
        RegionMapPanel panel = panel(large);
        return panel == null ? 0 : ((RegionMapPanelAccessor) panel).mapscribble$getRegionMinX();
    }

    @Override
    public int regionMinZ(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        if (large == null) {
            return 0;
        }
        RegionMapPanel panel = panel(large);
        return panel == null ? 0 : ((RegionMapPanelAccessor) panel).mapscribble$getRegionMinZ();
    }

    @Override
    public Object dimension(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        return large == null ? null : large.currentDimension();
    }

    @Override
    public void scrollBy(Screen screen, double dx, double dy) {
        LargeMapScreen large = largeMap(screen);
        if (large == null) {
            return;
        }
        RegionMapPanel panel = panel(large);
        if (panel != null) {
            panel.scrollTo(panel.getScrollX() - dx, panel.getScrollY() - dy);
        }
    }

    @Override
    public void stopGrab(Screen screen) {
        LargeMapScreen large = largeMap(screen);
        if (large != null) {
            ((LargeMapScreenAccessor) large).mapscribble$setGrabbed(0);
        }
    }
}
