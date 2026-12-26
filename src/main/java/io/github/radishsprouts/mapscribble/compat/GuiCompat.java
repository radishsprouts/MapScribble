package io.github.radishsprouts.mapscribble.compat;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.radishsprouts.mapscribble.MapScribble;
import io.github.radishsprouts.mapscribble.ui.TooltipWrap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

//? if >=1.21.11 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
//?} else {
/*import net.minecraft.resources.ResourceLocation;
*///?}
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * 画面描画・入力系で版ごとに異なる API を一元的に吸収する互換レイヤー。
 * 1.20.1 〜 26.3 のすべての世代に対応する。
 */
public final class GuiCompat {
    private GuiCompat() {
    }

    /** ボタンクリック音を再生する。 */
    public static void playButtonClickSound() {
        Minecraft.getInstance().getSoundManager().play(
                net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    /**
     * この MOD のテクスチャ識別子を取得する。
     * ResourceLocation.fromNamespaceAndPath は素の Minecraft では 1.21 で入った（1.20.6 の公式マッピングには無い。
     * Forge 1.20.6 だけが自前で移植している）ので、1.20.6 は {@code >=1.21} の外側（public コンストラクタ）に置く。
     * Forge 1.20.6 ではこのコンストラクタが非推奨（警告のみ）だが、素の 1.20.6 でも通る。
     */
    //? if >=1.21.11 {
    public static Identifier texture(String path) {
        return Identifier.fromNamespaceAndPath(MapScribble.MOD_ID, path);
    }
    //?} elif >=1.21 {
    /*public static ResourceLocation texture(String path) {
        return ResourceLocation.fromNamespaceAndPath(MapScribble.MOD_ID, path);
    }
    *///?} else {
    /*public static ResourceLocation texture(String path) {
        return new ResourceLocation(MapScribble.MOD_ID, path);
    }
    *///?}

    //? if >=1.21.11 {
    public static void pushPose(Gfx g) {
        g.raw().pose().pushMatrix();
    }

    public static void popPose(Gfx g) {
        g.raw().pose().popMatrix();
    }

    public static void translate2D(Gfx g, float x, float y) {
        g.raw().pose().translate(x, y);
    }

    public static void scale2D(Gfx g, float sx, float sy) {
        g.raw().pose().scale(sx, sy);
    }

    public static void rotate2D(Gfx g, float degrees) {
        g.raw().pose().rotate((float) Math.toRadians(degrees));
    }
    //?} elif >=1.20 {
    /*public static void pushPose(Gfx g) {
        g.raw().pose().pushPose();
    }

    public static void popPose(Gfx g) {
        g.raw().pose().popPose();
    }

    public static void translate2D(Gfx g, float x, float y) {
        g.raw().pose().translate(x, y, 0f);
    }

    public static void scale2D(Gfx g, float sx, float sy) {
        g.raw().pose().scale(sx, sy, 1f);
    }

    public static void rotate2D(Gfx g, float degrees) {
        // 1.20.1〜1.21.4 の PoseStack.mulPose
        g.raw().pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(degrees));
    }
    *///?} else {
    /*// 1.19.2・1.18.2: 描画の入れ物が PoseStack そのもの（pose() が無い）
    public static void pushPose(Gfx g) {
        g.raw().pushPose();
    }

    public static void popPose(Gfx g) {
        g.raw().popPose();
    }

    public static void translate2D(Gfx g, float x, float y) {
        g.raw().translate(x, y, 0f);
    }

    public static void scale2D(Gfx g, float sx, float sy) {
        g.raw().scale(sx, sy, 1f);
    }

    public static void rotate2D(Gfx g, float degrees) {
        // 1.19.2・1.18.2 は Axis が無く Vector3f.ZP
        g.raw().mulPose(com.mojang.math.Vector3f.ZP.rotationDegrees(degrees));
    }
    *///?}

    /**
     * ここから先の描画を、今までに描いたものの上に重ねる。画面やメニューを、別の画面の上に描く前に呼ぶ。
     * 1.21.4 以前は、影付きの文字などが少し手前の奥行きに描かれ、後から描く塗り（奥行き 0）が
     * その形だけ抜けて後ろが透ける。残っている奥行きを消して、後から描いたものを必ず上にする。
     * 1.21.11 以降は描いた順に重なるので何もしない。
     */
    public static void nextLayer(Gfx g) {
        //? if >=1.21.4 <1.21.11 {
        /*g.raw().flush();
        com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
        com.mojang.blaze3d.systems.RenderSystem.clearDepth(1.0);
        com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT);
        *///?} elif >=1.20 <1.21.4 {
        /*g.raw().flush();
        com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
        com.mojang.blaze3d.systems.RenderSystem.clearDepth(1.0);
        com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        *///?} elif <1.20 {
        /*com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
        com.mojang.blaze3d.systems.RenderSystem.clearDepth(1.0);
        com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        *///?}
    }

    /**
     * 描画を矩形の内側へ切り抜く。<strong>引数は GUI 座標</strong>（Minecraft が内部で GUI 倍率を掛ける）。
     * メソッド名・引数は 1.20.1〜26.x で同じ。
     * 必ず {@code try}/{@code finally} で {@link #disableScissor} と対にする
     * （切り抜きが残ると HUD 全体が切り抜かれたままになる）。
     */
    //? if >=1.20 {
    public static void enableScissor(Gfx g, int minX, int minY, int maxX, int maxY) {
        g.raw().enableScissor(minX, minY, maxX, maxY);
    }

    public static void disableScissor(Gfx g) {
        g.raw().disableScissor();
    }
    //?} elif >=1.19 {
    /*public static void enableScissor(Gfx g, int minX, int minY, int maxX, int maxY) {
        // 1.19.2 の GuiComponent は GUI 座標を受け取り、内部で GUI 倍率を掛ける
        net.minecraft.client.gui.GuiComponent.enableScissor(minX, minY, maxX, maxY);
    }

    public static void disableScissor(Gfx g) {
        net.minecraft.client.gui.GuiComponent.disableScissor();
    }
    *///?} else {
    /*public static void enableScissor(Gfx g, int minX, int minY, int maxX, int maxY) {
        // 1.18.2 の GuiComponent に scissor が無い。RenderSystem へは画素・左下原点で渡すので換算する。
        // 入れ子にはできない（呼び出しは MinimapHudRenderer の 1 か所で、入れ子にしていない）
        com.mojang.blaze3d.platform.Window window = Minecraft.getInstance().getWindow();
        int[] r = io.github.radishsprouts.mapscribble.geom.WindowScissor.toWindowPixels(
                minX, minY, maxX, maxY, window.getGuiScale(), window.getHeight());
        com.mojang.blaze3d.systems.RenderSystem.enableScissor(r[0], r[1], r[2], r[3]);
    }

    public static void disableScissor(Gfx g) {
        com.mojang.blaze3d.systems.RenderSystem.disableScissor();
    }
    *///?}

    /** 描画中のカメラの yaw（度）。ミニマップの回転角の計算に使う。 */
    public static float cameraYaw() {
        //? if >=26.2 {
        /*return Minecraft.getInstance().gameRenderer.mainCamera().yRot();
        *///?} elif >=1.21.11 {
        return Minecraft.getInstance().gameRenderer.getMainCamera().yRot();
        //?} else {
        /*return Minecraft.getInstance().gameRenderer.getMainCamera().getYRot();
        *///?}
    }

    /** このフレームの補間位置（0〜1）。エンティティ位置の補間に使う。 */
    public static float partialTicks() {
        //? if >=1.21.4 {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        //?} elif >=1.21 {
        /*return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        *///?} else {
        /*return Minecraft.getInstance().getFrameTime();
        *///?}
    }

    /**
     * F3 のデバッグ画面が出ているか。
     * 1.20.5 で renderDebug が Options から DebugScreenOverlay（private）へ移り、
     * getDebugOverlay().showDebugScreen() が公開の入口になった（1.20.6 の実物で確認）。
     */
    public static boolean debugOverlayVisible() {
        //? if >=1.20.5 {
        return Minecraft.getInstance().getDebugOverlay().showDebugScreen();
        //?} else {
        /*return Minecraft.getInstance().options.renderDebug;
        *///?}
    }

    //? if >=1.21.11 {
    public static void fill(Gfx g, int minX, int minY, int maxX, int maxY, int color) {
        g.raw().fill(minX, minY, maxX, maxY, color);
    }

    public static void fill(Gfx g, int minX, int minY, int maxX, int maxY, int z, int color) {
        g.raw().fill(minX, minY, maxX, maxY, color);
    }
    //?} elif >=1.20 {
    /*public static void fill(Gfx g, int minX, int minY, int maxX, int maxY, int color) {
        g.raw().fill(minX, minY, maxX, maxY, color);
    }

    public static void fill(Gfx g, int minX, int minY, int maxX, int maxY, int z, int color) {
        g.raw().fill(minX, minY, maxX, maxY, z, color);
    }
    *///?} else {
    /*public static void fill(Gfx g, int minX, int minY, int maxX, int maxY, int color) {
        net.minecraft.client.gui.GuiComponent.fill(g.raw(), minX, minY, maxX, maxY, color);
    }

    public static void fill(Gfx g, int minX, int minY, int maxX, int maxY, int z, int color) {
        // z が無いので、奥行きを平行移動で与える
        g.raw().pushPose();
        g.raw().translate(0f, 0f, z);
        net.minecraft.client.gui.GuiComponent.fill(g.raw(), minX, minY, maxX, maxY, color);
        g.raw().popPose();
    }
    *///?}

    //? if >=26.1 {
    public static void outline(Gfx g, int x, int y, int width, int height, int color) {
        g.raw().outline(x, y, width, height, color);
    }
    //?} elif >=1.20 {
    /*public static void outline(Gfx g, int x, int y, int width, int height, int color) {
        // 1.20.1〜1.21.4 の renderOutline
        g.raw().renderOutline(x, y, width, height, color);
    }
    *///?} else {
    /*public static void outline(Gfx g, int x, int y, int width, int height, int color) {
        // 1.19.2・1.18.2 には枠線の描画が無い。renderOutline と同じ 4 辺を fill で描く
        net.minecraft.client.gui.GuiComponent.fill(g.raw(), x, y, x + width, y + 1, color);
        net.minecraft.client.gui.GuiComponent.fill(g.raw(), x, y + height - 1, x + width, y + height, color);
        net.minecraft.client.gui.GuiComponent.fill(g.raw(), x, y + 1, x + 1, y + height - 1, color);
        net.minecraft.client.gui.GuiComponent.fill(g.raw(), x + width - 1, y + 1, x + width, y + height - 1, color);
    }
    *///?}

    //? if >=26.1 {
    public static void text(Gfx g, Font font, Component text, int x, int y, int color, boolean shadow) {
        g.raw().text(font, text, x, y, color, shadow);
    }
    //?} elif >=1.20 {
    /*public static void text(Gfx g, Font font, Component text, int x, int y, int color, boolean shadow) {
        g.raw().drawString(font, text, x, y, color, shadow);
    }
    *///?} else {
    /*public static void text(Gfx g, Font font, Component text, int x, int y, int color, boolean shadow) {
        if (shadow) {
            net.minecraft.client.gui.GuiComponent.drawString(g.raw(), font, text, x, y, color);
        } else {
            font.draw(g.raw(), text, (float) x, (float) y, color);
        }
    }
    *///?}

    //? if >=26.1 {
    public static void centeredText(Gfx g, Font font, Component text, int x, int y, int color, boolean shadow) {
        g.raw().centeredText(font, text, x, y, color);
    }
    //?} elif >=1.20 {
    /*public static void centeredText(Gfx g, Font font, Component text, int x, int y, int color, boolean shadow) {
        g.raw().drawCenteredString(font, text, x, y, color);
    }
    *///?} else {
    /*public static void centeredText(Gfx g, Font font, Component text, int x, int y, int color, boolean shadow) {
        if (shadow) {
            net.minecraft.client.gui.GuiComponent.drawCenteredString(g.raw(), font, text, x, y, color);
        } else {
            // 影なしの中央寄せは無いので、幅から左端を自分で求める
            font.draw(g.raw(), text, x - font.width(text) / 2f, (float) y, color);
        }
    }
    *///?}

    //? if >=1.21.11 {
    public static void blitIcon(Gfx g, Identifier texture, int x, int y, int size, int tint) {
        g.raw().blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0f, 0f, size, size, size, size, tint);
    }

    /** 横長のアイコン（図形の種類 12×9）を、テクスチャの実寸のまま描く。 */
    public static void blitIconRect(Gfx g, Identifier texture, int x, int y, int w, int h, int tint) {
        g.raw().blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0f, 0f, w, h, w, h, tint);
    }

