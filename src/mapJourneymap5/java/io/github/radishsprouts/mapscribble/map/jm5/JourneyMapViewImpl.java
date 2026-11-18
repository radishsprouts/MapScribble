package io.github.radishsprouts.mapscribble.map.jm5;

import io.github.radishsprouts.mapscribble.map.api.JourneyMapView;
import io.github.radishsprouts.mapscribble.map.jm5.mixin.FullscreenAccessor;
import journeymap.client.api.util.UIState;
import journeymap.client.render.map.GridRenderer;
import journeymap.client.ui.fullscreen.Fullscreen;
import net.minecraft.client.gui.screens.Screen;

/** JourneyMap 5 の {@link JourneyMapView} 実装。Accessor と公開メンバーを型付きで呼ぶ（リフレクションは使わない）。 */
final class JourneyMapViewImpl implements JourneyMapView {
    @Override
    public boolean handles(Screen screen) {
        // 0.4.0 と同じく Fullscreen そのもの（サブクラスは対象にしない）
        return screen != null && screen.getClass() == Fullscreen.class;
    }

    @Override
    public double centerX(Screen screen) {
        GridRenderer grid = FullscreenAccessor.mapscribble$gridRenderer();
        return grid != null ? grid.getCenterBlockX() : Double.NaN;
    }

    @Override
    public double centerZ(Screen screen) {
        GridRenderer grid = FullscreenAccessor.mapscribble$gridRenderer();
        return grid != null ? grid.getCenterBlockZ() : Double.NaN;
    }

    private static UIState uiState() {
        GridRenderer grid = FullscreenAccessor.mapscribble$gridRenderer();
        return grid != null ? grid.getUIState() : null;
    }

    @Override
    public double blockSize(Screen screen) {
        UIState state = uiState();
        return state != null ? state.blockSize : Double.NaN;
    }

    @Override
    public Object dimension(Screen screen) {
        UIState state = uiState();
        return state != null ? state.dimension : null;
    }

    @Override
    public void centerOn(Screen screen, double x, double z) {
        ((Fullscreen) screen).centerOn(x, z);
    }

    @Override
    public void stopScrolling(Screen screen) {
        ((FullscreenAccessor) (Object) screen).mapscribble$setIsScrolling(Boolean.FALSE);
    }
}
