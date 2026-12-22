package io.github.radishsprouts.mapscribble.draw;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * 取り消し・やり直しの履歴。上限を超えたら古いものから捨てる（メモリを増やし続けないため）。
 * 履歴に積むのは「どう変えたか」だけで、適用は呼び出し側が行う。
 */
public final class UndoHistory<T> {
    /** 複数件の追加を 1 つの操作としてまとめる履歴要素。 */
    public record BatchAdd<E>(List<E> items) {
        public BatchAdd {
            items = List.copyOf(items);
        }
    }

    /** 上限。 */
    public static final int LIMIT = 100;

    private final int limit;
    private final Deque<T> undo = new ArrayDeque<>();
    private final Deque<T> redo = new ArrayDeque<>();

    public UndoHistory() {
        this(LIMIT);
    }

    public UndoHistory(int limit) {
        this.limit = limit;
    }

    /** 新しい操作を積む。やり直しの履歴は捨てる。 */
    public void push(T edit) {
        redo.clear();
        pushUndo(edit);
    }

    /** 取り消す操作を取り出す（やり直しの履歴へ移す）。無ければ null。 */
    public T popUndo() {
        T edit = undo.pollLast();
        if (edit != null) {
            redo.addLast(edit);
        }
        return edit;
    }

    /** やり直す操作を取り出す（取り消しの履歴へ戻す）。無ければ null。 */
    public T popRedo() {
        T edit = redo.pollLast();
        if (edit != null) {
            pushUndo(edit);
        }
        return edit;
    }

    /** {@link #popUndo()} を取り消す（適用に失敗した時）。やり直しの履歴から外し、取り消しの履歴の末尾へ戻す。 */
    public void restoreUndo(T edit) {
        redo.removeLastOccurrence(edit);
        pushUndo(edit);
    }

    /** {@link #popRedo()} を取り消す（適用に失敗した時）。取り消しの履歴から外し、やり直しの履歴の末尾へ戻す。 */
    public void restoreRedo(T edit) {
        undo.removeLastOccurrence(edit);
        redo.addLast(edit);
    }

    private void pushUndo(T edit) {
        undo.addLast(edit);
        while (undo.size() > limit) {
            undo.removeFirst();
        }
    }

    /** 次に取り消す操作を、取り出さずに見る。無ければ null。 */
    public T peekUndo() {
        return undo.peekLast();
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    public int undoSize() {
        return undo.size();
    }

    public int redoSize() {
        return redo.size();
    }

    /** ディメンションの切り替わり等で履歴を捨てる。 */
    public void clear() {
        undo.clear();
        redo.clear();
    }
}
