package io.github.radishsprouts.mapscribble.ui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.radishsprouts.mapscribble.compat.Gfx;
import io.github.radishsprouts.mapscribble.compat.GuiCompat;
import io.github.radishsprouts.mapscribble.compat.Texts;
import io.github.radishsprouts.mapscribble.compat.WidgetBase;
import io.github.radishsprouts.mapscribble.share.ShareLayout;
import io.github.radishsprouts.mapscribble.share.ShareText;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
//? if >=1.21.11 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}

/**
 * 書き出す範囲を 1 つ選ばせる 3 行のラジオ一覧（設計書 4.2）。
 * 行を押すと選ばれ、フォーカス時は ↑↓ で動く（端で止まる。Enter / Space は何もしない）。
 */
public final class ShareScopeList extends WidgetBase {
    private static final int LIST_BG = 0x8C000000;
    private static final int EDGE = 0xFF50565E;
    private static final int FACE_SELECTED = 0xFF1F5FA8;
    private static final int FACE_HOVER = 0x1FFFFFFF;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int LIGHT = 0xFFE0E0E0;
    private static final int GRAY = 0xFFA0A0A0;

    private static final ShareText.ExportScope[] SCOPES = ShareText.ExportScope.values();

    private final Font font;
    private final Consumer<ShareText.ExportScope> onChange;
    private ShareText.ExportScope selected = ShareText.ExportScope.VISIBLE;
    private int[] counts = new int[3];

    public ShareScopeList(Font font, int x, int y, int width, Consumer<ShareText.ExportScope> onChange) {
        super(x, y, width, ShareLayout.SCOPE_HEIGHT, Texts.tr("mapscribble.share.scope"));
        this.font = font;
        this.onChange = onChange;
    }

    public void setSelected(ShareText.ExportScope scope) {
        this.selected = scope == null ? ShareText.ExportScope.VISIBLE : scope;
    }

    public void setCounts(int visibleCount, int allCount, int pickedCount) {
        this.counts = new int[] {visibleCount, allCount, pickedCount};
    }

    @Override
    protected void drawContents(Gfx g, int mouseX, int mouseY, float partialTick) {
        int x = left();
        int y = top();
        int w = getWidth();
        int h = getHeight();
        GuiCompat.fill(g, x, y, x + w, y + h, LIST_BG);
        GuiCompat.outline(g, x, y, w, h, isFocused() ? WHITE : EDGE);

        int hoveredRow = active ? rowAt(mouseX, mouseY) : -1;
        for (int i = 0; i < SCOPES.length; i++) {
            ShareText.ExportScope scope = SCOPES[i];
            int rowY = y + 1 + i * ShareLayout.SCOPE_ROW_HEIGHT;
            boolean isSelected = scope == selected;
            if (isSelected) {
                GuiCompat.fill(g, x + 1, rowY, x + w - 1, rowY + ShareLayout.SCOPE_ROW_HEIGHT, FACE_SELECTED);
                GuiCompat.outline(g, x + 1, rowY, w - 2, ShareLayout.SCOPE_ROW_HEIGHT, WHITE);
            } else if (i == hoveredRow) {
                GuiCompat.fill(g, x + 1, rowY, x + w - 1, rowY + ShareLayout.SCOPE_ROW_HEIGHT, FACE_HOVER);
            }
            if (isFocused() && isSelected) {
                GuiCompat.outline(g, x + 2, rowY + 1, w - 4, ShareLayout.SCOPE_ROW_HEIGHT - 2, WHITE);
            }
            drawRadio(g, x + 5, rowY + 3, isSelected);
            int textY = rowY + 3;
            GuiCompat.text(g, font, labelOf(scope), x + 18, textY, active ? WHITE : GRAY, false);
            String countText = Texts.tr("mapscribble.share.count", ShareText.count(counts[i])).getString();
            int countColor = isSelected ? LIGHT : GRAY;
            GuiCompat.text(g, font, Texts.lit(countText), x + w - 5 - font.width(countText), textY,
                    active ? countColor : GRAY, false);
        }
    }

    /** 8×8 の丸（四隅の 1px を欠いた輪郭）。選択中は中に 4×4 の点。 */
    private static void drawRadio(Gfx g, int rx, int ry, boolean selected) {
        int col = selected ? WHITE : GRAY;
        GuiCompat.fill(g, rx + 1, ry, rx + 7, ry + 1, col);
        GuiCompat.fill(g, rx + 1, ry + 7, rx + 7, ry + 8, col);
        GuiCompat.fill(g, rx, ry + 1, rx + 1, ry + 7, col);
        GuiCompat.fill(g, rx + 7, ry + 1, rx + 8, ry + 7, col);
        if (selected) {
            GuiCompat.fill(g, rx + 2, ry + 2, rx + 6, ry + 6, WHITE);
        }
    }

    private static net.minecraft.network.chat.Component labelOf(ShareText.ExportScope scope) {
        return switch (scope) {
            case VISIBLE -> Texts.tr("mapscribble.share.scope.visible");
            case ALL -> Texts.tr("mapscribble.share.scope.all");
            case PICKED -> Texts.tr("mapscribble.share.scope.picked");
        };
    }

    private int rowAt(double mouseX, double mouseY) {
        if (mouseX < left() + 1 || mouseX >= left() + getWidth() - 1 || mouseY < top() + 1) {
            return -1;
        }
        int row = (int) ((mouseY - top() - 1) / ShareLayout.SCOPE_ROW_HEIGHT);
        return row >= 0 && row < SCOPES.length ? row : -1;
    }

    private void selectIndex(int index) {
        if (!active || index < 0 || index >= SCOPES.length) {
            return;
        }
        ShareText.ExportScope next = SCOPES[index];
        if (next != selected) {
            selected = next;
            onChange.accept(next);
        }
    }

    @Override
    protected void narrate(NarrationElementOutput out) {
        int idx = selected.ordinal();
        String countText = Texts.tr("mapscribble.share.count", ShareText.count(counts[idx])).getString();
        out.add(NarratedElementType.TITLE,
                Texts.lit(labelOf(selected).getString() + " " + countText));
    }

    //? if >=1.21.11 {
    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        int row = rowAt(event.x(), event.y());
        if (row >= 0) {
            selectIndex(row);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return handleKey(event.key());
    }
    //?} else {
    /*@Override
    public void onClick(double mouseX, double mouseY) {
        int row = rowAt(mouseX, mouseY);
        if (row >= 0) {
            selectIndex(row);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return handleKey(keyCode);
    }
    *///?}

    private boolean handleKey(int keyCode) {
        if (!active || !isFocused()) {
            return false;
        }
        if (keyCode == InputConstants.KEY_DOWN) {
            selectIndex(Math.min(SCOPES.length - 1, selected.ordinal() + 1));
            return true;
        }
        if (keyCode == InputConstants.KEY_UP) {
            selectIndex(Math.max(0, selected.ordinal() - 1));
            return true;
        }
        return false;
    }
}
