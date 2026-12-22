package io.github.radishsprouts.mapscribble.ui;

import io.github.radishsprouts.mapscribble.compat.Gfx;
import io.github.radishsprouts.mapscribble.compat.GuiCompat;
import io.github.radishsprouts.mapscribble.compat.Texts;
import io.github.radishsprouts.mapscribble.share.ShareFormat;
import io.github.radishsprouts.mapscribble.share.ShareLayout;
import io.github.radishsprouts.mapscribble.share.ShareText;
import net.minecraft.client.gui.Font;

/**
 * 「地図でメモを選ぶ」間の帯（256×41。設計書 4.3）。普段の帯の代わりに同じ位置へ出す。
 */
public final class SharePickBand {
    private static final int BG = 0xCC101418;
    private static final int EDGE = 0x33FFFFFF;
    private static final int HINT_BG = 0xE6101418;
    private static final int BTN_ON_TOP = 0xFF8B8B8B;
    private static final int BTN_ON_BOT = 0xFF6A6A6A;
    private static final int BTN_OFF = 0xFF2C2C2C;
    private static final int BTN_EDGE = 0xFF000000;
    private static final int BTN_HOVER = 0xFFFFFFFF;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int YELLOW = 0xFFFFE600;
    private static final int GRAY = 0xFFA0A0A0;

    private static final String[] BUTTON_KEYS = {
            "mapscribble.share.pick.done",
            "mapscribble.share.pick.clear",
            "mapscribble.share.pick.cancel"
    };

    private SharePickBand() {
    }

    public static boolean contains(double guiX, double guiY, int bandX, int bandY) {
        return guiX >= bandX && guiX < bandX + ShareLayout.PICK_BAND_WIDTH
                && guiY >= bandY && guiY < bandY + ShareLayout.PICK_BAND_HEIGHT;
    }

    /** 押したボタン番号（0=選び終える, 1=全部外す, 2=やめる）。外なら -1。 */
    public static int buttonAt(double guiX, double guiY, int bandX, int bandY, int count) {
        int by = bandY + ShareLayout.PICK_BAND_BTN_Y;
        if (guiY < by || guiY >= by + ShareLayout.PICK_BAND_BTN_H) {
            return -1;
        }
        for (int i = 0; i < 3; i++) {
            int bx = bandX + ShareLayout.pickBandButtonX(i);
            if (guiX >= bx && guiX < bx + ShareLayout.PICK_BAND_BTN_W) {
                boolean enabled = (i == 2) || count > 0;
                return enabled ? i : -1;
            }
        }
        return -1;
    }

    public static void render(Gfx g, Font font, int bandX, int bandY, int screenH, int mouseX, int mouseY, int count) {
        GuiCompat.fill(g, bandX, bandY, bandX + ShareLayout.PICK_BAND_WIDTH,
                bandY + ShareLayout.PICK_BAND_HEIGHT, BG);
        GuiCompat.outline(g, bandX, bandY, ShareLayout.PICK_BAND_WIDTH, ShareLayout.PICK_BAND_HEIGHT, EDGE);

        int labelColor = count > ShareFormat.MAX_MEMOS ? YELLOW : WHITE;
        GuiCompat.text(g, font, Texts.tr("mapscribble.share.pick.count", ShareText.count(count)),
                bandX + ShareLayout.PICK_BAND_LABEL_X, bandY + ShareLayout.PICK_BAND_LABEL_Y, labelColor, false);

        int hovered = buttonAt(mouseX, mouseY, bandX, bandY, count);
        int by = bandY + ShareLayout.PICK_BAND_BTN_Y;
        for (int i = 0; i < 3; i++) {
            int bx = bandX + ShareLayout.pickBandButtonX(i);
            boolean enabled = (i == 2) || count > 0;
            if (enabled) {
                GuiCompat.fill(g, bx, by, bx + ShareLayout.PICK_BAND_BTN_W, by + ShareLayout.PICK_BAND_BTN_H / 2,
                        BTN_ON_TOP);
                GuiCompat.fill(g, bx, by + ShareLayout.PICK_BAND_BTN_H / 2, bx + ShareLayout.PICK_BAND_BTN_W,
                        by + ShareLayout.PICK_BAND_BTN_H, BTN_ON_BOT);
            } else {
                GuiCompat.fill(g, bx, by, bx + ShareLayout.PICK_BAND_BTN_W, by + ShareLayout.PICK_BAND_BTN_H, BTN_OFF);
            }
            GuiCompat.outline(g, bx, by, ShareLayout.PICK_BAND_BTN_W, ShareLayout.PICK_BAND_BTN_H,
                    i == hovered ? BTN_HOVER : BTN_EDGE);
            int textY = by + (ShareLayout.PICK_BAND_BTN_H - font.lineHeight) / 2 + 1;
            GuiCompat.centeredText(g, font, Texts.tr(BUTTON_KEYS[i]),
                    bx + ShareLayout.PICK_BAND_BTN_W / 2, textY, enabled ? WHITE : GRAY, false);
        }

        // 説明の行（帯の下。下端近くなら帯の上）
        String hint = Texts.tr("mapscribble.share.pick.hint").getString();
        int hw = font.width(hint);
        int hintY = bandY + ShareLayout.PICK_BAND_HEIGHT + 2;
        if (hintY + 12 > screenH) {
            hintY = Math.max(0, bandY - 14);
        }
        GuiCompat.fill(g, bandX + 1, hintY, bandX + 1 + hw + 4, hintY + 12, HINT_BG);
        GuiCompat.text(g, font, Texts.lit(hint), bandX + 3, hintY + 2, WHITE, false);
    }
}
