package io.github.radishsprouts.mapscribble.map.xmm;

import io.github.radishsprouts.mapscribble.map.api.MapLog;
import io.github.radishsprouts.mapscribble.map.api.XaeroMinimapView;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import xaero.common.HudMod;
import xaero.common.XaeroMinimapSession;
import xaero.common.minimap.MinimapProcessor;
import xaero.hud.entity.EntityUtils;
import xaero.hud.gui.util.GuiUtils;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions;
import xaero.hud.minimap.config.util.MinimapConfigClientUtils;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.pushbox.PushboxHandler;
import xaero.lib.client.config.ClientConfigManager;
import xaero.lib.common.config.channel.ConfigChannel;
//? if >=1.21.11 {
import xaero.hud.minimap.render.MinimapPipRenderState;
//?}

/**
 * Xaero's Minimap の新経路（設定が xaero.lib の設定。25.3.2 以降）から生の値を読む。
 *
 * <p>1.21.11 以降の Xaero's Minimap（25.3.0 以降）は、ミニマップの枠の位置・大きさ・倍率を実際に描いた状態
 * （{@code MinimapPipRenderState}）に持つ。その位置の {@code x}・{@code y} と {@code shouldRender} は private で
 * getter が無いので、{@link MinimapPipRenderStateAccessor}（Mixin の Accessor）で読む。それ以前の版は押し出し枠
 * （{@code PushboxHandler.State}）から取る。
 *
 * <p>失敗（改変版との併用・内部の変更）は、1 度だけ警告して以後は null を返す。
 */
final class XaeroMinimapNewView implements XaeroMinimapView {
    private boolean failed;
    /**
     * shouldRender が true になったのを一度でも見たか。Xaero's Minimap 26.6.2 はこのフィールドを宣言しているが
     * どこからも書き込まない（常に false）ので、true を見るまでは「描いていない」の印として扱わない。
     */
    private boolean shouldRenderSeen;

    @Override
    public boolean isAvailable() {
        return !failed;
    }

    @Override
    public Frame frame(float partialTicks) {
        if (failed) {
            return null;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            Entity cameraEntity = mc.getCameraEntity();
            if (cameraEntity == null) {
                return null;
            }
            XaeroMinimapSession session = XaeroMinimapSession.getCurrentSession();
            if (session == null) {
                return null;
            }
            MinimapProcessor processor = session.getMinimapProcessor();
            if (processor == null) {
                return null;
            }
            // サーバーがミニマップを禁止している間は Xaero も描かないので、メモも描かない
            // （受信の印は MinimapSession ではなく MinimapProcessor が持つ。24.6.1〜26.6.x の jar で確認）
            if (processor.getNoMinimapMessageReceived()) {
                return null;
            }
            MinimapSession moduleSession = BuiltInHudModules.MINIMAP.getCurrentSession();
            if (moduleSession == null) {
                return null;
            }
            // F3 のデバッグ画面で隠す設定なら、メモも隠す
            if (moduleSession.getHideMinimapUnderF3() && debugOverlayVisible(mc)) {
                return null;
            }

            HudMod hudMod = HudMod.INSTANCE;
            if (hudMod == null) {
                return null;
            }
            ConfigChannel channel = hudMod.getHudConfigs();
            if (channel == null) {
                return null;
            }
            ClientConfigManager config = channel.getClientConfigManager();
            if (config == null) {
                return null;
            }
            // ミニマップそのものを無効にしている間は描かない
            if (Boolean.FALSE.equals(config.getEffective(MinimapProfiledConfigOptions.DISPLAY_MINIMAP))) {
                return null;
            }

            double guiScale = Math.max(1.0, mc.getWindow().getGuiScale());
            boolean enlarged = processor.isEnlargedMap();

            // 枠の位置・大きさ・UI 倍率。1.21.11 以降は実際に描いた状態から、それ以前は押し出し枠から取る
            double frameXGui = 0.0;
            double frameYGui = 0.0;
            double frameSideGui = 0.0;
            double minimapScale = 0.0;
            boolean framed = false;
            //? if >=1.21.11 {
            MinimapPipRenderState renderState = enlarged && processor.getEnlargedRenderState() != null
                    ? processor.getEnlargedRenderState() : processor.getRenderState();
            if (renderState != null && (Object) renderState instanceof MinimapPipRenderStateAccessor) {
                MinimapPipRenderStateAccessor accessor = (MinimapPipRenderStateAccessor) (Object) renderState;
                if (accessor.mapscribble$getShouldRender()) {
                    shouldRenderSeen = true;
                } else if (shouldRenderSeen) {
                    // Xaero が今フレームはミニマップを描いていない
                    return null;
                }
                frameXGui = accessor.mapscribble$getX();
                frameYGui = accessor.mapscribble$getY();
                frameSideGui = renderState.getBoxSize();
                minimapScale = renderState.getMinimapScale();
                framed = true;
            }
            //?}
            if (!framed) {
                PushboxHandler.State pushState = BuiltInHudModules.MINIMAP.getPushState();
                if (pushState == null) {
                    return null;
                }
                frameXGui = pushState.x;
                frameYGui = pushState.y;
                frameSideGui = moduleSession.getWidth(guiScale);
                minimapScale = GuiUtils.getMinimapScale(config);
            }

            int minimapSize = processor.getMinimapSize();
            double zoom = processor.getMinimapZoom();
            int shape = config.getEffective(MinimapProfiledConfigOptions.SHAPE);
            boolean northLocked = MinimapConfigClientUtils.getEffectiveNorthLocked(minimapSize / 2, shape);
            double worldX = EntityUtils.getEntityX(cameraEntity, partialTicks);
            double worldZ = EntityUtils.getEntityZ(cameraEntity, partialTicks);

            return new Frame(frameXGui, frameYGui, frameSideGui, minimapScale, minimapSize, zoom, shape,
                    northLocked, worldX, worldZ, processor.getLastMapDimension());
        } catch (Throwable t) {
            // 取得経路が変わった・改変版と併用している等。描かないだけで済ませ、ログは 1 度だけ
            failed = true;
            MapLog.LOGGER.warn("[MapScribble] Xaero's Minimap の値の取得に失敗しました。ミニマップへの手書きメモを無効にします: {}",
                    t.toString());
            return null;
        }
    }

    /** F3 のデバッグ画面が出ているか。1.20.5 で renderDebug が Options から DebugScreenOverlay（private）へ移った。 */
    private static boolean debugOverlayVisible(Minecraft mc) {
        //? if >=1.20.5 {
        return mc.getDebugOverlay().showDebugScreen();
        //?} else {
        /*return mc.options.renderDebug;
        *///?}
    }
}
