package io.github.radishsprouts.mapscribble.share;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ShareCodeTest {
    @Test
    void 小文字と区切りと全角と紛らわしい文字を正規化する() {
        assertEquals("K7QXM2PD", ShareCode.normalize("k7qx-m2pd"));
        assertEquals("K7QXM2PD", ShareCode.normalize(" k7qx \t m2pd "));
        assertEquals("K7QXM2PD", ShareCode.normalize("Ｋ７ＱＸ－Ｍ２ＰＤ"));
        assertEquals("01123456", ShareCode.normalize("oil2-3456"));
        assertEquals("01123456", ShareCode.normalize("OIL2\uFF0D3456"));
    }

    @Test
    void 表示は4文字ずつハイフンで区切る() {
        assertEquals("K7QX-M2PD", ShareCode.format("k7qxm2pd"));
        assertEquals("0112-3456", ShareCode.format("oIl23456"));
        assertNull(ShareCode.format("SHORT"));
    }

    @Test
    void 長さと文字集合を外れたら弾く() {
        assertNull(ShareCode.normalize(null));
        assertNull(ShareCode.normalize(""));
        assertNull(ShareCode.normalize("K7QXM2P"));
        assertNull(ShareCode.normalize("K7QXM2PD9"));
        assertNull(ShareCode.normalize("K7QXU2PD"));
        assertNull(ShareCode.normalize("K7QX_2PD"));
    }

    @Test
    void 正規形の判定はハイフンや小文字を許さない() {
        assertTrue(ShareCode.isCanonical("K7QXM2PD"));
        assertFalse(ShareCode.isCanonical("K7QX-M2PD"));
        assertFalse(ShareCode.isCanonical("k7qxm2pd"));
        assertFalse(ShareCode.isCanonical("O1234567"));
        assertFalse(ShareCode.isCanonical("I1234567"));
        assertFalse(ShareCode.isCanonical("L1234567"));
    }
}
