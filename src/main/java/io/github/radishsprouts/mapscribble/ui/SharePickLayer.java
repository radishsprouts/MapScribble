package io.github.radishsprouts.mapscribble.ui;

import io.github.radishsprouts.mapscribble.compat.Gfx;
import io.github.radishsprouts.mapscribble.compat.GuiCompat;
import io.github.radishsprouts.mapscribble.draw.HitTester;
import io.github.radishsprouts.mapscribble.draw.MemoStyle;
import io.github.radishsprouts.mapscribble.geom.Projection;
import io.github.radishsprouts.mapscribble.geom.Rect;
import io.github.radishsprouts.mapscribble.geom.TextBox;
import io.github.radishsprouts.mapscribble.model.MapPoint;
import io.github.radishsprouts.mapscribble.model.Memo;
import io.github.radishsprouts.mapscribble.model.MemoKind;
import io.github.radishsprouts.mapscribble.share.SharePickState;
import java.util.List;
import net.minecraft.client.gui.Font;

/**
 * 地図上で選んだメモの枠・チェック印と、ドラッグ中の選択枠を描く（設計書 4.3）。
 */
public final class SharePickLayer {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int BLACK = 0xFF000000;
    private static final int BLUE = 0xFF1F5FA8;
    private static final int BADGE_SIZE = 11;

    private SharePickLayer() {
    }

    /** 選んだメモの印とドラッグ中の枠を GUI 座標で描く。 */
    public static void render(Gfx g, Font font, Projection proj, List<Memo> memos, SharePickState pick,
            int guiScale, int screenW, int screenH, boolean textVisible) {
        if (pick == null || !pick.isActive() || proj == null) {
            return;
        }
        int scale = Math.max(1, guiScale);
        if (memos != null && !pick.pickedIds().isEmpty()) {
            for (Memo m : memos) {
                if (!pick.isPicked(m.id()) || m.points().isEmpty()) {
                    continue;
                }
                Rect worldBounds = memoBounds(m, font, proj, scale, textVisible);
                if (worldBounds == null) {
                    continue;
                }
                int x1 = (int) Math.floor(proj.toScreenX(worldBounds.minX()) / scale);
                int y1 = (int) Math.floor(proj.toScreenY(worldBounds.minZ()) / scale);
                int x2 = (int) Math.ceil(proj.toScreenX(worldBounds.maxX()) / scale);
                int y2 = (int) Math.ceil(proj.toScreenY(worldBounds.maxZ()) / scale);
                if (x2 < -12 || x1 > screenW + 12 || y2 < -12 || y1 > screenH + 12) {
                    continue;
                }
                // 外側へ 2 の余白で白 1px、その外に黒 1px
                int wx = x1 - 2;
                int wy = y1 - 2;
                int ww = Math.max(1, (x2 - x1) + 4);
                int wh = Math.max(1, (y2 - y1) + 4);
                GuiCompat.outline(g, wx - 1, wy - 1, ww + 2, wh + 2, BLACK);
                GuiCompat.outline(g, wx, wy, ww, wh, WHITE);

                // 左上に 11×11 の青い面＋白い縁＋チェックの絵（矩形5つ）
                int bx = x1 - 7;
                int by = y1 - 7;
                GuiCompat.fill(g, bx, by, bx + BADGE_SIZE, by + BADGE_SIZE, BLUE);
                GuiCompat.outline(g, bx, by, BADGE_SIZE, BADGE_SIZE, WHITE);
                drawCheck(g, bx, by);
            }
        }
        if (pick.isDragging()) {
            int dx1 = (int) Math.round(Math.min(pick.pressX(), pick.currentX()));
            int dy1 = (int) Math.round(Math.min(pick.pressY(), pick.currentY()));
            int dx2 = (int) Math.round(Math.max(pick.pressX(), pick.currentX()));
            int dy2 = (int) Math.round(Math.max(pick.pressY(), pick.currentY()));
            GuiCompat.outline(g, dx1, dy1, Math.max(1, dx2 - dx1), Math.max(1, dy2 - dy1), WHITE);
        }
    }

    private static void drawCheck(Gfx g, int bx, int by) {
        int[][] dots = {{2, 5}, {3, 6}, {4, 5}, {5, 4}, {6, 3}};
        for (int[] d : dots) {
            GuiCompat.fill(g, bx + d[0], by + d[1], bx + d[0] + 2, by + d[1] + 2, WHITE);
        }
    }

    private static Rect memoBounds(Memo m, Font font, Projection proj, int guiScale, boolean textVisible) {
        if (m.kind() != MemoKind.TEXT) {
            return Rect.of(m.points());
        }
        MapPoint anchor = m.points().get(0);
        double worldPerGuiPx = proj.pixelsToWorld(1.0) * guiScale;
        if (!textVisible) {
            double half = HitTester.HIDDEN_TEXT_HIT_HALF_GUI * worldPerGuiPx;
            return new Rect(anchor.x() - half, anchor.z() - half, anchor.x() + half, anchor.z() + half);
        }
        String[] lines = MemoStyle.lines(m.text());
        int maxW = 0;
        for (String line : lines) {
            maxW = Math.max(maxW, font.width(line));
        }
        return TextBox.bounds(anchor.x(), anchor.z(), maxW, lines.length, font.lineHeight,
                m.textScale(), worldPerGuiPx);
    }
}
