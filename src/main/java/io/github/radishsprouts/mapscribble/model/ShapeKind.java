package io.github.radishsprouts.mapscribble.model;

/**
 * 図形ツールで描いたメモの図形の種類（0.7.0）。
 *
 * <p>メモ自体は既存の {@link MemoKind}（四角・円は REGION、矢印・直線は LINE）と生成済みの点列で持ち、
 * この値は補助情報としてだけ保存する。旧バージョンは知らないフィールドとして無視するので、
 * 図形メモも通常の囲み・線として読める。
 */
public enum ShapeKind {
    /** 矢印。点列は [始点, 終点, 羽根1, 終点, 羽根2]。 */
    ARROW(MemoKind.LINE),
    /** 直線。点列は [始点, 終点]。 */
    LINE(MemoKind.LINE),
    /** 四角。点列は4隅。 */
    RECT(MemoKind.REGION),
    /** 円（ドラッグ矩形に内接する楕円）。点列は輪郭の近似多角形。 */
    CIRCLE(MemoKind.REGION);

    private final MemoKind memoKind;

    ShapeKind(MemoKind memoKind) {
        this.memoKind = memoKind;
    }

    /** この図形を保存する時のメモの種類。 */
    public MemoKind memoKind() {
        return memoKind;
    }

    /** 名前から読む。知らない名前・null は null（通常のメモとして扱う）。 */
    public static ShapeKind fromName(String name) {
        if (name == null) {
            return null;
        }
        for (ShapeKind kind : values()) {
            if (kind.name().equals(name)) {
                return kind;
            }
        }
        return null;
    }
}
