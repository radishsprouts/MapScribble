package io.github.radishsprouts.mapscribble.geom;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WindowScissorTest {
    @Test
    void GUI倍率1では座標がそのまま画素になり_y軸だけ下から数える() {
        // 高さ 480 の窓で GUI 座標 (10,20)-(110,70) → 左下原点では y = 480 - 70
        assertArrayEquals(new int[] {10, 410, 100, 50}, WindowScissor.toWindowPixels(10, 20, 110, 70, 1.0, 480));
    }

    @Test
    void GUI倍率2では全体が2倍になる() {
        assertArrayEquals(new int[] {20, 820, 200, 100}, WindowScissor.toWindowPixels(10, 20, 110, 70, 2.0, 960));
    }

    @Test
    void GUI倍率3では全体が3倍になる() {
        assertArrayEquals(new int[] {30, 1230, 300, 150}, WindowScissor.toWindowPixels(10, 20, 110, 70, 3.0, 1440));
    }

    @Test
    void 窓の高さが奇数でも下端が窓の下辺とずれない() {
        // 高さ 541・倍率 2: GUI の下端 270 は画素 540 で、窓の下辺（541）から 1 画素上
        int[] r = WindowScissor.toWindowPixels(0, 0, 100, 270, 2.0, 541);
        assertArrayEquals(new int[] {0, 1, 200, 540}, r);
        // 上端は画素 0、つまり左下原点では windowHeight 以下に収まる
        assertEquals(541, r[1] + r[3]);
    }

    @Test
    void 隣り合う矩形の境界で隙間も重なりも出ない() {
        // 倍率 1.5 のように端が丸めで動く場合でも、a の右端 = b の左端になる
        int[] a = WindowScissor.toWindowPixels(0, 0, 33, 10, 1.5, 100);
        int[] b = WindowScissor.toWindowPixels(33, 0, 66, 10, 1.5, 100);
        assertEquals(b[0], a[0] + a[2]);
    }

    @Test
    void 逆向きの矩形は幅も高さも0になり負にならない() {
        int[] r = WindowScissor.toWindowPixels(50, 50, 40, 40, 2.0, 400);
        assertEquals(0, r[2]);
        assertEquals(0, r[3]);
    }
}
