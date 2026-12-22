package io.github.radishsprouts.mapscribble.share;

/**
 * 共有操作の結果。成功時は {@link #value()}、失敗時は {@link #failure()} と {@link #detail()} を持つ。
 * {@link #detail()} には deleteToken などの秘密を含めない。Minecraft に依存しない。
 */
public record ShareResult<T>(boolean ok, T value, ShareFailure failure, String detail) {
    public static <T> ShareResult<T> success(T value) {
        return new ShareResult<>(true, value, null, "");
    }

    public static <T> ShareResult<T> error(ShareFailure failure) {
        return new ShareResult<>(false, null, failure, "");
    }

    public static <T> ShareResult<T> error(ShareFailure failure, String detail) {
        return new ShareResult<>(false, null, failure, detail == null ? "" : detail);
    }

    /** 別の型へ失敗だけを引き継ぐ。 */
    public <U> ShareResult<U> propagateFailure() {
        return error(failure, detail);
    }
}
