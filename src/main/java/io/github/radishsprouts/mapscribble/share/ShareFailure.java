package io.github.radishsprouts.mapscribble.share;

/**
 * 共有操作の失敗理由。画面の文言や再試行の判断はこの列挙で分ける。Minecraft に依存しない。
 */
public enum ShareFailure {
    /** 通信できない（接続失敗・タイムアウト・DNS 失敗など）。 */
    NETWORK,
    /** コードが無い（期限切れを含む）。 */
    NOT_FOUND,
    /** 大きすぎる（送信上限・受信上限・413）。 */
    TOO_LARGE,
    /** 回数の上限（429）。 */
    RATE_LIMITED,
    /** 形式が新しい・違う（400 unsupported_format・上限や値域の外）。 */
    UNSUPPORTED_FORMAT,
    /** トークンが違う（403・手元に削除トークンが無い）。 */
    FORBIDDEN,
    /** サーバーが使えない（503・5xx）。 */
    UNAVAILABLE,
    /** 設定で共有を切っている（shareEnabled = false）。 */
    DISABLED,
    /** 応答が壊れている（JSON 破損・必須項目欠落・想定外ステータス・リダイレクトなど）。 */
    INVALID_RESPONSE,
    /** 要求の入力が不正（400 bad_request・不正なコード・不正な接続先・空の書き出しなど）。 */
    BAD_REQUEST,
    /** 初回の書き出し同意が済んでいない。 */
    CONSENT_REQUIRED,
    /** 通信中に画面を閉じた・ワールドを抜けた・ディメンションや保存先が変わった。 */
    CONTEXT_CHANGED
}
