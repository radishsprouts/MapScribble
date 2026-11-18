package io.github.radishsprouts.mapscribble.map.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 地図 MOD の連携が使うログの受け口。{@code MapScribble.LOGGER} と同じ名前の slf4j のロガーを持つ（mapapi は main に依存しない）。 */
public final class MapLog {
    public static final Logger LOGGER = LoggerFactory.getLogger("mapscribble");

    private MapLog() {
    }
}