    public static void blitIcon(Gfx g, Identifier texture, int x, int y, int size) {
        blitIcon(g, texture, x, y, size, 0xFFFFFFFF);
    }
    //?} elif >=1.21.4 {
    /*public static void blitIcon(Gfx g, ResourceLocation texture, int x, int y, int size, int tint) {
        g.raw().blit(net.minecraft.client.renderer.RenderType::guiTextured, texture, x, y, 0f, 0f, size, size, size, size, tint);
    }

    public static void blitIconRect(Gfx g, ResourceLocation texture, int x, int y, int w, int h, int tint) {
        g.raw().blit(net.minecraft.client.renderer.RenderType::guiTextured, texture, x, y, 0f, 0f, w, h, w, h, tint);
    }

    public static void blitIcon(Gfx g, ResourceLocation texture, int x, int y, int size) {
        blitIcon(g, texture, x, y, size, 0xFFFFFFFF);
    }
    *///?} elif >=1.20 {
    /*public static void blitIcon(Gfx g, ResourceLocation texture, int x, int y, int size, int tint) {
        float a = ((tint >> 24) & 0xFF) / 255.0f;
        float r = ((tint >> 16) & 0xFF) / 255.0f;
        float gr = ((tint >> 8) & 0xFF) / 255.0f;
        float b = (tint & 0xFF) / 255.0f;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(r, gr, b, a);
        g.raw().blit(texture, x, y, 0f, 0f, size, size, size, size);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    public static void blitIconRect(Gfx g, ResourceLocation texture, int x, int y, int w, int h, int tint) {
        float a = ((tint >> 24) & 0xFF) / 255.0f;
        float r = ((tint >> 16) & 0xFF) / 255.0f;
        float gr = ((tint >> 8) & 0xFF) / 255.0f;
        float b = (tint & 0xFF) / 255.0f;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(r, gr, b, a);
        g.raw().blit(texture, x, y, 0f, 0f, w, h, w, h);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    public static void blitIcon(Gfx g, ResourceLocation texture, int x, int y, int size) {
        blitIcon(g, texture, x, y, size, 0xFFFFFFFF);
    }
    *///?} else {
    /*public static void blitIcon(Gfx g, ResourceLocation texture, int x, int y, int size, int tint) {
        float a = ((tint >> 24) & 0xFF) / 255.0f;
        float r = ((tint >> 16) & 0xFF) / 255.0f;
        float gr = ((tint >> 8) & 0xFF) / 255.0f;
        float b = (tint & 0xFF) / 255.0f;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, texture);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(r, gr, b, a);
        net.minecraft.client.gui.GuiComponent.blit(g.raw(), x, y, 0f, 0f, size, size, size, size);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    public static void blitIconRect(Gfx g, ResourceLocation texture, int x, int y, int w, int h, int tint) {
        float a = ((tint >> 24) & 0xFF) / 255.0f;
        float r = ((tint >> 16) & 0xFF) / 255.0f;
        float gr = ((tint >> 8) & 0xFF) / 255.0f;
        float b = (tint & 0xFF) / 255.0f;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, texture);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(r, gr, b, a);
        net.minecraft.client.gui.GuiComponent.blit(g.raw(), x, y, 0f, 0f, w, h, w, h);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    public static void blitIcon(Gfx g, ResourceLocation texture, int x, int y, int size) {
        blitIcon(g, texture, x, y, size, 0xFFFFFFFF);
    }
    *///?}

