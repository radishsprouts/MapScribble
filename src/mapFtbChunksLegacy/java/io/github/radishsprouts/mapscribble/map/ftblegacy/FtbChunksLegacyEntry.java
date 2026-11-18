package io.github.radishsprouts.mapscribble.map.ftblegacy;

import io.github.radishsprouts.mapscribble.map.api.FtbLargeMapView;

/**
 * FTB Chunks 古い形（〜2001.1.2）の入口（隔離用。設計書 13.5）。main は {@code MapGate.allowed(FTB_CHUNKS_LEGACY)} が
 * 真の時だけ {@link #create()} を呼ぶ。戻りの型は mapapi の View なので、FTB Chunks のクラスは
 * View の実装（{@link FtbChunksLegacyView}）を使う時まで読み込まれない。
 */
public final class FtbChunksLegacyEntry {
    private FtbChunksLegacyEntry() {
    }

    public static FtbLargeMapView create() {
        return new FtbChunksLegacyView();
    }
}
