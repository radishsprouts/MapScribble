package io.github.radishsprouts.mapscribble.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TextAreaModelTest {
    /** 1 文字 = 6px の等幅。 */
    private static TextAreaModel model(int wrapWidth, int viewportHeight) {
        TextAreaModel m = new TextAreaModel(s -> s.length() * 6);
        m.setWrapWidth(wrapWidth);
        m.setViewportHeight(viewportHeight);
        return m;
    }

    private static String lines(TextAreaModel m) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < m.lineCount(); i++) {
            if (i > 0) {
                sb.append('|');
            }
            sb.append(m.lineText(i));
        }
        return sb.toString();
    }

    // ---- 折り返しと改行 ----

    @Test
    void 幅に入る文は1行のまま() {
        TextAreaModel m = model(60, 56);
        m.setValue("0123456789");
        assertEquals("0123456789", lines(m));
    }

    @Test
    void 空白の直後で折り_空白は上の行に残る() {
        TextAreaModel m = model(60, 56);
        m.setValue("hello world foo bar");
        assertEquals("hello |world foo |bar", lines(m));
    }

    @Test
    void 空白が無ければ幅いっぱいの文字で折る() {
        TextAreaModel m = model(60, 56);
        m.setValue("abcdefghijklmnopqrstuvwxyz");
        assertEquals("abcdefghij|klmnopqrst|uvwxyz", lines(m));
    }

    @Test
    void 改行で必ず行を分け_末尾の改行の後に空の行ができる() {
        TextAreaModel m = model(600, 56);
        m.setValue("a\n\nb\n");
        assertEquals("a||b|", lines(m));
        assertEquals(4, m.lineCount());
    }

    @Test
    void 空の文字列は空の1行() {
        TextAreaModel m = model(60, 56);
        assertEquals(1, m.lineCount());
        assertEquals("", m.lineText(0));
    }

    // ---- 文字数の上限 ----

    @Test
    void 上限を超える分は入らず_入る分だけ入る() {
        TextAreaModel m = model(600, 56);
        m.setCharacterLimit(5);
        assertTrue(m.insert("abc"));
        assertTrue(m.insert("defg"));
        assertEquals("abcde", m.value());
        assertFalse(m.insert("x"));
        assertEquals("abcde", m.value());
    }

    @Test
    void 上限いっぱいでも選択があれば置き換えられる() {
        TextAreaModel m = model(600, 56);
        m.setCharacterLimit(5);
        m.setValue("abcde");
        m.moveLeft(true, false);
        m.moveLeft(true, false);
        assertTrue(m.insert("XYZ"));
        assertEquals("abcXY", m.value());
    }

    @Test
    void setValueは上限で切り_カーソルは末尾() {
        TextAreaModel m = model(600, 56);
        m.setCharacterLimit(4);
        m.setValue("abcdefg");
        assertEquals("abcd", m.value());
        assertEquals(4, m.cursor());
    }

    // ---- 選択 ----

    @Test
    void Shiftで選び_Shiftなしで選択が解ける() {
        TextAreaModel m = model(600, 56);
        m.setValue("abcdef");
        m.moveLeft(true, false);
        m.moveLeft(true, false);
        assertTrue(m.hasSelection());
        assertEquals("ef", m.selectedText());
        assertEquals(4, m.selectionStart());
        assertEquals(6, m.selectionEnd());
        m.moveLeft(false, false);
        assertFalse(m.hasSelection());
        assertEquals(4, m.cursor());
    }

    @Test
    void 全選択して文字を打つと全部置き換わる() {
        TextAreaModel m = model(600, 56);
        m.setValue("abc");
        m.selectAll();
        m.insert("Z");
        assertEquals("Z", m.value());
    }

    @Test
    void 切り取りは選択を返して消す() {
        TextAreaModel m = model(600, 56);
        m.setValue("abcdef");
        m.moveLeft(true, false);
        m.moveLeft(true, false);
        assertEquals("ef", m.cut());
        assertEquals("abcd", m.value());
    }

    @Test
    void 単語単位のBackspaceとDelete() {
        TextAreaModel m = model(600, 56);
        m.setValue("one two three");
        m.backspace(true);
        assertEquals("one two ", m.value());
        m.home(false, true);
        m.delete(true);
        assertEquals("two ", m.value());
    }

    // ---- カーソルの上下 ----

    @Test
    void 上下に動かすと同じ位置に近い列へ移り_目標の位置を覚える() {
        TextAreaModel m = model(600, 56);
        m.setValue("abcdef\nab\nabcdef");
        m.moveLeft(false, false);
        m.moveLeft(false, false); // 末尾の 2 つ前 = 4 列目
        m.moveUp(false);
        assertEquals("ab".length() + "abcdef\n".length(), m.cursor()); // 短い行の末尾
        m.moveUp(false);
        assertEquals(4, m.cursor()); // 4 列目へ戻る
        m.moveDown(false);
        m.moveDown(false);
        assertEquals(m.value().length() - 2, m.cursor());
    }

    @Test
    void 先頭の行で上はテキストの先頭_最後の行で下は末尾() {
        TextAreaModel m = model(600, 56);
        m.setValue("ab\ncd");
        m.moveUp(false);
        m.moveUp(false);
        assertEquals(0, m.cursor());
        m.moveDown(false);
        m.moveDown(false);
        assertEquals(5, m.cursor());
    }

    @Test
    void 折り返した行の末尾は最後の文字の前で_境目は下の行に属する() {
        TextAreaModel m = model(60, 56);
        m.setValue("hello world");
        // "hello " | "world"
        assertEquals(0, m.lineIndexOf(5));
        assertEquals(1, m.lineIndexOf(6));
        m.home(false, true);
        m.end(false, false);
        assertEquals(5, m.cursor());
        m.moveRight(false, false);
        assertEquals(1, m.lineAtCursor());
    }

    @Test
    void 点を指すと行と列が決まる() {
        TextAreaModel m = model(600, 56);
        m.setValue("abcd\nefgh");
        m.setCursorFromPoint(13, 10, false); // 2 行目の 2 文字目と 3 文字目の間(12) より右
        assertEquals(5 + 2, m.cursor());
        m.setCursorFromPoint(1000, 0, false);
        assertEquals(4, m.cursor());
    }

    // ---- スクロール ----

    @Test
    void 見える行数以下ならスクロールバーは出ず_超えると出る() {
        TextAreaModel m = model(600, 56); // 見える行数 5
        m.setValue("1\n2\n3\n4\n5");
        assertFalse(m.scrollbarVisible());
        assertEquals(0, m.maxScroll());
        m.setValue("1\n2\n3\n4\n5\n6");
        assertTrue(m.scrollbarVisible());
        assertEquals(6 * 9 + 8 - 56, m.maxScroll());
    }

    @Test
    void カーソルが見えない行へ動くとその行がちょうど見えるところまで動く() {
        TextAreaModel m = model(600, 56);
        m.setValue("1\n2\n3\n4\n5\n6\n7\n8");
        // 末尾（8 行目）にカーソル: 8*9 + 8 - 56 = 24 が最大
        assertEquals(24.0, m.scroll());
        m.home(false, true);
        assertEquals(0.0, m.scroll());
        m.moveDown(false);
        m.moveDown(false);
        m.moveDown(false);
        m.moveDown(false);
        m.moveDown(false); // 6 行目: 下端 54 > 見える下端 48 → 6
        assertEquals(6.0, m.scroll());
    }

    @Test
    void ホイールのスクロールは範囲に収まる() {
        TextAreaModel m = model(600, 56);
        m.setValue("1\n2\n3\n4\n5\n6\n7\n8");
        m.setScroll(0);
        m.scrollBy(4.5);
        assertEquals(4.5, m.scroll());
        m.scrollBy(1000);
        assertEquals(24.0, m.scroll());
        m.scrollBy(-1000);
        assertEquals(0.0, m.scroll());
    }

    @Test
    void つまみの高さと位置() {
        TextAreaModel m = model(600, 56);
        m.setValue("1\n2\n3\n4\n5\n6\n7\n8");
        // 内容の高さ = 8*9 + 4 = 76 → 56*56/76 = 41
        assertEquals(41, m.thumbHeight());
        m.setScroll(0);
        assertEquals(0, m.thumbTop());
        m.setScroll(24);
        assertEquals(24 * (56 - 41) / 24, m.thumbTop());
    }
}
