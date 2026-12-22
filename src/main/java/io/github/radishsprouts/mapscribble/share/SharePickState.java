package io.github.radishsprouts.mapscribble.share;

import io.github.radishsprouts.mapscribble.geom.Rect;
import io.github.radishsprouts.mapscribble.model.Memo;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 地図上で共有するメモを選ぶ状態（設計書 4.3）。
 *
 * <p>選択の開始時に元の選択を控え、「やめる」／Esc で戻せるようにする。
 * ディメンションや使用中のメモ帳が変わった時・地図画面を閉じた時は {@link #discardAll()} で捨てる。
 * 消えたメモは {@link #prune(List)} で選択から外す。Minecraft に依存しない。
 */
public final class SharePickState {
    /** 選択したメモの ID（確定済み・または選択中の最新）。 */
    private final Set<UUID> picked = new LinkedHashSet<>();
    /** 選択モードに入る直前の控え（キャンセル時に戻す）。 */
    private final Set<UUID> backup = new LinkedHashSet<>();
    private boolean active;

    // ドラッグ範囲選択の状態
    private boolean pointerDown;
    private boolean dragging;
    private double pressX;
    private double pressY;
    private double currentX;
    private double currentY;

    public boolean isActive() {
        return active;
    }

    public Set<UUID> pickedIds() {
        return Collections.unmodifiableSet(picked);
    }

    public int count() {
        return picked.size();
    }

    public boolean isPicked(UUID id) {
        return id != null && picked.contains(id);
    }

    public boolean isDragging() {
        return active && dragging;
    }

    public double pressX() {
        return pressX;
    }

    public double pressY() {
        return pressY;
    }

    public double currentX() {
        return currentX;
    }

    public double currentY() {
        return currentY;
    }

    /** 選択モードに入る（今の選択を控える）。 */
    public void begin(List<Memo> currentMemos) {
        prune(currentMemos);
        backup.clear();
        backup.addAll(picked);
        resetPointer();
        active = true;
    }

    /** 選択を確定して終了する。 */
    public void finish() {
        backup.clear();
        resetPointer();
        active = false;
    }

    /** 開始前の選択に戻して終了する（Esc・やめる）。 */
    public void cancel() {
        picked.clear();
        picked.addAll(backup);
        backup.clear();
        resetPointer();
        active = false;
    }

    /** すべて外す（選択モード中のみ）。 */
    public void clearAll() {
        picked.clear();
    }

    /** 選択も選択モードもすべて捨てる（ディメンション・メモ帳変更・地図閉鎖・切断）。 */
    public void discardAll() {
        picked.clear();
        backup.clear();
        resetPointer();
        active = false;
    }

    /** 今のメモ一覧に無い ID を選択から外す。 */
    public void prune(List<Memo> currentMemos) {
        if (picked.isEmpty()) {
            return;
        }
        if (currentMemos == null || currentMemos.isEmpty()) {
            picked.clear();
            return;
        }
        Set<UUID> alive = new HashSet<>(currentMemos.size());
        for (Memo m : currentMemos) {
            alive.add(m.id());
        }
        picked.retainAll(alive);
    }

    /** 1 件のメモの選択を切り替える。 */
    public void toggle(UUID id) {
        if (id == null) {
            return;
        }
        if (!picked.remove(id)) {
            picked.add(id);
        }
    }

    /** ワールド座標のドラッグ枠に一部でも入ったメモを選択へ足す（外さない）。 */
    public int addInRect(List<Memo> memos, Rect worldRect) {
        if (memos == null || worldRect == null) {
            return 0;
        }
        int added = 0;
        for (Memo m : memos) {
            if (!m.points().isEmpty() && Rect.of(m.points()).intersects(worldRect) && picked.add(m.id())) {
                added++;
            }
        }
        return added;
    }

    /** 選択モード中の左ボタン押下（GUI 座標）。 */
    public void onPointerDown(double guiX, double guiY) {
        pointerDown = true;
        dragging = false;
        pressX = guiX;
        pressY = guiY;
        currentX = guiX;
        currentY = guiY;
    }

    /** ドラッグ更新（しきい値 4 画面ピクセル）。 */
    public void onPointerMove(double guiX, double guiY, int guiScale) {
        if (!pointerDown) {
            return;
        }
        currentX = guiX;
        currentY = guiY;
        double dx = (guiX - pressX) * Math.max(1, guiScale);
        double dy = (guiY - pressY) * Math.max(1, guiScale);
        if (dx * dx + dy * dy >= 16.0) {
            dragging = true;
        }
    }

    /** 押下を離した時。ドラッグしていたら true を返し、押下状態をリセットする。 */
    public boolean onPointerUp(double guiX, double guiY, int guiScale) {
        onPointerMove(guiX, guiY, guiScale);
        boolean wasDrag = pointerDown && dragging;
        resetPointer();
        return wasDrag;
    }

    public void resetPointer() {
        pointerDown = false;
        dragging = false;
    }
}
