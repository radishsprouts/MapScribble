package io.github.radishsprouts.mapscribble.map.ftb;

import io.github.radishsprouts.mapscribble.map.api.FtbLargeMapView;

/**
 * FTB Chunks 新しい形（2001.1.3 以降）の入口（隔離用。設計書 13.5）。main は {@code MapGate.allowed(FTB_CHUNKS)} が
 * 真の時だけ {@link #create()} を呼ぶ。戻りの型は mapapi の View。
 *
 * <p>雛形: View の実装は U8d が書く。それまでは null を返し、main は今の adapter のまま動く。
 */
public final class FtbChunksEntry {
    private FtbChunksEntry() {
    }

    public static FtbLargeMapView create() {
        return null;
    }
}
