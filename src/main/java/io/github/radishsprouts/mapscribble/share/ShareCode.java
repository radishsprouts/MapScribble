package io.github.radishsprouts.mapscribble.share;

import java.text.Normalizer;

/**
 * 共有コード（Crockford Base32 の 8 文字）の正規化・検査・表示整形を担う。Minecraft に依存しない。
 *
 * <p>入力では NFKC で全角英数・全角記号を半角へ直し、ハイフンと空白を除き、ASCII 小文字を大文字にし、
 * {@code O → 0}、{@code I / L → 1} に読み替える。表示は {@code K7QX-M2PD} のように 4 文字ずつハイフンで区切る。
 */
public final class ShareCode {
    /** Crockford Base32 の文字集合（I・L・O・U を除く 32 文字）。 */
    public static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    /** コードの長さ（区切りを除く文字数）。 */
    public static final int LENGTH = 8;

    private ShareCode() {
    }

    /**
     * 入力文字列を正規化し、8 文字の Crockford Base32 として正しければ返す。不正なら null。
     * NFKC 変換の後、ハイフン（半角・全角・ダッシュ類）と空白類を取り除く。
     */
    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC);
        StringBuilder sb = new StringBuilder(LENGTH);
        for (int i = 0; i < nfkc.length(); i++) {
            char c = nfkc.charAt(i);
            if (isIgnoredSeparator(c)) {
                continue;
            }
            char upper = (c >= 'a' && c <= 'z') ? (char) (c - ('a' - 'A')) : c;
            if (upper == 'O') {
                upper = '0';
            } else if (upper == 'I' || upper == 'L') {
                upper = '1';
            }
            if (ALPHABET.indexOf(upper) < 0) {
                return null;
            }
            sb.append(upper);
            if (sb.length() > LENGTH) {
                return null;
            }
        }
        return sb.length() == LENGTH ? sb.toString() : null;
    }

    /** すでに正規化済みの 8 文字 Crockford Base32 か。 */
    public static boolean isCanonical(String code) {
        if (code == null || code.length() != LENGTH) {
            return false;
        }
        for (int i = 0; i < LENGTH; i++) {
            if (ALPHABET.indexOf(code.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }

    /** 表示用の形（例: {@code K7QX-M2PD}）にする。不正な入力は null。 */
    public static String format(String raw) {
        String normalized = normalize(raw);
        if (normalized == null) {
            return null;
        }
        return normalized.substring(0, 4) + "-" + normalized.substring(4);
    }

    /** 入力時に無視するハイフン・空白類。 */
    private static boolean isIgnoredSeparator(char c) {
        return c == '-' || c == '\u2010' || c == '\u2011' || c == '\u2012'
                || c == '\u2013' || c == '\u2014' || c == '\u2212' || c == '\uFF0D'
                || Character.isWhitespace(c);
    }
}
