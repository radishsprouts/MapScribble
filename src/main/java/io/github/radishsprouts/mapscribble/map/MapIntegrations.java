package io.github.radishsprouts.mapscribble.map;

import io.github.radishsprouts.mapscribble.geom.MinimapSource;
import io.github.radishsprouts.mapscribble.map.api.FtbLargeMapView;
import io.github.radishsprouts.mapscribble.map.api.JourneyMapView;
import io.github.radishsprouts.mapscribble.map.api.MapGate;
import io.github.radishsprouts.mapscribble.map.api.MapShape;
import io.github.radishsprouts.mapscribble.map.api.XaeroMinimapView;
import io.github.radishsprouts.mapscribble.map.api.XaeroWorldMapView;
import io.github.radishsprouts.mapscribble.map.ftb.FtbChunksAdapter;
import io.github.radishsprouts.mapscribble.map.jm.JourneyMapLegacyAdapter;
import io.github.radishsprouts.mapscribble.map.xaero.XaeroMapAdapter;
import io.github.radishsprouts.mapscribble.map.xaero.XaeroMinimapSource;
import java.util.List;

/**
 * 地図 MOD の連携を作る唯一の窓口（設計書 13.5）。{@link ScreenMapHost} と {@link MinimapHudRenderer} は、
 * 地図 MOD の adapter・取得元を直接 new せず、ここから受け取る。
 *
 * <p>形ごとに {@link MapGate} で連携を有効にしてよいか判定し（範囲の外ならログに 1 行出る）、有効な形だけ
 * 形のソースセットの {@code *Entry.create()} から View を受け取る。地図 MOD の型は Entry の中に閉じていて、
 * ここから見えるのは mapapi の View だけ。
 *
 * <p>今は View の実装が未着手（U8a〜U8d）なので、Entry は null を返し、adapter・取得元は今のまま
 * （どの形も {@link GuardedMapAdapter} で包んで、地図 MOD の内部が変わった時は連携だけを止める）。
 * View が入った adapter から順に、受け取った View を使う形へ替える。
 */
public final class MapIntegrations {
    private static final List<MapAdapter> ADAPTERS;
    private static final MinimapSource MINIMAP_SOURCE = new XaeroMinimapSource();
    private static final XaeroWorldMapView XAERO_WORLDMAP_VIEW;
    private static final JourneyMapView JOURNEYMAP_VIEW;
    private static final FtbLargeMapView FTB_VIEW;
    private static final XaeroMinimapView XAERO_MINIMAP_VIEW;

    static {
        XaeroWorldMapView xwm = null;
        //? if map_xwm {
        if (MapGate.allowed(MapShape.XAERO_WORLDMAP)) {
            xwm = io.github.radishsprouts.mapscribble.map.xwm.XaeroWorldMapEntry.create();
        }
        //?}
        XAERO_WORLDMAP_VIEW = xwm;

        JourneyMapView jm = null;
        //? if map_jm5 {
        /*if (MapGate.allowed(MapShape.JOURNEYMAP5)) {
            jm = io.github.radishsprouts.mapscribble.map.jm5.JourneyMapEntry.create();
        }
        *///?}
        JOURNEYMAP_VIEW = jm;

        FtbLargeMapView ftb = null;
        //? if map_ftb {
        if (MapGate.allowed(MapShape.FTB_CHUNKS)) {
            ftb = io.github.radishsprouts.mapscribble.map.ftb.FtbChunksEntry.create();
        }
        //?}
        //? if map_ftb_legacy {
        /*if (ftb == null && MapGate.allowed(MapShape.FTB_CHUNKS_LEGACY)) {
            ftb = io.github.radishsprouts.mapscribble.map.ftblegacy.FtbChunksLegacyEntry.create();
        }
        *///?}
        FTB_VIEW = ftb;

        XaeroMinimapView xmm = null;
        //? if map_xmm {
        if (MapGate.allowed(MapShape.XAERO_MINIMAP)) {
            xmm = io.github.radishsprouts.mapscribble.map.xmm.XaeroMinimapEntry.create();
        }
        //?}
        //? if map_xmm_legacy {
        /*if (xmm == null && MapGate.allowed(MapShape.XAERO_MINIMAP_LEGACY)) {
            xmm = io.github.radishsprouts.mapscribble.map.xmmlegacy.XaeroMinimapLegacyEntry.create();
        }
        *///?}
        XAERO_MINIMAP_VIEW = xmm;

        // 並びは変えない（Xaero's World Map、FTB Chunks、JourneyMap 5）
        ADAPTERS = List.of(
                new GuardedMapAdapter(new XaeroMapAdapter(), "Xaero's World Map"),
                new GuardedMapAdapter(new FtbChunksAdapter(), "FTB Chunks"),
                new GuardedMapAdapter(new JourneyMapLegacyAdapter(), "JourneyMap"));
    }

    private MapIntegrations() {
    }

    /** 全画面マップの連携。先に {@link MapAdapter#handles} が真になったものが使われる。 */
    public static List<MapAdapter> adapters() {
        return ADAPTERS;
    }

    /** ミニマップの枠の幾何の取得元。 */
    public static MinimapSource minimapSource() {
        return MINIMAP_SOURCE;
    }

    /** Xaero's World Map の View。形が無い構成・範囲の外・実装が未着手の間は null。 */
    public static XaeroWorldMapView xaeroWorldMapView() {
        return XAERO_WORLDMAP_VIEW;
    }

    /** JourneyMap 5 の View。 */
    public static JourneyMapView journeyMapView() {
        return JOURNEYMAP_VIEW;
    }

    /** FTB Chunks の View（新しい形を先に、無ければ古い形）。 */
    public static FtbLargeMapView ftbView() {
        return FTB_VIEW;
    }

    /** Xaero's Minimap の View（新経路を先に、無ければ旧経路）。 */
    public static XaeroMinimapView xaeroMinimapView() {
        return XAERO_MINIMAP_VIEW;
    }
}
