package io.github.radishsprouts.mapscribble.map.xaero;

import io.github.radishsprouts.mapscribble.MapScribble;
import io.github.radishsprouts.mapscribble.geom.Projection;
import io.github.radishsprouts.mapscribble.map.MapAdapter;
import io.github.radishsprouts.mapscribble.map.MapIntegrations;
import io.github.radishsprouts.mapscribble.map.api.XaeroWorldMapView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Xaero's World Map (GuiMap) との連携アダプター。
 * View（{@link XaeroWorldMapView}）から cameraX, cameraZ, scale を受け取って物理ピクセル基準の Projection を構築し、
 * 中ドラッグスクロールおよび手書き中のパンニング抑止を行う。
 *
 * <p>地図 MOD の型には触れない（設計書 13.5）。View は {@link MapIntegrations} が形の Entry から受け取るもので、
 * 形が無い構成・版が範囲の外・Xaero's World Map が入っていない時は null になり、この adapter は何も処理しない。
 */
public final class XaeroMapAdapter implements MapAdapter {
    /** 取得の失敗を記録したか。currentProjection は 1 フレームに複数回呼ばれるので、毎回出さない。 */
    private boolean projectionWarned;
    private boolean scrollWarned;

    public XaeroMapAdapter() {
    }

    /** 有効な連携の View。無ければ null（連携しない）。 */
    private static XaeroWorldMapView view() {
        return MapIntegrations.xaeroWorldMapView();
    }

    @Override
    public boolean handles(Screen screen) {
        XaeroWorldMapView view = view();
        return view != null && screen != null && view.handles(screen);
    }

    @Override
    public Projection currentProjection(Screen screen) {
        if (!handles(screen)) {
            return null;
        }
        XaeroWorldMapView view = view();
        try {
            Minecraft mc = Minecraft.getInstance();
            // Projection は物理ピクセル前提なので、フレームバッファの大きさを使う
            // （getScreenWidth / getScreenHeight は GUI 座標で、単位が合わない）
            int winW = mc.getWindow().getWidth();
            int winH = mc.getWindow().getHeight();
            return new Projection(view.cameraX(screen), view.cameraZ(screen), view.scale(screen), winW, winH);
        } catch (Exception | LinkageError e) {
            if (!projectionWarned) {
                projectionWarned = true;
                MapScribble.LOGGER.warn("[MapScribble] Xaero's World Map の表示範囲を取得できませんでした: {}",
                        e.getMessage());
            }
            return null;
        }
    }

    /** 次元の Accessor を当てていない版（1.37.0 未満）では View が null を返し、連携は続く。 */
    @Override
    public Object currentDimension(Screen screen) {
        if (!handles(screen)) {
            return null;
        }
        return view().dimension(screen);
    }

    @Override
    public void scroll(Screen screen, double deltaPx, double deltaPy) {
        if (!handles(screen)) {
            return;
        }
        XaeroWorldMapView view = view();
        try {
            double scale = view.scale(screen);
            if (scale <= 0.0) {
                return;
            }
            double deltaWorldX = -deltaPx / scale;
            double deltaWorldZ = -deltaPy / scale;
            view.setCamera(screen, view.cameraX(screen) + deltaWorldX, view.cameraZ(screen) + deltaWorldZ);
        } catch (Exception | LinkageError e) {
            if (!scrollWarned) {
                scrollWarned = true;
                MapScribble.LOGGER.warn("[MapScribble] Xaero's World Map のスクロールに失敗しました: {}",
                        e.getMessage());
            }
        }
    }

    /** 手書き描画中に GuiMap 自体のドラッグ処理と慣性スクロールが動かないよう、マウスを押した位置をリセットする。 */
    @Override
    public void suppressMapDrag(Screen screen) {
        if (!handles(screen)) {
            return;
        }
        try {
            view().clearMouseDown(screen);
        } catch (Exception | LinkageError ignored) {
        }
    }

    @Override
    public String toggleButtonKey() {
        return io.github.radishsprouts.mapscribble.geom.ToggleButtonPlacement.KEY_XAERO;
    }

    @Override
    public void onScreenInit(Screen screen) {
    }

    @Override
    public void onScreenClose(Screen screen) {
    }
}
