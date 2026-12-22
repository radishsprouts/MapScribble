package io.github.radishsprouts.mapscribble.ui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.radishsprouts.mapscribble.compat.Gfx;
import io.github.radishsprouts.mapscribble.compat.GuiCompat;
import io.github.radishsprouts.mapscribble.compat.Texts;
import io.github.radishsprouts.mapscribble.compat.WidgetBase;
import io.github.radishsprouts.mapscribble.share.ShareLayout;
import io.github.radishsprouts.mapscribble.share.ShareLedger;
import io.github.radishsprouts.mapscribble.share.ShareText;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
//? if >=1.21.11 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}

/**
 * 「自分のコード」タブの一覧（6 行表示。設計書 4.6）。
 * 行を押すと選ぶだけで何も起きない。↑↓ とホイールで移動・スクロールする。
 */
public final class ShareCodeList extends WidgetBase {
    private static final int LIST_BG = 0x8C000000;
    private static final int EDGE = 0xFF50565E;
    private static final int FACE_SELECTED = 0xFF1F5FA8;
    private static final int FACE_HOVER = 0x1FFFFFFF;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int LIGHT = 0xFFE0E0E0;
    private static final int GRAY = 0xFFA0A0A0;
    private static final int ERROR_RED = 0xFFFF8080;
    private static final int SCROLLBAR = 0x80FFFFFF;

    private final Font font;
    private final Consumer<String> onSelect;
    private final Consumer<Integer> onScroll;

    private ShareLedger.ReadStatus status = ShareLedger.ReadStatus.MISSING;
    private List<ShareLedger.Entry> entries = List.of();
    private String selectedCode;
    private int scroll;
    private String hoveredFullDimension;

    public ShareCodeList(Font font, int x, int y, int width, Consumer<String> onSelect, Consumer<Integer> onScroll) {
        super(x, y, width, ShareLayout.CODES_LIST_HEIGHT, Texts.tr("mapscribble.share.codes"));
        this.font = font;
        this.onSelect = onSelect;
        this.onScroll = onScroll;
    }

    public void setData(ShareLedger.ReadStatus status, List<ShareLedger.Entry> entries, String selectedCode,
            int scroll) {
        this.status = status == null ? ShareLedger.ReadStatus.MISSING : status;
        this.entries = entries == null ? List.of() : entries;
        this.selectedCode = selectedCode;
        this.scroll = scroll;
        clampScroll();
    }

    /** 直前の描画でマウス下にあった切り詰め済みディメンション全文（無ければ null）。 */
    public String hoveredFullDimension() {
        return hoveredFullDimension;
    }

    @Override
    protected void drawContents(Gfx g, int mouseX, int mouseY, float partialTick) {
        hoveredFullDimension = null;
        int x = left();
        int y = top();
        int w = getWidth();
        int h = getHeight();
        GuiCompat.fill(g, x, y, x + w, y + h, LIST_BG);
        GuiCompat.outline(g, x, y, w, h, isFocused() ? WHITE : EDGE);

        if (status == ShareLedger.ReadStatus.BROKEN) {
            GuiCompat.centeredText(g, font, Texts.tr("mapscribble.share.codes.broken"),
                    x + w / 2, y + 31, ERROR_RED, false);
            GuiCompat.centeredText(g, font, Texts.tr("mapscribble.share.codes.broken.desc"),
                    x + w / 2, y + 45, GRAY, false);
            return;
        }
        if (entries.isEmpty()) {
            GuiCompat.centeredText(g, font, Texts.tr("mapscribble.share.codes.empty"),
                    x + w / 2, y + 31, WHITE, false);
            GuiCompat.centeredText(g, font, Texts.tr("mapscribble.share.codes.empty.desc"),
                    x + w / 2, y + 45, GRAY, false);
            return;
        }

        int hoveredRow = active ? rowAt(mouseX, mouseY) : -1;
        long nowMs = System.currentTimeMillis();
        for (int v = 0; v < ShareLayout.CODES_VISIBLE_ROWS; v++) {
            int index = scroll + v;
            if (index >= entries.size()) {
                break;
            }
            ShareLedger.Entry entry = entries.get(index);
            int rowY = y + 1 + v * ShareLayout.CODES_ROW_HEIGHT;
            boolean selected = entry.code().equals(selectedCode);
            if (selected) {
                GuiCompat.fill(g, x + 1, rowY, x + w - 1, rowY + ShareLayout.CODES_ROW_HEIGHT, FACE_SELECTED);
                GuiCompat.outline(g, x + 1, rowY, w - 2, ShareLayout.CODES_ROW_HEIGHT, WHITE);
            } else if (index == hoveredRow) {
                GuiCompat.fill(g, x + 1, rowY, x + w - 1, rowY + ShareLayout.CODES_ROW_HEIGHT, FACE_HOVER);
            }
            if (isFocused() && selected) {
                GuiCompat.outline(g, x + 2, rowY + 1, w - 4, ShareLayout.CODES_ROW_HEIGHT - 2, WHITE);
            }

            int textY = rowY + 3;
            int subColor = selected ? LIGHT : GRAY;
            GuiCompat.text(g, font, Texts.lit(entry.formattedCode()), x + 5, textY, WHITE, false);

            String dimFull = dimensionDisplay(entry.dimension());
            String dimShown = NotebookPanel.ellipsize(dimFull, ShareLayout.CODES_DIM_WIDTH, font::width);
            GuiCompat.text(g, font, Texts.lit(dimShown), x + ShareLayout.CODES_DIM_X - ShareLayout.MARGIN,
                    textY, subColor, false);
            if (index == hoveredRow && !dimShown.equals(dimFull)) {
                hoveredFullDimension = dimFull;
            }

            String countText = entry.memoCount() == 1
                    ? Texts.tr("mapscribble.share.codes.count.one").getString()
                    : Texts.tr("mapscribble.share.codes.count", ShareText.count(entry.memoCount())).getString();
            GuiCompat.text(g, font, Texts.lit(countText),
                    x + ShareLayout.CODES_COUNT_RIGHT_X - ShareLayout.MARGIN - font.width(countText),
                    textY, subColor, false);

            String dateText = entry.isExpired(nowMs)
                    ? Texts.tr("mapscribble.share.codes.maybe_gone").getString()
                    : ShareText.formatDate(entry.expiresAt());
            GuiCompat.text(g, font, Texts.lit(dateText),
                    x + ShareLayout.CODES_DATE_RIGHT_X - ShareLayout.MARGIN - font.width(dateText),
                    textY, subColor, false);
        }

        if (entries.size() > ShareLayout.CODES_VISIBLE_ROWS) {
            int trackH = ShareLayout.CODES_VISIBLE_ROWS * ShareLayout.CODES_ROW_HEIGHT;
            int barH = Math.max(6, trackH * ShareLayout.CODES_VISIBLE_ROWS / entries.size());
            int maxScroll = entries.size() - ShareLayout.CODES_VISIBLE_ROWS;
            int barY = y + 1 + (trackH - barH) * scroll / Math.max(1, maxScroll);
            int barX = x + ShareLayout.CODES_SCROLLBAR_X - ShareLayout.MARGIN;
            GuiCompat.fill(g, barX, barY, barX + ShareLayout.CODES_SCROLLBAR_WIDTH, barY + barH, SCROLLBAR);
        }
    }

