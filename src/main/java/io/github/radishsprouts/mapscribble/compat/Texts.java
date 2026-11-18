package io.github.radishsprouts.mapscribble.compat;

import net.minecraft.network.chat.MutableComponent;

/**
 * 文字（Component）を作る窓口。
 * 1.18.2 だけ Component.literal / translatable / empty が無く、TextComponent・TranslatableComponent を使うため、
 * 画面のコードから版の分岐を締め出す。
 */
public final class Texts {
    private Texts() {
    }

    /** 翻訳キーと引数から作る文字。 */
    public static MutableComponent tr(String key, Object... args) {
        //? if >=1.19 {
        return net.minecraft.network.chat.Component.translatable(key, args);
        //?} else {
        /*return new net.minecraft.network.chat.TranslatableComponent(key, args);
        *///?}
    }

    /** 翻訳せずそのまま出す文字。 */
    public static MutableComponent lit(String text) {
        //? if >=1.19 {
        return net.minecraft.network.chat.Component.literal(text);
        //?} else {
        /*return new net.minecraft.network.chat.TextComponent(text);
        *///?}
    }

    /** 空の文字。append で繋げて使える。 */
    public static MutableComponent empty() {
        return lit("");
    }
}