    /** ツールチップ描画。 */
    //? if >=1.21.11 {
    public static void drawTooltip(Gfx g, Font font, List<Component> lines, int mouseX, int mouseY) {
        g.raw().setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
    }
    //?} elif >=1.20 {
    /*public static void drawTooltip(Gfx g, Font font, List<Component> lines, int mouseX, int mouseY) {
        g.raw().renderComponentTooltip(font, lines, mouseX, mouseY);
    }
    *///?} else {
    /*public static void drawTooltip(Gfx g, Font font, List<Component> lines, int mouseX, int mouseY) {
        // 1.19.2・1.18.2 のツールチップは Screen のメソッド。呼び出し元はどれも画面の上なので、表示中の画面から呼ぶ
        net.minecraft.client.gui.screens.Screen screen = Minecraft.getInstance().screen;
        if (screen != null) {
            screen.renderComponentTooltip(g.raw(), lines, mouseX, mouseY);
        }
    }
    *///?}

    public static void drawTooltip(Gfx g, Font font, Component component, int mouseX, int mouseY) {
        drawTooltip(g, font, List.of(component), mouseX, mouseY);
    }

    /**
     * 幅 {@code min(286, GUI 幅 − 24)} で折り返して出すツールチップ（設計書 3.6・3.7）。
     * 各 Component は文字列に直して折る（色・書式は付けない）。空白の無い長い語は文字単位で折る。
     * バニラの Tooltip（ボタン用）は幅 170 で折るので、保存先の画面ではこちらで出す。
     */
    public static void drawWrappedTooltip(Gfx g, Font font, int guiWidth, List<Component> lines, int mouseX, int mouseY) {
        int max = TooltipWrap.maxWidth(guiWidth);
        List<Component> wrapped = new java.util.ArrayList<>();
        for (Component line : lines) {
            for (String s : TooltipWrap.wrap(line.getString(), max, font::width)) {
                wrapped.add(Texts.lit(s));
            }
        }
        drawTooltip(g, font, wrapped, mouseX, mouseY);
    }

