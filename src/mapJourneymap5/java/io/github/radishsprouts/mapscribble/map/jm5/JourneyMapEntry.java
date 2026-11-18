package io.github.radishsprouts.mapscribble.map.jm5;

import io.github.radishsprouts.mapscribble.map.api.JourneyMapView;

/**
 * JourneyMap 5 の形の入口（隔離用。設計書 13.5）。main は {@code MapGate.allowed(JOURNEYMAP5)} が真の時だけ
 * {@link #create()} を呼ぶので、地図 MOD が入っていない時にこの形のクラスは読み込まれない。
 * 戻りの型は mapapi の View なので、main は地図 MOD の型に触れない。
 *
 * <p>View の実装は {@link JourneyMapViewImpl}（{@code FullscreenAccessor} と公開メンバーを型付きで呼ぶ）。
 */
public final class JourneyMapEntry {
    private JourneyMapEntry() {
    }

    public static JourneyMapView create() {
        return new JourneyMapViewImpl();
    }
}
