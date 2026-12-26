package io.github.radishsprouts.mapscribble.ui;

import io.github.radishsprouts.mapscribble.compat.Texts;
import io.github.radishsprouts.mapscribble.MapScribble;
import io.github.radishsprouts.mapscribble.compat.Gfx;
import io.github.radishsprouts.mapscribble.compat.GuiCompat;
import io.github.radishsprouts.mapscribble.compat.ScreenCompat;
import io.github.radishsprouts.mapscribble.compat.WidgetCompat;
import io.github.radishsprouts.mapscribble.model.MemoKind;
import io.github.radishsprouts.mapscribble.model.ShapeKind;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.client.Minecraft;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} elif >=1.20 {
/*import net.minecraft.client.gui.GuiGraphics;
*///?} else {
/*import com.mojang.blaze3d.vertex.PoseStack;
*///?}
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
//? if >=1.19 {
import net.minecraft.client.gui.components.MultiLineEditBox;
//?}
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.11 {
import net.minecraft.client.input.KeyEvent;
//?}
import net.minecraft.network.chat.Component;

/**
 * 文字入力・編集の画面（画面設計書 3.2）。背後に親の画面（全画面マップ）を描き、黒 50% の幕とパネルを重ねる。
 * 確定・キャンセル・削除の結果は {@link Callbacks} へ渡し、呼び出し側（{@link ScribbleUi}）がメモの追加・変更・削除を行う。
 * 閉じたら親の画面へ戻る。
 */
public final class NoteEditScreen extends Screen {
    /** 画面を開く時の値。 */
    public record Spec(MemoKind kind, boolean edit, String text, int color, FillLevel fill, TextSize size,
                       boolean onMinimap, boolean preSplit, ShapeKind shape) {
        /** 分ける前のメモではない（新規・メモ帳のメモ）場合の値。 */
        public Spec(MemoKind kind, boolean edit, String text, int color, FillLevel fill, TextSize size,
                    boolean onMinimap) {
            this(kind, edit, text, color, fill, size, onMinimap, false, null);
        }

        /** 図形ではない通常のメモの場合の値。 */
        public Spec(MemoKind kind, boolean edit, String text, int color, FillLevel fill, TextSize size,
                    boolean onMinimap, boolean preSplit) {
            this(kind, edit, text, color, fill, size, onMinimap, preSplit, null);
        }
    }

    /** 確定した値。 */
    public record Result(String text, int color, FillLevel fill, TextSize size, boolean onMinimap) {
    }

    /** 画面の結果の受け取り先。 */
    public interface Callbacks {
        void confirm(Result result);

        void cancel();

        void delete();
    }

    private static final int MAX_CHARS = 1000;
    private static final int CURTAIN = 0x80000000;
    private static final int PANEL_BG = 0xEE181818;
    private static final int PANEL_EDGE = 0xFF555555;
    private static final int TEXT_WHITE = 0xFFFFFFFF;
    private static final int TEXT_GRAY = 0xFFA0A0A0;
    private static final int TEXT_ERROR = 0xFFFF5555;
    private static final int TEXT_LABEL = 0xFFDDDDDD;

    private final Screen parent;
    private final Spec spec;
    private final Callbacks callbacks;

    private EditLayout layout;
    //? if >=1.19 {
    private MultiLineEditBox box;
    //?} else {
    /*private LegacyTextArea box;
    *///?}
    private Button saveButton;
    private boolean parentFailed;

    private String text;
    private int colorRgb;
    private FillLevel fill;
    private TextSize size;
    private boolean onMinimap;

    public NoteEditScreen(Screen parent, Spec spec, Callbacks callbacks) {
        super(Texts.tr((spec.edit() ? "mapscribble.screen.title.edit." : "mapscribble.screen.title.")
                + (spec.shape() != null ? "shape"
                        : spec.kind() == MemoKind.TEXT ? "text"
                        : (spec.kind() == MemoKind.REGION ? "enclose" : "line"))));
        this.parent = parent;
        this.spec = spec;
        this.callbacks = callbacks;
        this.text = spec.text() == null ? "" : spec.text();
        this.colorRgb = spec.color();
        this.fill = spec.fill();
        this.size = spec.size();
        this.onMinimap = spec.onMinimap();
    }

    @Override
    protected void init() {
        layout = new EditLayout(spec.kind(), spec.edit(), height);
        int px = layout.panelX(width);
        int py = layout.panelY();

        //? if >=1.21.11 {
        box = MultiLineEditBox.builder()
                .setX(px + EditLayout.MARGIN)
                .setY(py + layout.boxY())
                .build(font, EditLayout.BOX_WIDTH, layout.boxHeight(), Texts.tr("mapscribble.screen.label.text"));
        //?} elif >=1.19 {
        /*box = new MultiLineEditBox(font, px + EditLayout.MARGIN, py + layout.boxY(), EditLayout.BOX_WIDTH, layout.boxHeight(), Texts.empty(), Texts.tr("mapscribble.screen.label.text"));
        *///?} else {
        /*box = new LegacyTextArea(font, px + EditLayout.MARGIN, py + layout.boxY(), EditLayout.BOX_WIDTH, layout.boxHeight(), Texts.tr("mapscribble.screen.label.text"));
        *///?}
        box.setCharacterLimit(MAX_CHARS);
        box.setValueListener(value -> {
            text = value;
            updateSaveButton();
        });
        box.setValue(text);
        addRenderableWidget(box);

        addRenderableWidget(new ColorSwatchRow(px + EditLayout.MARGIN, py + layout.swatchY(), colorRgb,
                rgb -> colorRgb = rgb));

        int row1 = py + layout.cycleRow1Y();
        int left = px + EditLayout.CYCLE_LEFT_X;
        int right = px + EditLayout.CYCLE_RIGHT_X;
        if (layout.hasFill()) {
            //? if >=1.21.11 {
            addRenderableWidget(CycleButton.<FillLevel>builder(l -> Texts.tr(l.translationKey()), fill)
                    .withValues(FillLevel.values())
                    .create(left, row1, EditLayout.CYCLE_WIDTH, EditLayout.BUTTON_HEIGHT,
                            Texts.tr("mapscribble.screen.fill"), (b, v) -> fill = v));
            //?} else {
            /*addRenderableWidget(CycleButton.<FillLevel>builder(l -> Texts.tr(l.translationKey()))
                    .withValues(FillLevel.values())
                    .withInitialValue(fill)
                    .create(left, row1, EditLayout.CYCLE_WIDTH, EditLayout.BUTTON_HEIGHT,
                            Texts.tr("mapscribble.screen.fill"), (b, v) -> fill = v));
            *///?}
            addRenderableWidget(sizeButton(right, row1));
            addRenderableWidget(minimapButton(left, py + layout.cycleRow2Y()));
        } else {
            addRenderableWidget(sizeButton(left, row1));
            addRenderableWidget(minimapButton(right, row1));
        }

        int buttonsY = py + layout.buttonsY();
        if (spec.edit()) {
            addRenderableWidget(WidgetCompat.button(px + layout.deleteX(), buttonsY, layout.deleteWidth(),
                    EditLayout.BUTTON_HEIGHT, GuiCompat.withColor(Texts.tr("mapscribble.screen.delete"), 0xFF5555),
                    b -> delete()));
        }
        saveButton = addRenderableWidget(WidgetCompat.button(px + layout.saveX(), buttonsY,
                layout.footerButtonWidth(), EditLayout.BUTTON_HEIGHT, Texts.tr("mapscribble.screen.save"),
                b -> confirm()));
        addRenderableWidget(WidgetCompat.button(px + layout.cancelX(), buttonsY, layout.footerButtonWidth(),
                EditLayout.BUTTON_HEIGHT, Texts.tr("gui.cancel"), b -> cancel()));

        updateSaveButton();
        //? if >=1.20 {
        setInitialFocus(box);
        //?} else {
        /*WidgetCompat.focus(this, box);
        *///?}
    }

    private CycleButton<TextSize> sizeButton(int x, int y) {
        //? if >=1.21.11 {
        return CycleButton.<TextSize>builder(s -> Texts.tr(s.translationKey()), size)
                .withValues(TextSize.values())
                .create(x, y, EditLayout.CYCLE_WIDTH, EditLayout.BUTTON_HEIGHT,
                        Texts.tr("mapscribble.screen.size"), (b, v) -> size = v);
        //?} else {
        /*return CycleButton.<TextSize>builder(s -> Texts.tr(s.translationKey()))
                .withValues(TextSize.values())
                .withInitialValue(size)
                .create(x, y, EditLayout.CYCLE_WIDTH, EditLayout.BUTTON_HEIGHT,
                        Texts.tr("mapscribble.screen.size"), (b, v) -> size = v);
        *///?}
    }

    private CycleButton<Boolean> minimapButton(int x, int y) {
        //? if >=1.21.11 {
        return CycleButton.<Boolean>builder(
                        shown -> Texts.tr(shown ? "mapscribble.minimap.shown" : "mapscribble.minimap.hidden"),
                        onMinimap)
                .withValues(Arrays.asList(Boolean.TRUE, Boolean.FALSE))
                .create(x, y, EditLayout.CYCLE_WIDTH, EditLayout.BUTTON_HEIGHT,
                        Texts.tr("mapscribble.screen.minimap"), (b, v) -> onMinimap = v);
        //?} else {
        /*return CycleButton.<Boolean>builder(
                        shown -> Texts.tr(shown ? "mapscribble.minimap.shown" : "mapscribble.minimap.hidden"))
                .withValues(Arrays.asList(Boolean.TRUE, Boolean.FALSE))
                .withInitialValue(onMinimap)
                .create(x, y, EditLayout.CYCLE_WIDTH, EditLayout.BUTTON_HEIGHT,
                        Texts.tr("mapscribble.screen.minimap"), (b, v) -> onMinimap = v);
        *///?}
    }

    // ---- 確定・取り消し ----

    boolean canConfirm() {
        return spec.kind() != MemoKind.TEXT || !text.isBlank();
    }

    private void updateSaveButton() {
        if (saveButton != null) {
            saveButton.active = canConfirm();
        }
    }

    private void confirm() {
        if (!canConfirm()) {
            return;
        }
        callbacks.confirm(new Result(text, colorRgb, fill, size, onMinimap));
        close();
    }

    private void cancel() {
        callbacks.cancel();
        close();
    }

    private void delete() {
        callbacks.delete();
        close();
    }

    @Override
    public void onClose() {
        cancel();
    }

    private void close() {
        ScreenCompat.setScreen(parent);
    }

    //? if >=1.21.11 {
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && GuiCompat.isControlDown(event)) {
            confirm();
            return true;
        }
        return super.keyPressed(event);
    }
    //?} else {
    /*@Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == 257 || keyCode == 335) && GuiCompat.isControlDown(modifiers)) {
            confirm();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    *///?}

    //? if >=1.21.11 {
    @Override
    public void resize(int newWidth, int newHeight) {
        parent.resize(newWidth, newHeight);
        super.resize(newWidth, newHeight);
    }
    //?} else {
    /*@Override
    public void resize(Minecraft mc, int newWidth, int newHeight) {
        parent.resize(mc, newWidth, newHeight);
        super.resize(mc, newWidth, newHeight);
    }
    *///?}

    // ---- 描画 ----

    //? if >=26.1 {
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        renderCurtainAndPanelBg(Gfx.of(g), partialTick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        renderPanelForeground(Gfx.of(g));
    }
    //?} elif >=1.20.5 {
    /*@Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderCurtainAndPanelBg(Gfx.of(g), partialTick);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderPanelForeground(Gfx.of(g));
    }
    *///?} elif >=1.20 {
    /*// 1.20.5 より前の Screen#render は背景を描かないので、ここで先に呼ぶ
    @Override
    public void renderBackground(GuiGraphics g) {
        renderCurtainAndPanelBg(Gfx.of(g), 0f);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        renderPanelForeground(Gfx.of(g));
    }
    *///?} else {
    /*// 1.19.2・1.18.2 の Screen#render は背景を描かないので、ここで先に呼ぶ
    @Override
    public void renderBackground(PoseStack g) {
        renderCurtainAndPanelBg(Gfx.of(g), 0f);
    }

    @Override
    public void render(PoseStack g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        renderPanelForeground(Gfx.of(g));
    }
    *///?}

    //? if <1.20 {
    /*@Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        WidgetCompat.clearStaleFocus(this);
        return handled;
    }
    *///?}

    private void renderCurtainAndPanelBg(Gfx g, float partialTick) {
        if (!renderParent(g, partialTick)) {
            //? if >=26.1 {
            super.extractBackground(g.raw(), -1, -1, partialTick);
            //?} elif >=1.20.5 {
            /*super.renderBackground(g.raw(), -1, -1, partialTick);*/
            //?} else {
            /*super.renderBackground(g.raw());*/
            //?}
        }
        GuiCompat.nextLayer(g);
        GuiCompat.fill(g, 0, 0, width, height, CURTAIN);
        int px = layout.panelX(width);
        int py = layout.panelY();
        GuiCompat.fill(g, px, py, px + EditLayout.PANEL_WIDTH, py + layout.panelHeight(), PANEL_BG);
        GuiCompat.outline(g, px, py, EditLayout.PANEL_WIDTH, layout.panelHeight(), PANEL_EDGE);
    }

    private boolean renderParent(Gfx g, float partialTick) {
        if (parentFailed) {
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
            MapScribble.LOGGER.warn("MapScribble: 親の全画面マップを背後に描けなかったため、バニラの背景に切り替えます", e);
            return false;
        }
    }

    private void renderPanelForeground(Gfx g) {
        int px = layout.panelX(width);
        int py = layout.panelY();
        int left = px + EditLayout.MARGIN;

        GuiCompat.centeredText(g, font, headline(), px + EditLayout.PANEL_WIDTH / 2, py + layout.titleY(), TEXT_WHITE, false);
        GuiCompat.text(g, font, Texts.tr("mapscribble.screen.label.text"), left, py + layout.labelY(), TEXT_LABEL, false);

        int hintY = py + layout.counterY();
        if (spec.kind() == MemoKind.TEXT && text.isBlank()) {
            GuiCompat.text(g, font, Texts.tr("mapscribble.screen.error.text_required"), left, hintY, TEXT_ERROR, false);
        } else {
            GuiCompat.text(g, font, Texts.tr("mapscribble.screen.hint.keys"), left, hintY, TEXT_GRAY, false);
        }

        GuiCompat.text(g, font, Texts.tr("mapscribble.screen.label.color", colorName()), left,
                py + layout.colorLabelY(), TEXT_LABEL, false);
    }

    /** 見出し。分ける前のメモを編集する時は、後ろに灰色の補足を続ける（同じ1行。パネルの高さは変えない）。 */
    private Component headline() {
        if (!spec.preSplit()) {
            return title;
        }
        return Texts.empty().append(title)
                .append(GuiCompat.withColor(Texts.tr("mapscribble.screen.title.presplit"), 0xA0A0A0));
    }

    private Component colorName() {
        NoteColor c = NoteColor.of(colorRgb);
        if (c != null) {
            return Texts.tr(c.translationKey());
        }
        return Texts.lit(String.format(Locale.ROOT, "#%06X", colorRgb));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public String currentText() {
        return box == null ? null : box.getValue();
    }
}
