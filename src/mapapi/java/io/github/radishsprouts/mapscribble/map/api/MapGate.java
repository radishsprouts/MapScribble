package io.github.radishsprouts.mapscribble.map.api;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * 地図 MOD の形ごとに「連携を有効にするか」を判定して覚える（設計書 13.4.5）。
 *
 * <p>判定: {@link ModVersions} で版を読む（読めなければ入っていない）→ {@link VersionCompare} で
 * {@link MapShape} の範囲と比べる。範囲の外なら、その連携だけ無効にしてログに 1 行出す。
 * {@code MapMixinPlugin}（ゲームの起動より前）と main の両方が同じ結果を使う。
 */
public final class MapGate {
    private static final Map<MapShape, Boolean> RESULTS = new EnumMap<>(MapShape.class);
    /** Xaero's World Map の次元の Accessor（GuiMapDimensionAccessor）を当てたか。 */
    private static boolean xaeroWorldmapDimensionApplied;

    private MapGate() {
    }

    /** その形の連携を有効にしてよいか。形が無い構成・入っていない・範囲の外なら false。結果は覚える。 */
    public static synchronized boolean allowed(MapShape shape) {
        Boolean cached = RESULTS.get(shape);
        if (cached != null) {
            return cached;
        }
        boolean result = evaluate(shape);
        RESULTS.put(shape, result);
        return result;
    }

    private static boolean evaluate(MapShape shape) {
        if (!shape.existsInThisBuild()) {
            return false;
        }
        Optional<String> version = ModVersions.version(shape.modId());
        if (version.isEmpty()) {
            // 入っていない（または読めない）。異常ではないのでログは出さない
            return false;
        }
        String actual = version.get();
        if (VersionCompare.inRange(actual, shape.min(), shape.maxExclusive())) {
            return true;
        }
        MapLog.LOGGER.info("[MapScribble] {} {} は連携の対象外です（{}）", shape.displayName(), actual,
                describeRange(shape));
        return false;
    }

    private static String describeRange(MapShape shape) {
        String max = shape.maxExclusive();
        if (max == null) {
            return shape.min() + " 以上で連携します";
        }
        return shape.min() + " 以上 " + max + " 未満で連携します";
    }

    /**
     * Xaero's World Map の次元の Accessor を当ててよいか（版が {@code map_xwm_dim_min} 以上か。行が無い構成では常に真）。
     * 結果は {@link #xaeroWorldmapDimensionApplied()} が返す旗に覚える。
     */
    public static synchronized boolean shouldApplyXaeroWorldmapDimension() {
        boolean apply;
        if (MapModRanges.MAP_XWM_DIM_MIN == null) {
            apply = true;
        } else {
            Optional<String> version = ModVersions.version(MapShape.XAERO_WORLDMAP.modId());
            // 版が読めない時は true（フィールドが無ければ当たらないだけ。設計書 13.2.4）
            apply = version.isEmpty() || !VersionCompare.isParsable(version.get())
                    || VersionCompare.inRange(version.get(), MapModRanges.MAP_XWM_DIM_MIN, null);
        }
        xaeroWorldmapDimensionApplied = apply;
        return apply;
    }

    /** 次元の Accessor を当てたか。View の {@code dimension()} はこれが真の時だけキャストする。 */
    public static synchronized boolean xaeroWorldmapDimensionApplied() {
        return xaeroWorldmapDimensionApplied;
    }
}