    static String dimensionDisplay(String dimensionId) {
        String key = ShareText.dimensionTranslationKey(dimensionId);
        return key != null ? Texts.tr(key).getString() : (dimensionId == null ? "" : dimensionId);
    }

    private int rowAt(double mouseX, double mouseY) {
        if (mouseX < left() + 1 || mouseX >= left() + getWidth() - 1 || mouseY < top() + 1) {
            return -1;
        }
        int v = (int) ((mouseY - top() - 1) / ShareLayout.CODES_ROW_HEIGHT);
        if (v < 0 || v >= ShareLayout.CODES_VISIBLE_ROWS) {
            return -1;
        }
        int index = scroll + v;
        return index < entries.size() ? index : -1;
    }

    private int selectedIndex() {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).code().equals(selectedCode)) {
                return i;
            }
        }
        return entries.isEmpty() ? -1 : 0;
    }

    private void selectIndex(int index) {
        if (index < 0 || index >= entries.size()) {
            return;
        }
        String code = entries.get(index).code();
        selectedCode = code;
        scrollTo(index);
        onSelect.accept(code);
        onScroll.accept(scroll);
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(scroll, Math.max(0, entries.size() - ShareLayout.CODES_VISIBLE_ROWS)));
    }

    private void scrollTo(int index) {
        if (index < scroll) {
            scroll = index;
        } else if (index >= scroll + ShareLayout.CODES_VISIBLE_ROWS) {
            scroll = index - ShareLayout.CODES_VISIBLE_ROWS + 1;
        }
        clampScroll();
    }

    private boolean scrollBy(double amount) {
        if (entries.size() <= ShareLayout.CODES_VISIBLE_ROWS || amount == 0) {
            return false;
        }
        scroll += amount > 0 ? -1 : 1;
        clampScroll();
        onScroll.accept(scroll);
        return true;
    }

    @Override
    protected void narrate(NarrationElementOutput out) {
        int idx = selectedIndex();
        if (idx >= 0) {
            out.add(NarratedElementType.TITLE, Texts.lit(entries.get(idx).formattedCode()));
        } else {
            defaultButtonNarrationText(out);
        }
    }

    //? if >=1.21.11 {
    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        if (!active || status == ShareLedger.ReadStatus.BROKEN) {
            return;
        }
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
        if (!active || status == ShareLedger.ReadStatus.BROKEN) {
            return;
        }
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

    //? if >=1.20.5 {
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return isMouseOver(mouseX, mouseY) && scrollBy(scrollY);
    }
    //?} else {
    /*@Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return isMouseOver(mouseX, mouseY) && scrollBy(delta);
    }
    *///?}

    private boolean handleKey(int keyCode) {
        if (!active || !isFocused() || entries.isEmpty() || status == ShareLedger.ReadStatus.BROKEN) {
            return false;
        }
        int idx = selectedIndex();
        if (keyCode == InputConstants.KEY_DOWN) {
            selectIndex(Math.min(entries.size() - 1, idx + 1));
            return true;
        }
        if (keyCode == InputConstants.KEY_UP) {
            selectIndex(Math.max(0, idx - 1));
            return true;
        }
        return false;
    }
}
