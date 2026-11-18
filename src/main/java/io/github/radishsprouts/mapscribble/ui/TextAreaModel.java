package io.github.radishsprouts.mapscribble.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * 複数行の入力欄の編集の状態と動き（設計書 13.8）。Minecraft に依存しない純粋なクラスで、文字の幅は外から渡す。
 *
 * <ul>
 *   <li>文字列、カーソルと選択の範囲（カーソル位置と起点）、折り返した行、カーソルの上下（目標の x を覚える）、
 *       スクロールの量、文字数の上限（{@link String#length()} で数える）を持つ</li>
 *   <li>行の決め方: Enter の改行（{@code \n}）で必ず行を分け、幅に入らない文は空白の直後で折り（空白が無ければ文字で折る）。
 *       折った空白は上の行の末尾に残る。改行の文字は行に含めない</li>
 *   <li>カーソルの行: 折り返しの境目の位置（上の行の終わり = 下の行の始まり）は下の行に属する。
 *       そのため折り返した行の末尾へ動かす時は、境目の1つ手前（最後の文字の前）にする</li>
 * </ul>
 */
public final class TextAreaModel {
    /** 行の高さ（{@code font.lineHeight}）。 */
    public static final int LINE_HEIGHT = 9;
    /** 枠の内側の余白（上下左右）。 */
    public static final int PADDING = 4;
    /** スクロールバーのつまみの最小の高さ。 */
    private static final int MIN_THUMB = 32;

    /**
     * 折り返した1行。{@code begin} と {@code end} は文字列の位置（{@code end} は含まない）。
     * {@code soft} は幅に入らず次の行へ折った行（次の行の始まりが {@code end} と同じ）。
     */
    public record Line(int begin, int end, boolean soft) {
    }

    private final ToIntFunction<String> width;
    private int wrapWidth = Integer.MAX_VALUE;
    private int limit;
    private String value = "";
    private int cursor;
    private int anchor;
    /** 上下に動かす時に覚えておく x（-1 は未設定）。 */
    private int goalX = -1;
    private int viewportHeight;
    private double scroll;
    private List<Line> lines = List.of(new Line(0, 0, false));

    /** {@code width} は文字列の描画の幅（GUI ピクセル）を返す関数（{@code font.width(String)}）。 */
    public TextAreaModel(ToIntFunction<String> width) {
        this.width = width;
    }

    // ---- 設定 ----

    /** 折り返しの幅（内側の幅。枠の幅 − 余白 2 つ分）。 */
    public void setWrapWidth(int wrapWidth) {
        this.wrapWidth = Math.max(1, wrapWidth);
        reflow();
        ensureCursorVisible();
    }

    /** 見える高さ（枠の高さ）。 */
    public void setViewportHeight(int viewportHeight) {
        this.viewportHeight = viewportHeight;
        setScroll(scroll);
    }

    /** 文字数の上限。0 以下で上限なし。今の文字列が長ければ切り詰める。 */
    public void setCharacterLimit(int limit) {
        this.limit = Math.max(0, limit);
        if (this.limit > 0 && value.length() > this.limit) {
            value = value.substring(0, this.limit);
            cursor = Math.min(cursor, value.length());
            anchor = Math.min(anchor, value.length());
            reflow();
            ensureCursorVisible();
        }
    }

    public int characterLimit() {
        return limit;
    }

    public boolean hasCharacterLimit() {
        return limit > 0;
    }

    /** 文字列を入れ替える。上限を超える分は切り、カーソルは末尾へ置く。 */
    public void setValue(String text) {
        String v = text == null ? "" : text;
        value = limit > 0 && v.length() > limit ? v.substring(0, limit) : v;
        cursor = value.length();
        anchor = cursor;
        goalX = -1;
        reflow();
        ensureCursorVisible();
    }

    // ---- 読み取り ----

    public String value() {
        return value;
    }

    public int cursor() {
        return cursor;
    }

    /** 選択の起点。選択が無い時はカーソルと同じ。 */
    public int anchor() {
        return anchor;
    }

    public boolean hasSelection() {
        return cursor != anchor;
    }

    public int selectionStart() {
        return Math.min(cursor, anchor);
    }

    public int selectionEnd() {
        return Math.max(cursor, anchor);
    }

    public String selectedText() {
        return value.substring(selectionStart(), selectionEnd());
    }

    public List<Line> lines() {
        return lines;
    }

    public int lineCount() {
        return lines.size();
    }

    public String lineText(int index) {
        Line l = lines.get(index);
        return value.substring(l.begin(), l.end());
    }

    /** 位置 {@code pos} が属する行の番号。折り返しの境目は下の行に属する。 */
    public int lineIndexOf(int pos) {
        int last = lines.size() - 1;
        for (int i = 0; i < last; i++) {
            Line l = lines.get(i);
            if (l.soft() ? pos < l.end() : pos <= l.end()) {
                return i;
            }
        }
        return last;
    }

    public int lineAtCursor() {
        return lineIndexOf(cursor);
    }

    /** 位置 {@code pos} の x（その行の左端から、文字の幅の合計）。 */
    public int xOf(int pos) {
        Line l = lines.get(lineIndexOf(pos));
        return width.applyAsInt(value.substring(l.begin(), pos));
    }

    // ---- 編集 ----

    /** 選択を置き換えて文字を入れる。上限を超える分は入れない。変わったら true。 */
    public boolean insert(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        int from = selectionStart();
        int to = selectionEnd();
        String ins = text;
        if (limit > 0) {
            int room = limit - (value.length() - (to - from));
            if (room <= 0) {
                return false;
            }
            if (ins.length() > room) {
                ins = ins.substring(0, room);
            }
        }
        replace(from, to, ins);
        return true;
    }

    /** Backspace。選択があれば選択を消す。{@code word} は単語単位。変わったら true。 */
    public boolean backspace(boolean word) {
        if (hasSelection()) {
            return deleteSelection();
        }
        if (cursor == 0) {
            return false;
        }
        replace(word ? wordLeft(cursor) : cursor - 1, cursor, "");
        return true;
    }

    /** Delete。選択があれば選択を消す。{@code word} は単語単位。変わったら true。 */
    public boolean delete(boolean word) {
        if (hasSelection()) {
            return deleteSelection();
        }
        if (cursor >= value.length()) {
            return false;
        }
        replace(cursor, word ? wordRight(cursor) : cursor + 1, "");
        return true;
    }

    /** 選択を消す。選択が無ければ何もしない。変わったら true。 */
    public boolean deleteSelection() {
        if (!hasSelection()) {
            return false;
        }
        replace(selectionStart(), selectionEnd(), "");
        return true;
    }

    /** 切り取り。選択した文字列を返し、選択を消す。選択が無ければ空の文字列。 */
    public String cut() {
        String s = selectedText();
        deleteSelection();
        return s;
    }

    private void replace(int from, int to, String text) {
        value = value.substring(0, from) + text + value.substring(to);
        cursor = from + text.length();
        anchor = cursor;
        goalX = -1;
        reflow();
        ensureCursorVisible();
    }

    // ---- カーソルの移動 ----

    public void moveLeft(boolean select, boolean word) {
        if (!select && hasSelection()) {
            moveTo(selectionStart(), false);
            return;
        }
        moveTo(word ? wordLeft(cursor) : Math.max(0, cursor - 1), select);
    }

    public void moveRight(boolean select, boolean word) {
        if (!select && hasSelection()) {
            moveTo(selectionEnd(), false);
            return;
        }
        moveTo(word ? wordRight(cursor) : Math.min(value.length(), cursor + 1), select);
    }

    public void moveUp(boolean select) {
        moveLines(-1, select);
    }

    public void moveDown(boolean select) {
        moveLines(1, select);
    }

    /** 行を {@code delta} 行ぶん上下へ動かす（PageUp / PageDown も使う）。端を越えたら文字列の先頭・末尾へ。 */
    public void moveLines(int delta, boolean select) {
        int from = lineAtCursor();
        int to = from + delta;
        if (to < 0) {
            moveTo(0, select);
            return;
        }
        if (to >= lines.size()) {
            moveTo(value.length(), select);
            return;
        }
        int gx = goalX < 0 ? xOf(cursor) : goalX;
        int target = indexAtX(to, gx);
        moveTo(target, select);
        goalX = gx;
    }

    /** 行頭へ。{@code whole} は文字列の先頭へ。 */
    public void home(boolean select, boolean whole) {
        moveTo(whole ? 0 : lines.get(lineAtCursor()).begin(), select);
    }

    /** 行末へ。{@code whole} は文字列の末尾へ。折り返した行の末尾は最後の文字の前。 */
    public void end(boolean select, boolean whole) {
        moveTo(whole ? value.length() : lineEndPosition(lineAtCursor()), select);
    }

    public void selectAll() {
        anchor = 0;
        cursor = value.length();
        goalX = -1;
        ensureCursorVisible();
    }

    /**
     * 画面上の点へカーソルを置く。{@code x} は文字の左端（枠の左 + 余白）から、{@code y} は文字の上端（枠の上 + 余白）から
     * の距離で、スクロールの量は含めない。
     */
    public void setCursorFromPoint(double x, double y, boolean select) {
        int li = (int) Math.floor((y + scroll) / LINE_HEIGHT);
        li = Math.max(0, Math.min(lines.size() - 1, li));
        moveTo(indexAtX(li, (int) Math.round(x)), select);
    }

    private void moveTo(int pos, boolean select) {
        cursor = pos;
        if (!select) {
            anchor = pos;
        }
        goalX = -1;
        ensureCursorVisible();
    }

    private int lineEndPosition(int lineIndex) {
        Line l = lines.get(lineIndex);
        return l.soft() ? l.end() - 1 : l.end();
    }

    /** 行 {@code lineIndex} の中で、左端から x に一番近い位置。 */
    private int indexAtX(int lineIndex, int x) {
        Line l = lines.get(lineIndex);
        int max = lineEndPosition(lineIndex);
        int prev = 0;
        for (int i = l.begin() + 1; i <= max; i++) {
            int w = width.applyAsInt(value.substring(l.begin(), i));
            if (x < (prev + w) / 2.0) {
                return i - 1;
            }
            prev = w;
        }
        return max;
    }

    private boolean isSpace(int index) {
        return Character.isWhitespace(value.charAt(index));
    }

    private int wordLeft(int pos) {
        int i = pos;
        while (i > 0 && isSpace(i - 1)) {
            i--;
        }
        while (i > 0 && !isSpace(i - 1)) {
            i--;
        }
        return i;
    }

    private int wordRight(int pos) {
        int i = pos;
        int len = value.length();
        while (i < len && !isSpace(i)) {
            i++;
        }
        while (i < len && isSpace(i)) {
            i++;
        }
        return i;
    }

    // ---- 折り返し ----

    private void reflow() {
        List<Line> out = new ArrayList<>();
        int len = value.length();
        int start = 0;
        while (true) {
            int nl = value.indexOf('\n', start);
            int paragraphEnd = nl >= 0 ? nl : len;
            wrapParagraph(start, paragraphEnd, out);
            if (nl < 0) {
                break;
            }
            start = nl + 1;
        }
        lines = List.copyOf(out);
    }

    private void wrapParagraph(int start, int end, List<Line> out) {
        if (start == end) {
            out.add(new Line(start, start, false));
            return;
        }
        int begin = start;
        while (begin < end) {
            int fit = fitEnd(begin, end);
            if (fit >= end) {
                out.add(new Line(begin, end, false));
                return;
            }
            // はみ出す最初の文字（fit）を含め、一番後ろの空白の直後で折る。空白が無ければ幅いっぱいの文字で折る
            int brk = fit;
            for (int i = fit; i > begin; i--) {
                if (isSpace(i)) {
                    brk = i + 1;
                    break;
                }
            }
            out.add(new Line(begin, brk, true));
            begin = brk;
        }
    }

    /** {@code begin} から始めて幅に入る最大の終わりの位置（少なくとも 1 文字）。 */
    private int fitEnd(int begin, int paragraphEnd) {
        int lo = begin + 1;
        int hi = paragraphEnd;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (width.applyAsInt(value.substring(begin, mid)) <= wrapWidth) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo;
    }

    // ---- スクロール ----

    public double scroll() {
        return scroll;
    }

    /** スクロールの最大（折り返した後の行の高さ + 上下の余白 − 見える高さ）。 */
    public int maxScroll() {
        return Math.max(0, lines.size() * LINE_HEIGHT + 2 * PADDING - viewportHeight);
    }

    public void setScroll(double amount) {
        scroll = Math.max(0, Math.min(maxScroll(), amount));
    }

    /** スクロールを {@code delta} ぶん動かす（正で下へ）。 */
    public void scrollBy(double delta) {
        setScroll(scroll + delta);
    }

    /** 見える行数（切り捨て）。 */
    public int visibleLineCount() {
        return Math.max(1, (viewportHeight - 2 * PADDING) / LINE_HEIGHT);
    }

    /** スクロールバーを出すか（行数が見える行数より多い時だけ）。 */
    public boolean scrollbarVisible() {
        return lines.size() > (viewportHeight - 2 * PADDING) / (double) LINE_HEIGHT;
    }

    /** スクロールバーのつまみの高さ。 */
    public int thumbHeight() {
        int content = lines.size() * LINE_HEIGHT + PADDING;
        int h = (int) ((float) (viewportHeight * viewportHeight) / (float) content);
        return Math.max(MIN_THUMB, Math.min(viewportHeight, h));
    }

    /** つまみの上端（欄の上端からの距離）。 */
    public int thumbTop() {
        int max = maxScroll();
        if (max <= 0) {
            return 0;
        }
        return Math.max(0, (int) scroll * (viewportHeight - thumbHeight()) / max);
    }

    /** カーソルの行が見える範囲から出ていたら、その行がちょうど見えるところまで動かす。 */
    private void ensureCursorVisible() {
        int line = lineAtCursor();
        double top = (double) line * LINE_HEIGHT;
        double bottom = top + LINE_HEIGHT;
        double visibleBottom = scroll + viewportHeight - 2 * PADDING;
        if (top < scroll) {
            setScroll(top);
        } else if (bottom > visibleBottom) {
            setScroll(bottom - (viewportHeight - 2 * PADDING));
        } else {
            setScroll(scroll);
        }
    }
}
