package io.github.radishsprouts.mapscribble.map.ftb;

import io.github.radishsprouts.mapscribble.MapScribble;
import io.github.radishsprouts.mapscribble.geom.Projection;
import io.github.radishsprouts.mapscribble.map.MapAdapter;
import io.github.radishsprouts.mapscribble.map.MapIntegrations;
import io.github.radishsprouts.mapscribble.map.api.FtbLargeMapView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * FTB Chunks (LargeMapScreen) との連携アダプター（設計書 13.5）。
 *
 * <p>FTB Chunks の型には触れない。生の値（領域の大きさ・スクロール位置・原点・ディメンション・ドラッグの停止）は
 * {@link FtbLargeMapView} から受け取り、ここではリージョン座標系から Projection への換算だけを行う。
 * View は形のソースセット（新しい形は Mixin の Accessor、古い形は public のメンバー）が実装し、
 * {@link MapIntegrations} が {@code MapGate} を通った時だけ作る。FTB Chunks が無い・範囲の外・Accessor が
 * 当たっていない版では View が null で、このアダプターは何も処理しない。
 */
public final class FtbChunksAdapter implements MapAdapter {
    /** 明示された View（試験用）。null なら {@link MapIntegrations#ftbView()} を使う。 */
    private final FtbLargeMapView explicitView;
    /** 取得の失敗を記録したか。currentProjection は 1 フレームに複数回呼ばれるので、毎回出さない。 */
    private boolean projectionWarned;
    private boolean scrollWarned;

    public FtbChunksAdapter() {
        this(null);
    }

    public FtbChunksAdapter(FtbLargeMapView view) {
        this.explicitView = view;
    }

    private FtbLargeMapView view() {
        return explicitView != null ? explicitView : MapIntegrations.ftbView();
    }

    @Override
    public boolean handles(Screen screen) {
        FtbLargeMapView view = view();
        return screen != null && view != null && view.handles(screen);
    }

    @Override
    public Projection currentProjection(Screen screen) {
        FtbLargeMapView view = view();
        if (view == null || !view.handles(screen)) {
            return null;
        }
        try {
            int tileSize = view.regionTileSize(screen);
            if (tileSize <= 0) {
                return null;
            }

            Minecraft mc = Minecraft.getInstance();
            double guiScale = mc.getWindow().getGuiScale();
            // Projection は物理ピクセル前提なのでフレームバッファの大きさを、
            // FTB の画面上の座標は GUI 座標なので GUI 換算の大きさを、それぞれ取る
            int winW = mc.getWindow().getWidth();
            int winH = mc.getWindow().getHeight();
            double guiW = mc.getWindow().getGuiScaledWidth();
            double guiH = mc.getWindow().getGuiScaledHeight();

            double scrollX = view.panelScrollX(screen);
            double scrollY = view.panelScrollY(screen);
            int minX = view.regionMinX(screen);
            int minZ = view.regionMinZ(screen);

            double pixelsPerBlock = (tileSize * guiScale) / 512.0;
            double centerWorldX = ((guiW / 2.0 + scrollX) / (double) tileSize + minX) * 512.0;
            double centerWorldZ = ((guiH / 2.0 + scrollY) / (double) tileSize + minZ) * 512.0;

            return new Projection(centerWorldX, centerWorldZ, pixelsPerBlock, winW, winH);
        } catch (LinkageError | ClassCastException e) {
            // 地図 MOD の内部が変わった場合は GuardedMapAdapter が連携ごと止める
            throw e;
        } catch (Exception e) {
            if (!projectionWarned) {
                projectionWarned = true;
                MapScribble.LOGGER.warn("[MapScribble] FTB Chunks の表示範囲を取得できませんでした: {}",
                        e.getMessage());
            }
            return null;
        }
    }

    @Override
    public Object currentDimension(Screen screen) {
        FtbLargeMapView view = view();
        if (view == null || !view.handles(screen)) {
            return null;
        }
        return view.dimension(screen);
    }

    @Override
    public void scroll(Screen screen, double deltaPx, double deltaPy) {
        FtbLargeMapView view = view();
        if (view == null || !view.handles(screen)) {
            return;
        }
        try {
            double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
            view.scrollBy(screen, deltaPx / guiScale, deltaPy / guiScale);
        } catch (LinkageError | ClassCastException e) {
            throw e;
        } catch (Exception e) {
            if (!scrollWarned) {
                scrollWarned = true;
                MapScribble.LOGGER.warn("[MapScribble] FTB Chunks のスクロールに失敗しました: {}", e.getMessage());
            }
        }
    }

    @Override
    public void suppressMapDrag(Screen screen) {
        FtbLargeMapView view = view();
        if (view == null || !view.handles(screen)) {
            return;
        }
        view.stopGrab(screen);
    }

    @Override
    public String toggleButtonKey() {
        return io.github.radishsprouts.mapscribble.geom.ToggleButtonPlacement.KEY_FTB_CHUNKS;
    }

    @Override
    public void onScreenInit(Screen screen) {
    }

    @Override
    public void onScreenClose(Screen screen) {
    }
}
