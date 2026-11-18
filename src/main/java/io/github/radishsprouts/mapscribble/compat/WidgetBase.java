package io.github.radishsprouts.mapscribble.compat;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} elif >=1.20 {
/*import net.minecraft.client.gui.GuiGraphics;
*///?} else {
/*import com.mojang.blaze3d.vertex.PoseStack;
*///?}

/**
 * 画面の部品（{@code AbstractWidget}）の基底。版で違う入口を、版に依らない形で子へ見せる（設計書 13.7）。
 *
 * <ul>
 *   <li>位置: 1.20 以降は {@code getX()/getY()}、1.19.2 以前は公開フィールド {@code x/y} → {@link #left()}・{@link #top()}</li>
 *   <li>描画: 26.1 以降は {@code extractWidgetRenderState}、1.20〜1.21.x は {@code renderWidget}、
 *       1.19.2 以前は {@code renderButton} → {@link #drawContents}</li>
 *   <li>読み上げ: 1.20 以降は {@code updateWidgetNarration}、1.19.2 以前は {@code updateNarration} → {@link #narrate}</li>
 *   <li>ホバー: 1.20 以降は {@code isHovered()}、1.19.2 以前は保護フィールド {@code isHovered} → {@link #hovered()}</li>
 *   <li>フォーカス: 1.20 以降は {@code setFocused(boolean)}、1.19.2 以前は {@code onFocusedChanged(boolean)}
 *       （1.19.2 以前の画面の {@code setFocused(GuiEventListener)} は部品の印を変えない）→ {@link #focusChanged}</li>
 * </ul>
 */
public abstract class WidgetBase extends AbstractWidget {
    protected WidgetBase(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    /** 部品の中身を描く。 */
    protected abstract void drawContents(Gfx g, int mouseX, int mouseY, float partialTick);

    /** 読み上げの内容を足す。既定はバニラのボタンと同じ。 */
    protected void narrate(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }

    /** フォーカスの印が変わった直後（真は入った時、偽は外れた時）。 */
    protected void focusChanged(boolean focused) {
    }

    /** 部品の左端（画面座標）。 */
    protected final int left() {
        //? if >=1.20 {
        return getX();
        //?} else {
        /*return x;
        *///?}
    }

    /** 部品の上端（画面座標）。 */
    protected final int top() {
        //? if >=1.20 {
        return getY();
        //?} else {
        /*return y;
        *///?}
    }

    /** マウスが載っているか（直前の描画で決まった値）。 */
    protected final boolean hovered() {
        //? if >=1.20 {
        return isHovered();
        //?} else {
        /*return isHovered;
        *///?}
    }

    //? if >=26.1 {
    @Override
    protected final void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        drawContents(Gfx.of(g), mouseX, mouseY, partialTick);
    }
    //?} elif >=1.20 {
    /*@Override
    protected final void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        drawContents(Gfx.of(g), mouseX, mouseY, partialTick);
    }
    *///?} else {
    /*@Override
    public final void renderButton(PoseStack g, int mouseX, int mouseY, float partialTick) {
        drawContents(Gfx.of(g), mouseX, mouseY, partialTick);
    }
    *///?}

    //? if >=1.20 {
    @Override
    protected final void updateWidgetNarration(NarrationElementOutput out) {
        narrate(out);
    }

    @Override
    public void setFocused(boolean focused) {
        boolean was = isFocused();
        super.setFocused(focused);
        if (focused != was) {
            focusChanged(focused);
        }
    }
    //?} else {
    /*@Override
    public final void updateNarration(NarrationElementOutput out) {
        narrate(out);
    }

    @Override
    protected void onFocusedChanged(boolean focused) {
        super.onFocusedChanged(focused);
        focusChanged(focused);
    }

    // 1.19.2 以前は、画面がクリックした部品へ setFocused(GuiEventListener) するだけで部品の印は変わらない。
    // 新しい版（setFocused(boolean) が呼ばれる）と同じく、クリックを受けたらフォーカスを入れる
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        if (handled && !isFocused()) {
            changeFocus(true);
        }
        return handled;
    }
    *///?}
}
