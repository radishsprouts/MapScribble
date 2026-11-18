package io.github.radishsprouts.mapscribble.map.jm;

import com.mojang.blaze3d.platform.Window;
import io.github.radishsprouts.mapscribble.MapScribble;
import io.github.radishsprouts.mapscribble.geom.Projection;
import io.github.radishsprouts.mapscribble.map.MapAdapter;
import io.github.radishsprouts.mapscribble.map.MapIntegrations;
import io.github.radishsprouts.mapscribble.map.ScreenMapHost;
import io.github.radishsprouts.mapscribble.map.api.JourneyMapView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * JourneyMap 5.10.x（v1 API 世代）向けの全画面マップ連携アダプター。
 * JourneyMap 6.0.0+（v2 API 世代）の ScribbleBridge が動いていない環境でフォールバックとして動作する。
 *
 * <p>地図 MOD の型には触れない（設計書 13.5）。View は {@link MapIntegrations} が形の Entry から受け取るもので、
 * 形が無い構成・版が範囲の外・JourneyMap 5 が入っていない時は null になり、この adapter は何も処理しない。
 */
public final class JourneyMapLegacyAdapter implements MapAdapter {
    /** 取得の失敗を記録したか。currentProjection は 1 フレームに複数回呼ばれるので、毎回出さない。 */
    private boolean projectionWarned;
    private boolean scrollWarned;

    public JourneyMapLegacyAdapter() {
    }

    /** 有効な連携の View。無ければ null（連携しない）。 */
    private static JourneyMapView view() {
        return MapIntegrations.journeyMapView();
    }

    @Override
    public boolean handles(Screen screen) {
        if (screen == null) {
            return false;
        }
        // v2 プラグイン（ScribbleBridge）が初期化されている場合は v2 側に任せる
        if (ScreenMapHost.hasPrimaryBridge()) {
            return false;
        }
        JourneyMapView view = view();
        return view != null && view.handles(screen);
    }

    @Override
    public Projection currentProjection(Screen screen) {
        if (!handles(screen)) {
            return null;
        }
        JourneyMapView view = view();
        try {
            double cx = view.centerX(screen);
            double cz = view.centerZ(screen);
            double blockSize = view.blockSize(screen);
            if (Double.isNaN(cx) || Double.isNaN(cz) || Double.isNaN(blockSize)) {
                return null;
            }
            Window window = Minecraft.getInstance().getWindow();
            return new Projection(cx, cz, blockSize, window.getWidth(), window.getHeight());
        } catch (Exception | LinkageError e) {
            if (!projectionWarned) {
                projectionWarned = true;
                MapScribble.LOGGER.warn("[MapScribble] JourneyMap 5.10 系の表示範囲を取得できませんでした: {}",
                        e.getMessage());
            }
            return null;
        }
    }

    @Override
    public Object currentDimension(Screen screen) {
        if (!handles(screen)) {
            return null;
        }
        try {
            return view().dimension(screen);
        } catch (Exception | LinkageError e) {
            return null;
        }
    }

    @Override
    public void scroll(Screen screen, double deltaPx, double deltaPy) {
        if (!handles(screen)) {
            return;
        }
        try {
            Projection proj = currentProjection(screen);
            if (proj == null) {
                return;
            }
            double worldDx = proj.pixelsToWorld(deltaPx);
            double worldDz = proj.pixelsToWorld(deltaPy);
            view().centerOn(screen, proj.centerX() - worldDx, proj.centerZ() - worldDz);
        } catch (Exception | LinkageError e) {
            if (!scrollWarned) {
                scrollWarned = true;
                MapScribble.LOGGER.warn("[MapScribble] JourneyMap 5.10 系のスクロールに失敗しました: {}",
                        e.getMessage());
            }
        }
    }

    @Override
    public void suppressMapDrag(Screen screen) {
        if (!handles(screen)) {
            return;
        }
        try {
            view().stopScrolling(screen);
        } catch (Exception | LinkageError ignored) {
        }
    }

    @Override
    public String toggleButtonKey() {
        return io.github.radishsprouts.mapscribble.geom.ToggleButtonPlacement.KEY_JOURNEYMAP_LEGACY;
    }

    @Override
    public void onScreenInit(Screen screen) {
    }

    @Override
    public void onScreenClose(Screen screen) {
    }

    @Override
    public int toggleButtonX(Screen screen) {
        // JourneyMap Legacy は右上に Close ボタン（screen.width - 28）があるため、左隣に配置する
        return screen.width - 52;
    }

    @Override
    public int toggleButtonY(Screen screen) {
        return 6;
    }
}
