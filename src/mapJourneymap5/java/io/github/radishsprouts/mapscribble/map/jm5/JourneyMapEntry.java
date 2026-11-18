package io.github.radishsprouts.mapscribble.map.jm5;

import io.github.radishsprouts.mapscribble.map.api.JourneyMapView;

/**
 * JourneyMap 5 の形の入口（隔離用。設計書 13.5）。main は {@code MapGate.allowed(JOURNEYMAP5)} が真の時だけ
 * {@link #create()} を呼ぶ。戻りの型は mapapi の View。
 *
 * <p>雛形: View の実装は U8a が書く。それまでは null を返し、main は今の adapter のまま動く。
 */
public final class JourneyMapEntry {
    private JourneyMapEntry() {
    }

    public static JourneyMapView create() {
        return null;
    }
}
