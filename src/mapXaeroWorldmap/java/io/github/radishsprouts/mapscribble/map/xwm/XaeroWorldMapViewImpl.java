package io.github.radishsprouts.mapscribble.map.xwm;

import io.github.radishsprouts.mapscribble.map.api.MapGate;
import io.github.radishsprouts.mapscribble.map.api.XaeroWorldMapView;
import io.github.radishsprouts.mapscribble.map.xwm.mixin.GuiMapAccessor;
import io.github.radishsprouts.mapscribble.map.xwm.mixin.GuiMapDimensionAccessor;
import net.minecraft.client.gui.screens.Screen;
import xaero.map.gui.GuiMap;

/** Xaero's World Map の {@link XaeroWorldMapView} 実装。Accessor を型付きで呼ぶ（リフレクションは使わない）。 */
final class XaeroWorldMapViewImpl implements XaeroWorldMapView {
    @Override
    public boolean handles(Screen screen) {
        // 0.4.0 と同じく GuiMap そのもの（サブクラスは対象にしない）
        return screen != null && screen.getClass() == GuiMap.class;
    }

    private static GuiMapAccessor acc(Screen screen) {
        return (GuiMapAccessor) (Object) screen;
    }

    @Override
    public double cameraX(Screen screen) {
        return acc(screen).mapscribble$getCameraX();
    }

    @Override
    public double cameraZ(Screen screen) {
        return acc(screen).mapscribble$getCameraZ();
    }

    @Override
    public double scale(Screen screen) {
        return acc(screen).mapscribble$getScale();
    }

    @Override
    public Object dimension(Screen screen) {
        if (!MapGate.xaeroWorldmapDimensionApplied()) {
            return null;
        }
        try {
            return ((GuiMapDimensionAccessor) (Object) screen).mapscribble$getDimension();
        } catch (LinkageError | ClassCastException e) {
            // 版が読めないまま当てた等でフィールドが無い時は、次元だけ null にして連携は続ける（設計書 13.2.4）
            return null;
        }
    }

    @Override
    public void setCamera(Screen screen, double x, double z) {
        GuiMapAccessor a = acc(screen);
        a.mapscribble$setCameraX(x);
        a.mapscribble$setCameraZ(z);
    }

    @Override
    public void clearMouseDown(Screen screen) {
        GuiMapAccessor a = acc(screen);
        a.mapscribble$setMouseDownPosX(-1);
        a.mapscribble$setMouseDownPosY(-1);
    }
}
