package io.github.radishsprouts.mapscribble.ui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.radishsprouts.mapscribble.compat.Gfx;
import io.github.radishsprouts.mapscribble.compat.GuiCompat;
import io.github.radishsprouts.mapscribble.compat.Texts;
import io.github.radishsprouts.mapscribble.compat.WidgetBase;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
//? if >=1.21.11 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}

/**
 * 共有画面のタブ 1 つ（94×16。設計書 4.1）。
 * 通常／ホバー／選択中／キーのフォーカス／押せない（通信中）を色でなく面と縁でも見分ける。
 */
public final class ShareTab extends WidgetBase {
    private static final int FACE_NORMAL = 0xFF33393F;
    private static final int FACE_HOVER = 0x1FFFFFFF;
    private static final int FACE_SELECTED = 0xFF1F5FA8;
    private static final int EDGE_NORMAL = 0xFF8A9199;
    private static final int EDGE_DISABLED = 0xFF50565E;
    private static final int TEXT_NORMAL = 0xFFE0E0E0;
    private static final int TEXT_DISABLED = 0xFF80868E;
    private static final int WHITE = 0xFFFFFFFF;

    private final Font font;
    private final Runnable onSelect;
    private boolean selected;

    public ShareTab(Font font, int x, int y, int width, int height, Component label, Runnable onSelect) {
        super(x, y, width, height, label);
        this.font = font;
        this.onSelect = onSelect;
    }

    public boolean isSelected() {
        return selected;
    }

    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    @Override
    protected void drawContents(Gfx g, int mouseX, int mouseY, float partialTick) {
        int x = left();
        int y = top();
        int w = getWidth();
        int h = getHeight();
        boolean focused = isFocused();
        boolean hover = hovered() && active;

        int bg = selected ? FACE_SELECTED : FACE_NORMAL;
        GuiCompat.fill(g, x, y, x + w, y + h, bg);
        if (hover && !selected) {
            GuiCompat.fill(g, x, y, x + w, y + h, FACE_HOVER);
        }

        int edge;
        if (focused) {
            edge = WHITE;
        } else if (selected) {
            edge = WHITE;
        } else if (!active) {
            edge = EDGE_DISABLED;
        } else {
            edge = EDGE_NORMAL;
        }
        GuiCompat.outline(g, x, y, w, h, edge);
        if (focused) {
            GuiCompat.outline(g, x + 1, y + 1, w - 2, h - 2, WHITE);
        }

        int textColor;
        if (selected || hover || focused) {
            textColor = WHITE;
        } else if (!active) {
            textColor = TEXT_DISABLED;
        } else {
            textColor = TEXT_NORMAL;
        }
        int textY = y + (h - font.lineHeight) / 2 + 1;
        GuiCompat.centeredText(g, font, getMessage(), x + w / 2, textY, textColor, false);
    }

    @Override
    protected void narrate(NarrationElementOutput out) {
        if (selected) {
            out.add(NarratedElementType.TITLE, Texts.tr("mapscribble.share.tab.selected", getMessage()));
        } else {
            defaultButtonNarrationText(out);
        }
    }

    //? if >=1.21.11 {
    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        if (active) {
            onSelect.run();
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return handleKey(event.key());
    }
    //?} else {
    /*@Override
    public void onClick(double mouseX, double mouseY) {
        if (active) {
            onSelect.run();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return handleKey(keyCode);
    }
    *///?}

    private boolean handleKey(int keyCode) {
        if (!active) {
            return false;
        }
        if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER
                || keyCode == InputConstants.KEY_SPACE) {
            GuiCompat.playButtonClickSound();
            onSelect.run();
            return true;
        }
        return false;
    }
}
