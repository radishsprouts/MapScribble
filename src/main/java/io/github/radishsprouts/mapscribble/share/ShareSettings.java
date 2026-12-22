package io.github.radishsprouts.mapscribble.share;

/**
 * 共有機能の設定値（{@code config/mapscribble-ui.json} に保存する）。Minecraft に依存しない。
 *
 * @param endpoint 共有サーバーの接続先（既定 {@value #DEFAULT_ENDPOINT}）
 * @param enabled  共有機能を使うか（false の時は一切通信しない）
 * @param consent  初回書き出し時の開示に同意済みか
 */
public record ShareSettings(String endpoint, boolean enabled, boolean consent) {
    /** 既定の共有サーバー接続先。 */
    public static final String DEFAULT_ENDPOINT = "https://mapscribble.kaiware.games";

    public ShareSettings {
        String trimmed = endpoint == null ? "" : endpoint.strip();
        endpoint = trimmed.isEmpty() ? DEFAULT_ENDPOINT : trimmed;
    }

    /** 既定の設定。 */
    public static ShareSettings defaults() {
        return new ShareSettings(DEFAULT_ENDPOINT, true, false);
    }

    public ShareSettings withEndpoint(String newEndpoint) {
        return new ShareSettings(newEndpoint, enabled, consent);
    }

    public ShareSettings withEnabled(boolean newEnabled) {
        return new ShareSettings(endpoint, newEnabled, consent);
    }

    public ShareSettings withConsent(boolean newConsent) {
        return new ShareSettings(endpoint, enabled, newConsent);
    }
}
