package io.github.radishsprouts.mapscribble.share;

import io.github.radishsprouts.mapscribble.geom.Rect;
import io.github.radishsprouts.mapscribble.model.Memo;
import io.github.radishsprouts.mapscribble.model.MemoKind;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 共有画面の文言キー変換・日付整形・範囲件数と内訳の計算を担う。Minecraft に依存しない。
 */
public final class ShareText {
    public static final String NOTICE_EXPORTED = "mapscribble.msg.share_exported";
    public static final String NOTICE_EXPORT_FAILED = "mapscribble.msg.share_export_failed";
    public static final String NOTICE_IMPORTED = "mapscribble.msg.share_imported";
    public static final String NOTICE_IMPORT_UNDONE = "mapscribble.msg.share_import_undone";

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** 書き出しの操作種別（失敗理由の文言を設計書 4.7 の表で分ける）。 */
    public enum Operation {
        EXPORT,
        IMPORT,
        DELETE
    }

    /** 種類別の件数内訳。 */
    public record KindCounts(int total, int regions, int lines, int texts) {
    }

    private ShareText() {
    }

    /**
     * 失敗理由と操作種別から、画面に出す翻訳キーを返す（設計書 4.7）。
     * {@link ShareFailure#CONTEXT_CHANGED} は画面に文言を出さないため null を返す。
     */
    public static String errorKey(Operation op, ShareFailure failure) {
        if (failure == null) {
            return "mapscribble.share.error.down";
        }
        return switch (failure) {
            case NETWORK -> "mapscribble.share.error.network";
            case NOT_FOUND -> op == Operation.IMPORT ? "mapscribble.share.error.not_found"
                    : (op == Operation.DELETE ? "mapscribble.share.deleted.gone" : "mapscribble.share.error.down");
            case TOO_LARGE -> op == Operation.IMPORT ? "mapscribble.share.error.reply_import"
                    : "mapscribble.share.error.too_large";
            case RATE_LIMITED -> "mapscribble.share.error.rate";
            case UNSUPPORTED_FORMAT -> op == Operation.IMPORT ? "mapscribble.share.error.newer"
                    : "mapscribble.share.error.rejected";
            case INVALID_FORMAT -> op == Operation.IMPORT ? "mapscribble.share.error.format"
                    : "mapscribble.share.error.rejected";
            case BAD_REQUEST -> op == Operation.IMPORT ? "mapscribble.share.error.syntax"
                    : (op == Operation.EXPORT ? "mapscribble.share.error.rejected" : "mapscribble.share.error.down");
            case FORBIDDEN -> op == Operation.DELETE ? "mapscribble.share.error.token"
                    : "mapscribble.share.error.down";
            case UNAVAILABLE -> "mapscribble.share.error.down";
            case DISABLED -> "mapscribble.share.error.off";
            case INVALID_RESPONSE -> op == Operation.EXPORT ? "mapscribble.share.error.reply_export"
                    : "mapscribble.share.error.reply_import";
            case LEDGER_BROKEN -> "mapscribble.share.error.ledger";
            case SAVE_FAILED -> "mapscribble.share.error.save";
            case UNDO_FAILED -> "mapscribble.share.error.undo";
            case CONTEXT_CHANGED -> null;
            case CONSENT_REQUIRED -> "mapscribble.share.error.down";
        };
    }

    /** バニラ3ディメンションなら翻訳キー、それ以外は null（呼び出し側で識別子をそのまま出す）。 */
    public static String dimensionTranslationKey(String dimensionId) {
        if (dimensionId == null) {
            return null;
        }
        return switch (dimensionId) {
            case "minecraft:overworld" -> "mapscribble.dimension.overworld";
            case "minecraft:the_nether" -> "mapscribble.dimension.the_nether";
            case "minecraft:the_end" -> "mapscribble.dimension.the_end";
            default -> null;
        };
    }

    /** UTC エポックミリ秒をローカル日付（{@code yyyy-MM-dd}）にする。 */
    public static String formatDate(long epochMs) {
        return formatDate(epochMs, ZoneId.systemDefault());
    }

    public static String formatDate(long epochMs, ZoneId zone) {
        return DATE_FORMAT.format(Instant.ofEpochMilli(epochMs).atZone(zone));
    }

    /** 整数を桁区切りなしの文字列にする（設計書 4.2・6章）。 */
    public static String count(int value) {
        return Integer.toString(value);
    }

    /** メモの種類別件数を数える（0件の種類も含める）。 */
    public static KindCounts countKinds(List<Memo> memos) {
        int regions = 0;
        int lines = 0;
        int texts = 0;
        if (memos != null) {
            for (Memo m : memos) {
                if (m.kind() == MemoKind.REGION) {
                    regions++;
                } else if (m.kind() == MemoKind.LINE) {
                    lines++;
                } else {
                    texts++;
                }
            }
        }
        return new KindCounts(regions + lines + texts, regions, lines, texts);
    }

    /** 外接矩形が visible に一部でも入るメモだけを抜き出す（3.7 の「見える分」と同じ判定）。 */
    public static List<Memo> filterVisible(List<Memo> memos, Rect visible) {
        if (memos == null || memos.isEmpty() || visible == null) {
            return List.of();
        }
        List<Memo> out = new ArrayList<>();
        for (Memo m : memos) {
            if (!m.points().isEmpty() && Rect.of(m.points()).intersects(visible)) {
                out.add(m);
            }
        }
        return out;
    }

    /** 選択済み UUID 集合に含まれるメモだけを抜き出す。 */
    public static List<Memo> filterPicked(List<Memo> memos, Set<UUID> picked) {
        if (memos == null || memos.isEmpty() || picked == null || picked.isEmpty()) {
            return List.of();
        }
        List<Memo> out = new ArrayList<>();
        for (Memo m : memos) {
            if (picked.contains(m.id())) {
                out.add(m);
            }
        }
        return out;
    }

    /** 範囲の最小・最大を整数へ丸めて整形する配列 [minX, maxX, minZ, maxZ]。 */
    public static long[] roundedArea(Rect bounds) {
        if (bounds == null) {
            return new long[] {0, 0, 0, 0};
        }
        return new long[] {
                Math.round(bounds.minX()),
                Math.round(bounds.maxX()),
                Math.round(bounds.minZ()),
                Math.round(bounds.maxZ())
        };
    }

    /** 共有画面のタブ。 */
    public enum Tab {
        EXPORT,
        IMPORT,
        CODES
    }

    /** 書き出す範囲。 */
    public enum ExportScope {
        VISIBLE,
        ALL,
        PICKED
    }
}
