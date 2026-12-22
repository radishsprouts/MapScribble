package io.github.radishsprouts.mapscribble.share;

/**
 * 共有操作の失敗理由。画面の文言（設計書 4.7）や再試行の判断はこの列挙で分ける。Minecraft に依存しない。
 */
public enum ShareFailure {
    /** 通信できない（接続失敗・タイムアウト・DNS 失敗など）。 */
    NETWORK,
    /** コードが無い（期限切れを含む、404）。 */
    NOT_FOUND,
    /** 大きすぎる（送信上限・413・2,000件超過）。 */
    TOO_LARGE,
    /** 回数の上限（429）。 */
    RATE_LIMITED,
    /** 新しい MapScribble の形式・知らない種類のメモ。 */
    UNSUPPORTED_FORMAT,
    /** MapScribble で読めない形式（kind 不一致・format 欠落など）。 */
    INVALID_FORMAT,
    /** トークンが違う（403・手元に削除トークンが無い）。 */
    FORBIDDEN,
    /** サーバーが使えない（503・5xx・想定外ステータス）。 */
    UNAVAILABLE,
    /** 設定で共有を切っている（shareEnabled = false）。 */
    DISABLED,
    /** 応答が壊れている（JSON 破損・必須項目欠落・受信上限超・リダイレクトなど）。 */
    INVALID_RESPONSE,
    /** 要求の入力が不正（400 bad_request・不正なコード・不正な接続先・空の書き出しなど）。 */
    BAD_REQUEST,
    /** 初回の書き出し同意が済んでいない（送り先または文言番号が違う場合を含む）。 */
    CONSENT_REQUIRED,
    /** 通信中や下見後に画面を閉じた・ワールドを抜けた・ディメンションや保存先が変わった。 */
    CONTEXT_CHANGED,
    /** 台帳（shares.json）が壊れて読めないため書き出しを止めた。 */
    LEDGER_BROKEN,
    /** 取り込みを保存先へ書けなかった（何も足していない）。 */
    SAVE_FAILED,
    /** 元に戻す処理に失敗した（何も変えていない）。 */
    UNDO_FAILED
}
