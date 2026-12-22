package io.github.radishsprouts.mapscribble.ui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.radishsprouts.mapscribble.MapScribble;
import io.github.radishsprouts.mapscribble.compat.Gfx;
import io.github.radishsprouts.mapscribble.compat.GuiCompat;
import io.github.radishsprouts.mapscribble.compat.ScreenCompat;
import io.github.radishsprouts.mapscribble.compat.Texts;
import io.github.radishsprouts.mapscribble.compat.WidgetCompat;
import io.github.radishsprouts.mapscribble.share.ShareClient;
import io.github.radishsprouts.mapscribble.share.ShareLayout;
import io.github.radishsprouts.mapscribble.share.ShareSettings;
import java.util.List;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} elif >=1.20 {
/*import net.minecraft.client.gui.GuiGraphics;
*///?} else {
/*import com.mojang.blaze3d.vertex.PoseStack;
*///?}
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.11 {
import net.minecraft.client.input.KeyEvent;
//?}
import net.minecraft.network.chat.Component;

/**
 * 初めて書き出す時（または送り先・文言番号が変わった時）に出す同意画面（設計書 4.4）。
 * 文言は法務確認済みのため、言語ファイルのキーをそのまま使う。
 */
public final class ShareConsentScreen extends Screen {
    private static final int CURTAIN = 0x80000000;
    private static final int PANEL_BG = 0xFF202428;
    private static final int PANEL_EDGE = 0xFF50565E;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int LIGHT = 0xFFE0E0E0;
    private static final int GRAY = 0xFFA0A0A0;
    private static final int YELLOW = 0xFFFFE600;

    private final Screen parent;
    private final String endpoint;
    private final boolean customServer;
    private final Runnable onAgree;
    private final Runnable onCancel;
    private boolean parentFailed;

    private int serverTextX;
    private int serverTextW;
    private String serverFullText = "";
    private boolean serverTruncated;

    public ShareConsentScreen(Screen parent, String endpoint, Runnable onAgree, Runnable onCancel) {
        super(Texts.tr("mapscribble.share.consent.title"));
        this.parent = parent;
        this.endpoint = endpoint == null ? ShareSettings.DEFAULT_ENDPOINT : endpoint;
        this.customServer = !ShareSettings.isDefaultEndpoint(this.endpoint);
        this.onAgree = onAgree;
        this.onCancel = onCancel;
    }

    @Override
    protected void init() {
        int px = ShareLayout.panelX(width);
        int py = ShareLayout.panelY(height);
        Button agree = WidgetCompat.button(px + ShareLayout.MARGIN, py + ShareLayout.CONSENT_BUTTON_Y,
                ShareLayout.HALF_BUTTON_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("mapscribble.share.consent.agree"), b -> {
                    ScreenCompat.setScreen(parent);
                    if (onAgree != null) {
                        onAgree.run();
                    }
                });
        Button cancel = WidgetCompat.button(px + ShareLayout.RIGHT_HALF_X, py + ShareLayout.CONSENT_BUTTON_Y,
                ShareLayout.HALF_BUTTON_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("gui.cancel"), b -> cancel());
        addRenderableWidget(agree);
        addRenderableWidget(cancel);
        // 初期のフォーカスは無し（Enter 連打で意図せず同意させない）
        WidgetCompat.focus(this, null);
    }

    //? if >=1.20.5 {
    @Override
    protected void setInitialFocus() {
        WidgetCompat.focus(this, null);
    }
    //?}

    private void cancel() {
        ScreenCompat.setScreen(parent);
        if (onCancel != null) {
            onCancel.run();
        }
    }

    @Override
    public void onClose() {
        cancel();
    }

    //? if >=1.21.11 {
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            cancel();
            return true;
        }
        return super.keyPressed(event);
    }
    //?} else {
    /*@Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE) {
            cancel();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    *///?}

    //? if >=26.1 {
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        drawBg(Gfx.of(g), partialTick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        drawFg(Gfx.of(g), mouseX, mouseY);
    }
    //?} elif >=1.20.5 {
    /*@Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        drawBg(Gfx.of(g), partialTick);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        drawFg(Gfx.of(g), mouseX, mouseY);
    }
    *///?} elif >=1.20 {
    /*// 1.20.5 より前の Screen#render は背景を描かないので、ここで先に呼ぶ
    @Override
    public void renderBackground(GuiGraphics g) {
        drawBg(Gfx.of(g), 0f);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        drawFg(Gfx.of(g), mouseX, mouseY);
    }
    *///?} else {
    /*@Override
    public void renderBackground(PoseStack g) {
        drawBg(Gfx.of(g), 0f);
    }

    @Override
    public void render(PoseStack g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        drawFg(Gfx.of(g), mouseX, mouseY);
    }
    *///?}

    private void drawBg(Gfx g, float partialTick) {
        if (!renderParent(g, partialTick)) {
            //? if >=26.1 {
            super.extractBackground(g.raw(), -1, -1, partialTick);
            //?} elif >=1.20.5 {
            /*super.renderBackground(g.raw(), -1, -1, partialTick);
            *///?} else {
            /*super.renderBackground(g.raw());
            *///?}
        }
        GuiCompat.nextLayer(g);
        GuiCompat.fill(g, 0, 0, width, height, CURTAIN);
        int px = ShareLayout.panelX(width);
        int py = ShareLayout.panelY(height);
        GuiCompat.fill(g, px, py, px + ShareLayout.PANEL_WIDTH, py + ShareLayout.PANEL_HEIGHT, PANEL_BG);
        GuiCompat.outline(g, px, py, ShareLayout.PANEL_WIDTH, ShareLayout.PANEL_HEIGHT, PANEL_EDGE);
    }

    private boolean renderParent(Gfx g, float partialTick) {
        if (parentFailed || parent == null) {
            return false;
        }
        try {
            //? if >=26.1 {
            parent.extractRenderState(g.raw(), -1, -1, partialTick);
            //?} else {
            /*parent.render(g.raw(), -1, -1, partialTick);
            *///?}
            return true;
        } catch (RuntimeException e) {
            parentFailed = true;
            MapScribble.LOGGER.warn("MapScribble: 同意画面の背景描画に失敗したためバニラ背景に切り替えます: {}",
                    e.getClass().getSimpleName());
            return false;
        }
    }

    private void drawFg(Gfx g, int mouseX, int mouseY) {
        int px = ShareLayout.panelX(width);
        int py = ShareLayout.panelY(height);
        int left = px + ShareLayout.MARGIN;

        GuiCompat.centeredText(g, font, title, px + ShareLayout.PANEL_WIDTH / 2, py + ShareLayout.TITLE_Y, WHITE, false);

        String host = ShareClient.hostOf(endpoint);
        serverFullText = Texts.tr("mapscribble.share.consent.server", host).getString();
        String shownHost = NotebookPanel.ellipsizeMiddle(serverFullText, ShareLayout.CONTENT_WIDTH, font::width);
        serverTruncated = !shownHost.equals(serverFullText);
        serverTextW = font.width(shownHost);
        serverTextX = px + (ShareLayout.PANEL_WIDTH - serverTextW) / 2;
        GuiCompat.centeredText(g, font, Texts.lit(shownHost),
                px + ShareLayout.PANEL_WIDTH / 2, py + ShareLayout.CONSENT_SERVER_Y, GRAY, false);

        int y = py + ShareLayout.CONSENT_ITEMS_Y;
        y = drawItem(g, left, px + ShareLayout.CONSENT_VALUE_X, y,
                "mapscribble.share.consent.sent.label", "mapscribble.share.consent.sent");
        y = drawItem(g, left, px + ShareLayout.CONSENT_VALUE_X, y,
                "mapscribble.share.consent.reaches.label",
                customServer ? "mapscribble.share.consent.reaches.custom" : "mapscribble.share.consent.reaches");
        y = drawItem(g, left, px + ShareLayout.CONSENT_VALUE_X, y,
                "mapscribble.share.consent.who.label", "mapscribble.share.consent.who");
        y = drawItem(g, left, px + ShareLayout.CONSENT_VALUE_X, y,
                "mapscribble.share.consent.kept.label",
                customServer ? "mapscribble.share.consent.kept.custom" : "mapscribble.share.consent.kept");
        drawItem(g, left, px + ShareLayout.CONSENT_VALUE_X, y,
                "mapscribble.share.consent.delete.label",
                customServer ? "mapscribble.share.consent.delete.custom" : "mapscribble.share.consent.delete");

        drawLineClipped(g, Texts.tr("mapscribble.share.consent.warning").getString(), left,
                py + ShareLayout.CONSENT_WARNING_Y, YELLOW);
        drawLineClipped(g, Texts.tr("mapscribble.share.consent.once").getString(), left,
                py + ShareLayout.CONSENT_ONCE_Y, GRAY);
        drawLineClipped(g, Texts.tr(customServer
                        ? "mapscribble.share.consent.more.custom" : "mapscribble.share.consent.more").getString(),
                left, py + ShareLayout.CONSENT_MORE_Y, GRAY);

        if (serverTruncated && mouseX >= serverTextX && mouseX < serverTextX + serverTextW
                && mouseY >= py + ShareLayout.CONSENT_SERVER_Y - 1
                && mouseY < py + ShareLayout.CONSENT_SERVER_Y + 9) {
            GuiCompat.drawWrappedTooltip(g, font, width, List.of(Texts.lit(serverFullText)), mouseX, mouseY);
        }
    }

    private int drawItem(Gfx g, int labelX, int valueX, int y, String labelKey, String valueKey) {
        GuiCompat.text(g, font, Texts.tr(labelKey), labelX, y, LIGHT, false);
        String value = Texts.tr(valueKey).getString();
        List<String> lines = TooltipWrap.wrap(value, ShareLayout.CONSENT_VALUE_WIDTH, font::width);
        int drawn = 0;
        for (String line : lines) {
            if (drawn >= 2) {
                break;
            }
            GuiCompat.text(g, font, Texts.lit(line), valueX, y, WHITE, false);
            y += ShareLayout.LINE_HEIGHT;
            drawn++;
        }
        return y + ShareLayout.CONSENT_ITEM_GAP;
    }

    private void drawLineClipped(Gfx g, String text, int x, int y, int color) {
        String shown = NotebookPanel.ellipsize(text, ShareLayout.CONTENT_WIDTH, font::width);
        GuiCompat.text(g, font, Texts.lit(shown), x, y, color, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
