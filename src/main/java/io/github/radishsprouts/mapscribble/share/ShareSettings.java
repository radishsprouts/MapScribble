package io.github.radishsprouts.mapscribble.share;

/**
 * 共有機能の設定値（{@code config/mapscribble-ui.json} に保存する）。Minecraft に依存しない。
 *
 * <p>同意は真偽値1つにせず、「同意した送り先」と「同意した文言の番号」の組で覚える。
 * どちらかが今と違えば、もう一度同意を求める。
 *
 * @param endpoint          共有サーバーの接続先（既定 {@value #DEFAULT_ENDPOINT}）
 * @param enabled           共有機能を使うか（false の時は一切通信しない）
 * @param consentedEndpoint 同意した送り先の正規化済み URL（未同意なら空文字）
 * @param consentVersion    同意した文言の番号（未同意なら 0。現行は {@value #CURRENT_CONSENT_VERSION}）
 */
public record ShareSettings(String endpoint, boolean enabled, String consentedEndpoint, int consentVersion) {
    /** 既定の共有サーバー接続先。 */
    public static final String DEFAULT_ENDPOINT = "https://mapscribble.kaiware.games";
    /** 現行の同意画面の文言番号（法務確認済みの文言を変える時に上げる）。 */
    public static final int CURRENT_CONSENT_VERSION = 1;

    public ShareSettings {
        String trimmed = normalizeEndpoint(endpoint);
        endpoint = trimmed.isEmpty() ? DEFAULT_ENDPOINT : trimmed;
        consentedEndpoint = normalizeEndpoint(consentedEndpoint);
        consentVersion = Math.max(0, consentVersion);
    }

    /** 既定の設定。 */
    public static ShareSettings defaults() {
        return new ShareSettings(DEFAULT_ENDPOINT, true, "", 0);
    }

    /** 今の設定の送り先が既定のサーバーか。 */
    public boolean isDefaultEndpoint() {
        return isDefaultEndpoint(endpoint);
    }

    /** 指定した送り先が既定のサーバーか。 */
    public static boolean isDefaultEndpoint(String targetEndpoint) {
        return DEFAULT_ENDPOINT.equals(normalizeEndpoint(targetEndpoint));
    }

    /** 今の送り先・今の文言番号で同意済みか。 */
    public boolean hasConsent() {
        return hasConsent(endpoint);
    }

    /** 指定した送り先・今の文言番号で同意済みか。 */
    public boolean hasConsent(String targetEndpoint) {
        String normalized = normalizeEndpoint(targetEndpoint);
        return !normalized.isEmpty()
                && normalized.equals(consentedEndpoint)
                && consentVersion == CURRENT_CONSENT_VERSION;
    }

    public ShareSettings withEndpoint(String newEndpoint) {
        return new ShareSettings(newEndpoint, enabled, consentedEndpoint, consentVersion);
    }

    public ShareSettings withEnabled(boolean newEnabled) {
        return new ShareSettings(endpoint, newEnabled, consentedEndpoint, consentVersion);
    }

    /** 指定した送り先と現行の文言番号で同意した状態にする。 */
    public ShareSettings withConsentFor(String targetEndpoint) {
        return withConsentFor(targetEndpoint, CURRENT_CONSENT_VERSION);
    }

    public ShareSettings withConsentFor(String targetEndpoint, int version) {
        return new ShareSettings(endpoint, enabled, normalizeEndpoint(targetEndpoint), Math.max(0, version));
    }

    /** 比較・保存用に前後の空白と末尾の {@code /} を除く。 */
    public static String normalizeEndpoint(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.strip();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }
}
