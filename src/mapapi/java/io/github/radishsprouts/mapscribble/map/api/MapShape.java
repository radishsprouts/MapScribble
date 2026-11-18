package io.github.radishsprouts.mapscribble.map.api;

/**
 * 地図 MOD の「形」（設計書 13.5）。形ごとに、MOD の ID と連携を有効にする版の範囲を持つ。
 * 範囲の値は {@link MapModRanges}（ビルドが versions/&lt;構成&gt;/gradle.properties から生成）から取る。
 * その構成に行が無い形は {@link #existsInThisBuild()} が false になる。
 */
public enum MapShape {
    JOURNEYMAP5("JourneyMap 5") {
        @Override
        public String modId() {
            return MapModRanges.MAP_JM5_MODID != null ? MapModRanges.MAP_JM5_MODID : "journeymap";
        }

        @Override
        public boolean existsInThisBuild() {
            return MapModRanges.MAP_JM5_COMPILE != null;
        }

        @Override
        public String min() {
            return MapModRanges.MAP_JM5_MIN;
        }

        @Override
        public String maxExclusive() {
            return MapModRanges.MAP_JM5_MAX;
        }
    },
    XAERO_WORLDMAP("Xaero's World Map") {
        @Override
        public String modId() {
            return "xaeroworldmap";
        }

        @Override
        public boolean existsInThisBuild() {
            return MapModRanges.MAP_XWM_COMPILE != null;
        }

        @Override
        public String min() {
            return MapModRanges.MAP_XWM_MIN;
        }

        @Override
        public String maxExclusive() {
            return null;
        }
    },
    XAERO_MINIMAP("Xaero's Minimap") {
        @Override
        public String modId() {
            return "xaerominimap";
        }

        @Override
        public boolean existsInThisBuild() {
            return MapModRanges.MAP_XMM_COMPILE != null;
        }

        @Override
        public String min() {
            return MapModRanges.MAP_XMM_MIN;
        }

        @Override
        public String maxExclusive() {
            return null;
        }
    },
    XAERO_MINIMAP_LEGACY("Xaero's Minimap") {
        @Override
        public String modId() {
            return "xaerominimap";
        }

        @Override
        public boolean existsInThisBuild() {
            return MapModRanges.MAP_XMM_LEGACY_COMPILE != null;
        }

        @Override
        public String min() {
            return MapModRanges.MAP_XMM_LEGACY_MIN;
        }

        /** 旧経路の上端は新経路の下限（同じ構成に新経路が無ければ上端なし）。 */
        @Override
        public String maxExclusive() {
            return MapModRanges.MAP_XMM_COMPILE != null ? MapModRanges.MAP_XMM_MIN : null;
        }
    },
    FTB_CHUNKS("FTB Chunks") {
        @Override
        public String modId() {
            return "ftbchunks";
        }

        @Override
        public boolean existsInThisBuild() {
            return MapModRanges.MAP_FTB_COMPILE != null;
        }

        @Override
        public String min() {
            return MapModRanges.MAP_FTB_MIN;
        }

        @Override
        public String maxExclusive() {
            return null;
        }
    },
    FTB_CHUNKS_LEGACY("FTB Chunks") {
        @Override
        public String modId() {
            return "ftbchunks";
        }

        @Override
        public boolean existsInThisBuild() {
            return MapModRanges.MAP_FTB_LEGACY_COMPILE != null;
        }

        @Override
        public String min() {
            return MapModRanges.MAP_FTB_LEGACY_MIN;
        }

        /** 古い形の上端は新しい形の下限（同じ構成に新しい形が無ければ上端なし）。 */
        @Override
        public String maxExclusive() {
            return MapModRanges.MAP_FTB_COMPILE != null ? MapModRanges.MAP_FTB_MIN : null;
        }
    };

    private final String displayName;

    MapShape(String displayName) {
        this.displayName = displayName;
    }

    /** ログに出す地図 MOD の名前。 */
    public String displayName() {
        return displayName;
    }

    /** {@link ModVersions} が引く MOD の ID（設計書 13.4.6 (5)）。 */
    public abstract String modId();

    /** この構成のビルドにこの形が含まれるか（versions/&lt;構成&gt;/gradle.properties に *_compile の行があるか）。 */
    public abstract boolean existsInThisBuild();

    /** 連携を有効にする下限（この版以上）。 */
    public abstract String min();

    /** 上端（この版未満）。無ければ null。 */
    public abstract String maxExclusive();
}
