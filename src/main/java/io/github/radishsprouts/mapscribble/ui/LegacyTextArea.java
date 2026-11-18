package io.github.radishsprouts.mapscribble.ui;

// 1.18.2 だけの部品（設計書 13.8・13.8.1）。1.19.2 以降はバニラの MultiLineEditBox を使うので、ファイル全体を囲む
//? if <1.19 {
/*import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.radishsprouts.mapscribble.compat.Gfx;
import io.github.radishsprouts.mapscribble.compat.GuiCompat;
import io.github.radishsprouts.mapscribble.compat.Texts;
import io.github.radishsprouts.mapscribble.compat.WidgetBase;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;

// 1.19.2 以降の MultiLineEditBox と同じ外から見た形（setCharacterLimit・setValueListener・setValue・getValue）で、
// 1.19.3〜1.20.1 の MultiLineEditBox と同じ見た目に描く複数行の入力欄。編集の中身は TextAreaModel に任せる。
public final class LegacyTextArea extends WidgetBase {
    private static final int BORDER = 0xFFA0A0A0;
    private static final int BORDER_FOCUSED = 0xFFFFFFFF;
    private static final int FACE = 0xFF000000;
    private static final int TEXT_COLOR = 0xFFE0E0E0;
    private static final int CURSOR_COLOR = 0xFFD0D0D0;
    private static final int COUNTER_COLOR = 0xFFA0A0A0;
    private static final int THUMB_OUTER = 0xFF808080;
    private static final int THUMB_INNER = 0xFFC0C0C0;
    private static final int SCROLL_BAR_WIDTH = 8;
    private static final int BLINK_MS = 300;
    private static final double SCROLL_RATE = TextAreaModel.LINE_HEIGHT / 2.0;

    private final Font font;
    private final TextAreaModel model;
    private Consumer<String> valueListener = v -> {
    };
    private long focusTime;
    private boolean scrolling;
    private boolean selecting;

    public LegacyTextArea(Font font, int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
        this.font = font;
        this.model = new TextAreaModel(s -> font.width(s));
        model.setWrapWidth(width - 2 * TextAreaModel.PADDING);
        model.setViewportHeight(height);
    }

    public void setCharacterLimit(int limit) {
        model.setCharacterLimit(limit);
    }

    public void setValueListener(Consumer<String> listener) {
        this.valueListener = listener;
    }

    public void setValue(String value) {
        model.setValue(value);
        valueListener.accept(model.value());
    }

    public String getValue() {
        return model.value();
    }

    // ---- 描画 ----

    @Override
    protected void drawContents(Gfx g, int mouseX, int mouseY, float partialTick) {
        int x = left();
        int y = top();
        int w = this.width;
        int h = this.height;
        boolean focused = isFocused();

        GuiCompat.fill(g, x, y, x + w, y + h, focused ? BORDER_FOCUSED : BORDER);
        GuiCompat.fill(g, x + 1, y + 1, x + w - 1, y + h - 1, FACE);

        GuiCompat.enableScissor(g, x + 1, y + 1, x + w - 1, y + h - 1);
        try {
            drawText(g, x, y, w, h, focused);
        } finally {
            GuiCompat.disableScissor(g);
        }

        if (model.scrollbarVisible()) {
            int thumbH = model.thumbHeight();
            int top = y + model.thumbTop();
            GuiCompat.fill(g, x + w, top, x + w + SCROLL_BAR_WIDTH, top + thumbH, THUMB_OUTER);
            GuiCompat.fill(g, x + w, top, x + w + SCROLL_BAR_WIDTH - 1, top + thumbH - 1, THUMB_INNER);
        }

        if (model.hasCharacterLimit()) {
            Component counter = Texts.tr("mapscribble.screen.counter", model.value().length(), model.characterLimit());
            GuiCompat.text(g, font, counter, x + w - font.width(counter), y + h + 4, COUNTER_COLOR, true);
        }
    }

    private void drawText(Gfx g, int x, int y, int w, int h, boolean focused) {
        int textX = x + TextAreaModel.PADDING;
        int offset = (int) Math.round(model.scroll());
        int firstY = y + TextAreaModel.PADDING - offset;
        List<TextAreaModel.Line> lines = model.lines();
        String value = model.value();

        // 文字
        for (int i = 0; i < lines.size(); i++) {
            int lineY = firstY + i * TextAreaModel.LINE_HEIGHT;
            if (lineY + TextAreaModel.LINE_HEIGHT <= y || lineY >= y + h) {
                continue;
            }
            TextAreaModel.Line line = lines.get(i);
            if (line.end() > line.begin()) {
                GuiCompat.text(g, font, Texts.lit(value.substring(line.begin(), line.end())), textX, lineY, TEXT_COLOR, true);
            }
        }

        // 選択（文字の後に重ねる。論理演算 OR_REVERSE で反転して見える）
        if (model.hasSelection()) {
            int from = model.selectionStart();
            int to = model.selectionEnd();
            for (int i = 0; i < lines.size(); i++) {
                TextAreaModel.Line line = lines.get(i);
                int lineY = firstY + i * TextAreaModel.LINE_HEIGHT;
                // 行に含まれる範囲は、折り返していない行では末尾の改行の文字まで
                int extEnd = line.soft() ? line.end() : line.end() + 1;
                boolean overlaps = from < extEnd && to > line.begin();
                if (!overlaps || lineY + TextAreaModel.LINE_HEIGHT <= y || lineY >= y + h) {
                    continue;
                }
                int startX = textX + font.width(value.substring(line.begin(), Math.max(from, line.begin())));
                int endX = to > line.end()
                        ? x + w - 1
                        : textX + font.width(value.substring(line.begin(), to));
                highlight(startX, lineY, endX, lineY + TextAreaModel.LINE_HEIGHT);
            }
        }

        // カーソル（フォーカスを得た時から 300ms ごとに点滅）
        boolean blinkOn = focused && ((Util.getMillis() - focusTime) / BLINK_MS) % 2 == 0;
        if (blinkOn) {
            int cursor = model.cursor();
            int li = model.lineAtCursor();
            TextAreaModel.Line line = lines.get(li);
            int lineY = firstY + li * TextAreaModel.LINE_HEIGHT;
            int cx = textX + font.width(value.substring(line.begin(), cursor));
            if (cursor < value.length()) {
                GuiCompat.fill(g, cx, lineY - 1, cx + 1, lineY + 1 + TextAreaModel.LINE_HEIGHT, CURSOR_COLOR);
            } else {
                GuiCompat.text(g, font, Texts.lit("_"), cx, lineY, CURSOR_COLOR, true);
            }
        }
    }

    // 1.18.2 の EditBox#renderHighlight と同じ描き方（青 0xFF0000FF を OR_REVERSE で重ねる）
    private static void highlight(int x1, int y1, int x2, int y2) {
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder builder = tesselator.getBuilder();
        RenderSystem.setShader(GameRenderer::getPositionShader);
        RenderSystem.setShaderColor(0.0F, 0.0F, 1.0F, 1.0F);
        RenderSystem.disableTexture();
        RenderSystem.enableColorLogicOp();
        RenderSystem.logicOp(GlStateManager.LogicOp.OR_REVERSE);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        builder.vertex((double) x1, (double) y2, 0.0D).endVertex();
        builder.vertex((double) x2, (double) y2, 0.0D).endVertex();
        builder.vertex((double) x2, (double) y1, 0.0D).endVertex();
        builder.vertex((double) x1, (double) y1, 0.0D).endVertex();
        tesselator.end();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableColorLogicOp();
        RenderSystem.enableTexture();
    }

    @Override
    protected void narrate(NarrationElementOutput out) {
        out.add(NarratedElementType.TITLE, Texts.tr("gui.narrate.editBox", getMessage(), model.value()));
    }

    @Override
    protected void focusChanged(boolean focused) {
        if (focused) {
            focusTime = Util.getMillis();
        }
    }

    // ---- 入力 ----

    private void edited(String before) {
        if (!before.equals(model.value())) {
            valueListener.accept(model.value());
        }
    }

    private static String filter(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || SharedConstants.isAllowedChatCharacter(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!this.visible || !isFocused()) {
            return false;
        }
        String before = model.value();
        boolean shift = Screen.hasShiftDown();
        boolean ctrl = Screen.hasControlDown();
        Minecraft mc = Minecraft.getInstance();
        if (Screen.isSelectAll(keyCode)) {
            model.selectAll();
            return true;
        }
        if (Screen.isCopy(keyCode)) {
            TextFieldHelper.setClipboardContents(mc, model.selectedText());
            return true;
        }
        if (Screen.isPaste(keyCode)) {
            model.insert(filter(TextFieldHelper.getClipboardContents(mc)));
            edited(before);
            return true;
        }
        if (Screen.isCut(keyCode)) {
            TextFieldHelper.setClipboardContents(mc, model.selectedText());
            model.deleteSelection();
            edited(before);
            return true;
        }
        switch (keyCode) {
            case 259 -> model.backspace(ctrl);
            case 261 -> model.delete(ctrl);
            case 263 -> model.moveLeft(shift, ctrl);
            case 262 -> model.moveRight(shift, ctrl);
            case 265 -> model.moveUp(shift);
            case 264 -> model.moveDown(shift);
            case 266 -> model.moveLines(-model.visibleLineCount(), shift);
            case 267 -> model.moveLines(model.visibleLineCount(), shift);
            case 268 -> model.home(shift, ctrl);
            case 269 -> model.end(shift, ctrl);
            case 257, 335 -> {
                // Ctrl+Enter は画面が保存として先に処理する。ここへ来たら改行
                if (ctrl) {
                    return false;
                }
                model.insert("\n");
            }
            default -> {
                return false;
            }
        }
        edited(before);
        return true;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (!this.visible || !isFocused() || !SharedConstants.isAllowedChatCharacter(codePoint)) {
            return false;
        }
        String before = model.value();
        model.insert(Character.toString(codePoint));
        edited(before);
        return true;
    }

    private boolean inside(double mouseX, double mouseY) {
        return mouseX >= left() && mouseX < left() + this.width && mouseY >= top() && mouseY < top() + this.height;
    }

    private void takeFocus() {
        if (!isFocused()) {
            changeFocus(true);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!this.visible || !this.active) {
            return false;
        }
        boolean onBar = model.scrollbarVisible() && button == 0
                && mouseX >= left() + this.width && mouseX <= left() + this.width + SCROLL_BAR_WIDTH
                && mouseY >= top() && mouseY < top() + this.height;
        if (onBar) {
            takeFocus();
            scrolling = true;
            return true;
        }
        if (inside(mouseX, mouseY)) {
            takeFocus();
            if (button == 0) {
                selecting = true;
                model.setCursorFromPoint(mouseX - (left() + TextAreaModel.PADDING),
                        mouseY - (top() + TextAreaModel.PADDING), Screen.hasShiftDown());
            }
            return true;
        }
        // 欄の外のクリックでフォーカスを外す（バニラの EditBox と同じ）
        if (isFocused()) {
            changeFocus(true);
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            scrolling = false;
            selecting = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!this.visible || !isFocused()) {
            return false;
        }
        if (scrolling) {
            if (mouseY < top()) {
                model.setScroll(0);
            } else if (mouseY > top() + this.height) {
                model.setScroll(model.maxScroll());
            } else {
                int thumbH = model.thumbHeight();
                double rate = Math.max(1, model.maxScroll() / Math.max(1, this.height - thumbH));
                model.scrollBy(dragY * rate);
            }
            return true;
        }
        if (selecting && button == 0) {
            model.setCursorFromPoint(mouseX - (left() + TextAreaModel.PADDING),
                    mouseY - (top() + TextAreaModel.PADDING), true);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (!this.visible) {
            return false;
        }
        model.scrollBy(-delta * SCROLL_RATE);
        return true;
    }
}
*///?}
