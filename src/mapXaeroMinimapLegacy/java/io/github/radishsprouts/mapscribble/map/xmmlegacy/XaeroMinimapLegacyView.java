package io.github.radishsprouts.mapscribble.map.xmmlegacy;

import io.github.radishsprouts.mapscribble.map.api.MapLog;
import io.github.radishsprouts.mapscribble.map.api.XaeroMinimapView;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import xaero.common.HudMod;
import xaero.common.XaeroMinimapSession;
import xaero.common.minimap.MinimapProcessor;
import xaero.common.settings.ModSettings;
import xaero.hud.entity.EntityUtils;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.pushbox.PushboxHandler;

/**
 * Xaero's Minimap の旧経路（24.6.1〜25.2.x。設定が {@code xaero.common.settings.ModSettings}）から生の値を読む。
 *
 * <p>確定した経路（25.2.10 / NeoForge 1.20.6 の逆アセンブルで確認）: {@code HudMod#getSettings()} が {@code ModSettings} を返し、
 * そこから {@code getMinimap()}（表示の有無。サーバーの禁止も含む）・{@code minimapShape}（public int。0 以外を円として扱う）・
 * {@code getMinimapScale()}（UI の倍率）・{@code getLockNorth(int, int)}（北固定）を取る。
 * ミニマップの枠は押し出し枠（{@code PushboxHandler.State}）から取る（この形に {@code MinimapPipRenderState} は無い）。
 *
 * <p>失敗（改変版との併用・内部の変更）は、1 度だけ警告して以後は null を返す。
 */
final class XaeroMinimapLegacyView implements XaeroMinimapView {
    private boolean failed;

    XaeroMinimapLegacyView() {
        MapLog.LOGGER.info("[MapScribble] Xaero's Minimap の設定を旧い形式（ModSettings）で読みます");
    }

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
            // （受信の印は MinimapProcessor が持つ。ModSettings#getMinimap() の禁止の判定と重なっても害は無い）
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
            // 設定の読み直し（setSettings / resetSettings）で差し替わるので、毎回 HudMod から取る
            ModSettings settings = hudMod.getSettings();
            if (settings == null) {
                return null;
            }
            // ミニマップそのものを無効にしている間（サーバーの禁止を含む）は描かない
            if (!settings.getMinimap()) {
                return null;
            }

            double guiScale = Math.max(1.0, mc.getWindow().getGuiScale());
            PushboxHandler.State pushState = BuiltInHudModules.MINIMAP.getPushState();
            if (pushState == null) {
                return null;
            }
            double frameXGui = pushState.x;
            double frameYGui = pushState.y;
            double frameSideGui = moduleSession.getWidth(guiScale);
            double minimapScale = settings.getMinimapScale();

            int minimapSize = processor.getMinimapSize();
            double zoom = processor.getMinimapZoom();
            int shape = settings.minimapShape;
            boolean northLocked = settings.getLockNorth(minimapSize / 2, shape);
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
