package io.github.radishsprouts.mapscribble.map;

import io.github.radishsprouts.mapscribble.geom.Projection;
import io.github.radishsprouts.mapscribble.map.api.MapLog;
import net.minecraft.client.gui.screens.Screen;

/**
 * 地図 MOD の adapter を包み、地図 MOD の内部が変わった時（名前の変更など）に連携だけを止める二段目の守り
 * （設計書 13.4 の 3）。{@link LinkageError}（{@code NoSuchMethodError}・{@code NoSuchFieldError}・
 * {@code AbstractMethodError}・{@code IncompatibleClassChangeError} 等）と {@link ClassCastException} を捕まえたら、
 * ログを 1 度だけ出して、以後その連携は「この画面は扱わない」として振る舞う。ゲームは止めない。
 */
public final class GuardedMapAdapter implements MapAdapter {
    private final MapAdapter delegate;
    private final String name;
    private volatile boolean disabled;

    public GuardedMapAdapter(MapAdapter delegate, String name) {
        this.delegate = delegate;
        this.name = name;
    }

    /** 連携を止めたか（試験・診断用）。 */
    public boolean isDisabled() {
        return disabled;
    }

    private void disable(Throwable cause) {
        if (!disabled) {
            disabled = true;
            MapLog.LOGGER.warn("[MapScribble] {} の連携を無効にしました（地図 MOD の内部が想定と違います）: {}", name, cause.toString());
        }
    }

    @Override
    public boolean handles(Screen screen) {
        if (disabled) {
            return false;
        }
        try {
            return delegate.handles(screen);
        } catch (LinkageError | ClassCastException e) {
            disable(e);
            return false;
        }
    }

    @Override
    public Projection currentProjection(Screen screen) {
        if (disabled) {
            return null;
        }
        try {
            return delegate.currentProjection(screen);
        } catch (LinkageError | ClassCastException e) {
            disable(e);
            return null;
        }
    }

    @Override
    public Object currentDimension(Screen screen) {
        if (disabled) {
            return null;
        }
        try {
            return delegate.currentDimension(screen);
        } catch (LinkageError | ClassCastException e) {
            disable(e);
            return null;
        }
    }

    @Override
    public void scroll(Screen screen, double deltaPx, double deltaPy) {
        if (disabled) {
            return;
        }
        try {
            delegate.scroll(screen, deltaPx, deltaPy);
        } catch (LinkageError | ClassCastException e) {
            disable(e);
        }
    }

    @Override
    public void suppressMapDrag(Screen screen) {
        if (disabled) {
            return;
        }
        try {
            delegate.suppressMapDrag(screen);
        } catch (LinkageError | ClassCastException e) {
            disable(e);
        }
    }

    @Override
    public String toggleButtonKey() {
        if (disabled) {
            return null;
        }
        try {
            return delegate.toggleButtonKey();
        } catch (LinkageError | ClassCastException e) {
            disable(e);
            return null;
        }
    }

    @Override
    public int toggleButtonX(Screen screen) {
        if (disabled) {
            return screen.width - 24;
        }
        try {
            return delegate.toggleButtonX(screen);
        } catch (LinkageError | ClassCastException e) {
            disable(e);
            return screen.width - 24;
        }
    }

    @Override
    public int toggleButtonY(Screen screen) {
        if (disabled) {
            return 6;
        }
        try {
            return delegate.toggleButtonY(screen);
        } catch (LinkageError | ClassCastException e) {
            disable(e);
            return 6;
        }
    }

    @Override
    public void onScreenInit(Screen screen) {
        if (disabled) {
            return;
        }
        try {
            delegate.onScreenInit(screen);
        } catch (LinkageError | ClassCastException e) {
            disable(e);
        }
    }

    @Override
    public void onScreenClose(Screen screen) {
        if (disabled) {
            return;
        }
        try {
            delegate.onScreenClose(screen);
        } catch (LinkageError | ClassCastException e) {
            disable(e);
        }
    }
}
