package io.github.radishsprouts.mapscribble.map.xaero;

import io.github.radishsprouts.mapscribble.compat.GuiCompat;
import io.github.radishsprouts.mapscribble.geom.MinimapGeometry;
import io.github.radishsprouts.mapscribble.geom.MinimapSource;
import io.github.radishsprouts.mapscribble.map.MapIntegrations;
import io.github.radishsprouts.mapscribble.map.api.XaeroMinimapView;
import net.minecraft.client.Minecraft;

/**
 * Xaero's Minimap のミニマップの枠の幾何を、物理ピクセルに正規化して返す。
 *
 * <p>Xaero's Minimap の内部へ触るのは、形のソースセット（{@code mapXaeroMinimap}・{@code mapXaeroMinimapLegacy}）の
 * {@link XaeroMinimapView} の実装だけで、この MOD の中の他のクラスは Xaero のクラスを参照しない。
 * View は {@link MapIntegrations#xaeroMinimapView()} から受け取る。{@code MapGate} が範囲の外・入っていないと判定した時、
 * または形の無い構成では View が null なので、このクラスは使えない（{@link #geometry(float)} は null）。
 * 描画側は {@link MinimapGeometry} だけを見る。
 *
 * <p>View が返すのは生の値（{@link XaeroMinimapView.Frame}）で、枠の幾何への換算（{@link #toGeometry}）はここで行う。
 */
public final class XaeroMinimapSource implements MinimapSource {

    /** 枠の縁の太さ（Xaero の定数。minimapScale を掛けて物理ピクセルにする）。 */
    private static final double FRAME_PADDING = 9.0;
    /** 設定サイズから出した半辺と、枠の実寸から出した半辺のずれを許す量（物理ピクセル）。 */
    private static final double INNER_HALF_TOLERANCE = 2.0;

    @Override
    public boolean isAvailable() {
        XaeroMinimapView view = MapIntegrations.xaeroMinimapView();
        return view != null && view.isAvailable();
    }

    @Override
    public MinimapGeometry geometry(float partialTicks) {
        XaeroMinimapView view = MapIntegrations.xaeroMinimapView();
        if (view == null) {
            return null;
        }
        XaeroMinimapView.Frame frame = view.frame(partialTicks);
        if (frame == null) {
            return null;
        }
        try {
            double guiScale = Math.max(1.0, Minecraft.getInstance().getWindow().getGuiScale());
            return toGeometry(frame, guiScale, GuiCompat.cameraYaw());
        } catch (RuntimeException e) {
            // カメラが取れない等。描かないだけで済ませる
            return null;
        }
    }

    /**
     * 生の値を枠の幾何へ換算する。使えない値（0 除算・NaN 等）の時は null。
     *
     * @param guiScale  Minecraft の GUI 倍率（1 以上）
     * @param cameraYaw カメラの向き（度）
     */
    static MinimapGeometry toGeometry(XaeroMinimapView.Frame frame, double guiScale, double cameraYaw) {
        double minimapScale = frame.minimapScale();
        double padPhys = FRAME_PADDING * minimapScale;
        // 設定サイズから出した半辺と、枠の実寸から出した半辺。食い違ったら枠の側を採る
        // （枠からはみ出して HUD へメモが漏れるより、見える範囲が少し狭い方が安全）
        double innerFromSize = frame.minimapSize() * minimapScale / 4.0;
        double innerFromFrame = (frame.frameSideGui() * guiScale - 2.0 * padPhys) / 2.0;
        double innerHalfPhys = Math.abs(innerFromSize - innerFromFrame) >= INNER_HALF_TOLERANCE
                ? innerFromFrame : innerFromSize;

        double centerPhysX = frame.frameXGui() * guiScale + padPhys + innerHalfPhys;
        double centerPhysY = frame.frameYGui() * guiScale + padPhys + innerHalfPhys;
        double blockPxPhys = frame.zoom() * minimapScale / 2.0;
        double renderAngle = frame.northLocked() ? 90.0 : (-90.0 - cameraYaw);

        MinimapGeometry geometry = new MinimapGeometry(centerPhysX, centerPhysY, innerHalfPhys,
                blockPxPhys, renderAngle, frame.shape() != 0, frame.worldX(), frame.worldZ(), frame.dimension());
        return geometry.isUsable() ? geometry : null;
    }
}
