package io.github.radishsprouts.mapscribble.geom;

/**
 * GUI 座標の矩形を、OpenGL の scissor が受け取る「ウィンドウ（フレームバッファ）の画素・左下原点」へ換算する純粋な関数。
 *
 * <p>1.18.2 には {@code GuiComponent.enableScissor}（GUI 座標を受け取り、内部で倍率を掛ける）が無く、
 * {@code RenderSystem.enableScissor(x, y, width, height)}（画素・左下原点）を直接呼ぶ必要がある。その換算だけをここに置く。
 * Minecraft の型に触れないので、単体試験で GUI 倍率ごとに確かめられる。
 *
 * <p>左右・上下の端を別々に丸めてから幅・高さを引く。幅を {@code (maxX - minX) * scale} で丸めると、
 * 隣り合う矩形の境界で 1 画素の隙間や重なりが出るため。
 */
public final class WindowScissor {
    private WindowScissor() {
    }

    /**
     * @param minX 左端（GUI 座標）
     * @param minY 上端（GUI 座標。下向きが正）
     * @param maxX 右端（GUI 座標）
     * @param maxY 下端（GUI 座標）
     * @param guiScale GUI 倍率（{@code Window.getGuiScale()}）
     * @param windowHeight ウィンドウの高さ（画素。{@code Window.getHeight()}）
     * @return {x, y, 幅, 高さ}（画素・左下原点）。幅・高さは 0 未満にならない
     */
    public static int[] toWindowPixels(int minX, int minY, int maxX, int maxY, double guiScale, int windowHeight) {
        long left = Math.round(minX * guiScale);
        long right = Math.round(maxX * guiScale);
        long top = Math.round(minY * guiScale);
        long bottom = Math.round(maxY * guiScale);
        int w = (int) Math.max(0, right - left);
        int h = (int) Math.max(0, bottom - top);
        int y = (int) (windowHeight - bottom);
        return new int[] {(int) left, y, w, h};
    }
}
