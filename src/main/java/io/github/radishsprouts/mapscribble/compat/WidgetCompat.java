package io.github.radishsprouts.mapscribble.compat;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

//? if >=1.20 {
import net.minecraft.client.gui.components.Tooltip;
//?} else {
/*import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
*///?}

/**
 * ボタン・tooltip・部品の位置で版ごとに違う API を吸収する窓口（設計書 13.7）。
 * 描画の窓口は {@link GuiCompat}、部品の基底は {@link WidgetBase}。
 */
public final class WidgetCompat {
    private WidgetCompat() {
    }

    //? if <1.20 {
    /*// tooltip の文言。画面を閉じたボタンを掴み続けないよう、ボタンを弱い参照で持つ
    private static final Map<Button, Component> TOOLTIPS = new WeakHashMap<>();

    // tooltip の最大の幅。Tooltip.create と同じ
    private static final int TOOLTIP_WIDTH = 170;
    *///?}

    /** ボタンを作る。 */
    public static Button button(int x, int y, int width, int height, Component message, Button.OnPress onPress) {
        //? if >=1.20 {
        return Button.builder(message, onPress).bounds(x, y, width, height).build();
        //?} else {
        /*return new Button(x, y, width, height, message, onPress, (button, pose, mouseX, mouseY) -> {
            Component text = TOOLTIPS.get(button);
            Screen screen = Minecraft.getInstance().screen;
            if (text != null && screen != null) {
                screen.renderTooltip(pose, Minecraft.getInstance().font.split(text, TOOLTIP_WIDTH), mouseX, mouseY);
            }
        });
        *///?}
    }

    /** ボタンの tooltip を付ける。null で消す。 */
    public static void setTooltip(Button button, Component text) {
        //? if >=1.20 {
        button.setTooltip(text == null ? null : Tooltip.create(text));
        //?} else {
        /*if (text == null) {
            TOOLTIPS.remove(button);
        } else {
            TOOLTIPS.put(button, text);
        }
        *///?}
    }

    /**
     * 画面のフォーカスを target へ移す（null で外す）。1.20 以降は {@code Screen.setFocused} が部品の印も更新する。
     * 1.19.2 以前は画面が覚えるだけで部品の印は変わらないので、前のフォーカスを外し、新しい部品の印を入れる
     * （{@code changeFocus} は印を反転するので、印の今の状態を見て呼ぶ）。
     */
    public static void focus(Screen screen, GuiEventListener target) {
        //? if >=1.20 {
        screen.setFocused(target);
        //?} else {
        /*screen.setFocused(target);
        clearStaleFocus(screen);
        if (target instanceof AbstractWidget next && !next.isFocused()) {
            next.changeFocus(true);
        }
        *///?}
    }

    /**
     * 画面がフォーカス先として覚えている部品以外と、隠れている部品から、フォーカスの印を外す。
     * 1.20 以降は画面が前の部品の印を外すので何もしない。1.19.2 以前は、クリックで別の部品へ移っても
     * 前の部品の印が残り、{@code changeFocus} は隠れている・押せない部品の印を変えないため、ここで外す。
     */
    public static void clearStaleFocus(Screen screen) {
        //? if <1.20 {
        /*GuiEventListener current = screen.getFocused();
        for (GuiEventListener child : screen.children()) {
            if (!(child instanceof AbstractWidget widget) || !widget.isFocused()
                    || (child == current && widget.visible)) {
                continue;
            }
            if (widget instanceof net.minecraft.client.gui.components.EditBox box) {
                box.setFocus(false);
                continue;
            }
            boolean active = widget.active;
            boolean visible = widget.visible;
            widget.active = true;
            widget.visible = true;
            widget.changeFocus(false);
            widget.active = active;
            widget.visible = visible;
        }
        *///?}
    }

    /** 部品の左上を動かす（1.20 以降は setX/setY、1.19.2 以前は公開フィールド）。 */
    public static void setPosition(AbstractWidget widget, int x, int y) {
        //? if >=1.20 {
        widget.setX(x);
        widget.setY(y);
        //?} else {
        /*widget.x = x;
        widget.y = y;
        *///?}
    }

    /** 部品の幅を変える（setWidth は 1.18.2 以降のすべての版にある）。 */
    public static void setWidth(AbstractWidget widget, int width) {
        widget.setWidth(width);
    }
}