    /** 1.20.1 に存在しない MutableComponent.withColor(int) を吸収する。 */
    public static MutableComponent withColor(MutableComponent component, int rgb) {
        //? if >=1.20.3 {
        return component.withColor(rgb);
        //?} else {
        /*return component.withStyle(s -> s.withColor(net.minecraft.network.chat.TextColor.fromRgb(rgb)));
        *///?}
    }

    /** キーが物理的に押されているか。 */
    public static boolean isKeyDown(int key) {
        //? if >=26.3 {
        /*return InputConstants.isKeyDown(key);
        *///?} elif >=1.21.11 {
        return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key);
        //?} else {
        /*return InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), key);
        *///?}
    }

    //? if >=1.21.11 {
    public static boolean isControlDown(KeyEvent event) {
        return event.hasControlDown() || isKeyDown(InputConstants.KEY_LCONTROL) || isKeyDown(InputConstants.KEY_RCONTROL);
    }

    public static boolean isShiftDown(KeyEvent event) {
        return event.hasShiftDown() || isKeyDown(InputConstants.KEY_LSHIFT) || isKeyDown(InputConstants.KEY_RSHIFT);
    }
    //?} else {
    /*public static boolean isControlDown(int modifiers) {
        return (modifiers & 2) != 0 || isKeyDown(InputConstants.KEY_LCONTROL) || isKeyDown(InputConstants.KEY_RCONTROL);
    }

    public static boolean isShiftDown(int modifiers) {
        return (modifiers & 1) != 0 || isKeyDown(InputConstants.KEY_LSHIFT) || isKeyDown(InputConstants.KEY_RSHIFT);
    }
    *///?}

    public static boolean isControlDown() {
        return isKeyDown(InputConstants.KEY_LCONTROL) || isKeyDown(InputConstants.KEY_RCONTROL);
    }

    public static boolean isShiftDown() {
        return isKeyDown(InputConstants.KEY_LSHIFT) || isKeyDown(InputConstants.KEY_RSHIFT);
    }
}
