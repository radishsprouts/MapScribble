package io.github.radishsprouts.mapscribble.map.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 設計書 13.4.5・13.4.6 (6) に書かれた、実在の版の文字列での比較。 */
class VersionCompareTest {
    private static void assertLess(String a, String b) {
        assertTrue(VersionCompare.compare(a, b) < 0, a + " < " + b);
        assertTrue(VersionCompare.compare(b, a) > 0, b + " > " + a);
    }

    private static void assertSame(String a, String b) {
        assertEquals(0, VersionCompare.compare(a, b), a + " == " + b);
        assertEquals(0, VersionCompare.compare(b, a), b + " == " + a);
    }

    @Test
    void 本体の版は数字で始まる最後の区切りから取る() {
        // 先頭の Minecraft の版（1.21 / 26.1 / 1.20.1）は本体の版にならない
        assertSame("1.21-6.0.0-beta.19", "6.0.0-beta.19");
        assertSame("26.1-6.0.0-beta.65", "6.0.0-beta.65");
        assertSame("1.20.1-6.0.0-beta.1", "6.0.0-beta.1");
        assertSame("26.3-6.0.10", "6.0.10");
        assertSame("1902.4.7-build.420", "1902.4.7");
        assertSame("1802.3.5-build.128", "1802.3.5");
        assertSame("26.1.2.11", "26.1.2.11");
        assertSame("25.0.0", "25.0.0");
        assertSame("5.10.0", "5.10.0");
        assertSame("5.9.0beta2", "5.9.0-beta.2");
    }

    @Test
    void build_の数は比べない() {
        assertSame("1802.3.5-build.128", "1802.3.5-build.362");
        assertLess("1802.3.5-build.128", "1802.3.8-build.161");
    }

    @Test
    void 数字の段は左から数として比べ足りない段は0とする() {
        assertLess("1.9.0", "1.10.0");
        assertSame("1.30", "1.30.0");
        assertLess("1.37.0", "1.40.14");
        assertLess("24.6.1", "25.2.10");
        assertLess("25.2.10", "25.3.2");
        assertLess("2001.1.2", "2001.1.3");
        assertLess("26.1.2.1", "26.1.2.11");
    }

    @Test
    void 先行版は正式版より小さい() {
        assertLess("5.9.0beta2", "5.9.0");
        assertLess("1.21-6.0.0-beta.19", "6.0.0");
        assertLess("6.0.0-alpha.3", "6.0.0-beta.1");
        assertLess("6.0.0-beta.9", "6.0.0-pre.1");
        assertLess("6.0.0-pre.2", "6.0.0-rc.1");
        assertLess("6.0.0-rc.1", "6.0.0");
        assertLess("6.0.0-beta.9", "6.0.0-beta.10");
    }

    @Test
    void 先行版の数が同じ種類の中で比べられる() {
        assertLess("5.9.0beta2", "5.9.0beta10");
        assertLess("1.20.1-6.0.0-beta.1", "6.0.0-beta.46");
        assertLess("6.0.0-beta.45", "6.0.0-beta.46");
        assertLess("1.21-6.0.0-beta.19", "26.1-6.0.0-beta.65");
    }

    @Test
    void 実在の版の並び_JourneyMap5() {
        assertLess("5.8.4", "5.9.0beta2");
        assertTrue(VersionCompare.compare("5.9.0beta2", "5.8.4") > 0);
        assertLess("5.9.0beta2", "5.9.0");
        assertLess("5.9.0", "5.9.8");
        assertLess("5.9.8", "5.10.3");
    }

    @Test
    void 範囲の判定_下限以上_上端未満() {
        // 1.20.1 の JourneyMap 5: 5.9.8 以上、1.20.1-6.0.0-beta.1 未満
        assertTrue(VersionCompare.inRange("5.10.3", "5.9.8", "1.20.1-6.0.0-beta.1"));
        assertTrue(VersionCompare.inRange("5.9.8", "5.9.8", "1.20.1-6.0.0-beta.1"));
        assertFalse(VersionCompare.inRange("5.9.7", "5.9.8", "1.20.1-6.0.0-beta.1"));
        assertFalse(VersionCompare.inRange("1.20.1-6.0.0-beta.1", "5.9.8", "1.20.1-6.0.0-beta.1"));
        assertFalse(VersionCompare.inRange("1.20.1-6.0.7", "5.9.8", "1.20.1-6.0.0-beta.1"));
        // 上端が無ければ上限なし
        assertTrue(VersionCompare.inRange("26.6.2", "25.3.2", null));
        assertFalse(VersionCompare.inRange("24.5.1", "24.6.1", null));
        // 1.19.2 Fabric の JourneyMap 5: 5.9.0beta2 以上
        assertTrue(VersionCompare.inRange("5.9.0beta2", "5.9.0beta2", null));
        assertFalse(VersionCompare.inRange("5.8.4", "5.9.0beta2", null));
        // FTB の古い形: 2001.1.2 以上 2001.1.3 未満
        assertTrue(VersionCompare.inRange("2001.1.2", "2001.1.2", "2001.1.3"));
        assertFalse(VersionCompare.inRange("2001.1.3", "2001.1.2", "2001.1.3"));
        assertTrue(VersionCompare.inRange("1802.3.5-build.128", "1802.3.5-build.128", null));
    }

    @Test
    void 読めない版は範囲の外() {
        assertFalse(VersionCompare.inRange(null, "1.0", null));
        assertFalse(VersionCompare.inRange("", "1.0", null));
        assertFalse(VersionCompare.inRange("unknown", "1.0", null));
        assertFalse(VersionCompare.isParsable("beta"));
        assertThrows(IllegalArgumentException.class, () -> VersionCompare.compare("beta", "1.0"));
        assertThrows(IllegalArgumentException.class, () -> VersionCompare.compare("1.0", null));
    }
}
