package io.github.radishsprouts.mapscribble.map.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 地図 MOD の版の文字列を比べる純粋な関数（設計書 13.4.5）。
 *
 * <p>入力はローダーが返す jar の中の版の文字列（{@code 1.21-6.0.0-beta.19}、{@code 5.9.0beta2}、
 * {@code 1802.3.5-build.128} 等）。{@code -}・{@code +}・{@code _} で区切り、数字で始まる区切りのうち最後のものの
 * 先頭の「数字とドットの並び」を本体の版とする。先行版の印（alpha &lt; beta &lt; pre &lt; rc &lt; 正式版）は、
 * 本体の版を取った区切りの残りか、その直後の区切りから読む。{@code build.<数>} は比べない。
 */
public final class VersionCompare {
    private static final int RANK_RELEASE = 4;
    private static final String[] PRE_NAMES = {"alpha", "beta", "pre", "rc"};

    private VersionCompare() {
    }

    /** 解析した版。 */
    private record Parsed(List<Long> numbers, int rank, long preNumber) {
    }

    /**
     * 2 つの版を比べる。
     *
     * @return a が小さければ負、等しければ 0、大きければ正
     * @throws IllegalArgumentException どちらかの文字列から本体の版が取れない時
     */
    public static int compare(String a, String b) {
        Parsed pa = parse(a);
        Parsed pb = parse(b);
        if (pa == null) {
            throw new IllegalArgumentException("版を読めません: " + a);
        }
        if (pb == null) {
            throw new IllegalArgumentException("版を読めません: " + b);
        }
        int n = Math.max(pa.numbers().size(), pb.numbers().size());
        for (int i = 0; i < n; i++) {
            long x = i < pa.numbers().size() ? pa.numbers().get(i) : 0L;
            long y = i < pb.numbers().size() ? pb.numbers().get(i) : 0L;
            if (x != y) {
                return Long.compare(x, y);
            }
        }
        if (pa.rank() != pb.rank()) {
            return Integer.compare(pa.rank(), pb.rank());
        }
        return Long.compare(pa.preNumber(), pb.preNumber());
    }

    /** 版の文字列から本体の版が取れるか。 */
    public static boolean isParsable(String version) {
        return parse(version) != null;
    }

    /**
     * 版が範囲の中か。下限以上、上端があれば上端未満。
     *
     * @param min 下限（null なら下限なし）
     * @param maxExclusive 上端（null なら上端なし。この版は含まない）
     * @return 版か範囲の値が読めなければ false
     */
    public static boolean inRange(String version, String min, String maxExclusive) {
        if (!isParsable(version)) {
            return false;
        }
        if (min != null && (!isParsable(min) || compare(version, min) < 0)) {
            return false;
        }
        return maxExclusive == null || (isParsable(maxExclusive) && compare(version, maxExclusive) < 0);
    }

    private static Parsed parse(String version) {
        if (version == null || version.isEmpty()) {
            return null;
        }
        String[] segments = version.split("[-+_]");
        int bodyIndex = -1;
        for (int i = 0; i < segments.length; i++) {
            if (!segments[i].isEmpty() && isDigit(segments[i].charAt(0))) {
                bodyIndex = i;
            }
        }
        if (bodyIndex < 0) {
            return null;
        }
        String segment = segments[bodyIndex];
        int end = 0;
        while (end < segment.length() && (isDigit(segment.charAt(end)) || segment.charAt(end) == '.')) {
            end++;
        }
        String body = segment.substring(0, end);
        String rest = segment.substring(end);
        // 末尾のドットは本体の版に含めず、残りの側へ戻す（"6.0.0.beta" のような形）
        while (body.endsWith(".")) {
            body = body.substring(0, body.length() - 1);
            rest = "." + rest;
        }
        List<Long> numbers = new ArrayList<>();
        for (String part : body.split("\\.")) {
            if (part.isEmpty()) {
                continue;
            }
            try {
                numbers.add(Long.parseLong(part));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (numbers.isEmpty()) {
            return null;
        }
        // 先行版の印: 残りに無ければ、その直後の区切り
        String marker = rest.replaceFirst("^[.]+", "");
        if (marker.isEmpty() && bodyIndex + 1 < segments.length) {
            marker = segments[bodyIndex + 1];
        }
        String lower = marker.toLowerCase(Locale.ROOT);
        int rank = RANK_RELEASE;
        long preNumber = 0L;
        for (int i = 0; i < PRE_NAMES.length; i++) {
            if (lower.startsWith(PRE_NAMES[i])) {
                rank = i;
                preNumber = readNumber(lower.substring(PRE_NAMES[i].length()));
                break;
            }
        }
        return new Parsed(numbers, rank, preNumber);
    }

    /** "2"・".19" のように、最初の数字の並びを読む。無ければ 0。 */
    private static long readNumber(String s) {
        int i = 0;
        while (i < s.length() && !isDigit(s.charAt(i))) {
            i++;
        }
        int j = i;
        while (j < s.length() && isDigit(s.charAt(j))) {
            j++;
        }
        if (i == j) {
            return 0L;
        }
        try {
            return Long.parseLong(s.substring(i, j));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }
}
