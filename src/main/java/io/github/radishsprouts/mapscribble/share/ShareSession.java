package io.github.radishsprouts.mapscribble.share;

import io.github.radishsprouts.mapscribble.MapScribble;
import io.github.radishsprouts.mapscribble.compat.ScreenCompat;
import io.github.radishsprouts.mapscribble.draw.DrawingController;
import io.github.radishsprouts.mapscribble.draw.DrawingState;
import io.github.radishsprouts.mapscribble.draw.ScribbleSession;
import io.github.radishsprouts.mapscribble.map.api.ModVersions;
import io.github.radishsprouts.mapscribble.store.MemoRepository;
import io.github.radishsprouts.mapscribble.store.StoreSession;
import io.github.radishsprouts.mapscribble.ui.NoticeTimer;
import io.github.radishsprouts.mapscribble.ui.UiPrefs;
import java.nio.file.Path;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;

/**
 * ゲーム実行時の {@link ShareCoordinator} と {@link SharePickState} を組み立てて返す窓口。
 * 実際に呼ばれた時に初めて生成し、起動時の通信・ポーリングは行わない。
 */
public final class ShareSession {
    private static final Executor MAIN_THREAD = command -> Minecraft.getInstance().execute(command);
    private static final SharePickState PICK_STATE = new SharePickState();
    private static final ShareUiState UI_STATE = new ShareUiState();
    private static ExecutorService ioExecutor;
    private static ShareCoordinator coordinator;

    private ShareSession() {
    }

    /** 画面が呼ぶ共有機能のまとめ役を返す。 */
    public static synchronized ShareCoordinator coordinator() {
        if (coordinator == null) {
            Path gameDir = ScreenCompat.gameDirectory();
            Path ledgerFile = gameDir.resolve("mapscribble").resolve(ShareLedger.FILE_NAME);
            Path prefsFile = gameDir.resolve("config").resolve(UiPrefs.FILE_NAME);
            ioExecutor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "MapScribble-ShareIO");
                t.setDaemon(true);
                return t;
            });
            ShareClient client = new ShareClient();
            ShareLedger ledger = new ShareLedger(ledgerFile);
            coordinator = new ShareCoordinator(
                    client,
                    ledger,
                    MAIN_THREAD,
                    ioExecutor,
                    () -> DrawingState.shared().shareSettings(),
                    next -> {
                        DrawingState state = DrawingState.shared();
                        state.setShareSettings(next);
                        UiPrefs.save(prefsFile, state);
                    },
                    () -> ModVersions.version(MapScribble.MOD_ID).orElse("unknown"),
                    ShareSession::currentContext,
                    memos -> {
                        DrawingController controller = ScribbleSession.controller();
                        if (controller == null || controller.repository() == null || controller.repository().isBusy()) {
                            return false;
                        }
                        return controller.addImported(memos);
                    });
            coordinator.setBackgroundExportListener(new ShareCoordinator.BackgroundExportListener() {
                @Override
                public void onExported(ShareCoordinator.ExportOutcome outcome) {
                    NoticeTimer.shared().push(ShareText.NOTICE_EXPORTED, NoticeTimer.nowMs(),
                            outcome.entry().formattedCode());
                }

                @Override
                public void onExportFailed(ShareResult<ShareCoordinator.ExportOutcome> failure) {
                    NoticeTimer.shared().push(ShareText.NOTICE_EXPORT_FAILED, NoticeTimer.nowMs());
                }
            });
        }
        return coordinator;
    }

    /** 地図上での共有メモ選択状態。 */
    public static SharePickState pickState() {
        return PICK_STATE;
    }

    /** 共有画面の保持状態（地図を開いている間のタブ・コード記憶など）。 */
    public static ShareUiState uiState() {
        return UI_STATE;
    }

    /** 接続を離れた時に、接続内の記憶と選択を捨てる。 */
    public static synchronized void onDisconnect() {
        PICK_STATE.discardAll();
        UI_STATE.clearOnDisconnect();
        if (coordinator != null) {
            coordinator.clearSessionMemory();
        }
    }

    /** 終了時に台帳用のスレッドを止める。未初期化なら何もしない。 */
    public static synchronized void shutdown() {
        if (ioExecutor != null) {
            ioExecutor.shutdown();
            ioExecutor = null;
        }
        coordinator = null;
    }

    private static ShareCoordinator.ShareContext currentContext() {
        MemoRepository repo = StoreSession.repository();
        boolean active = repo != null && repo.isAvailable() && !repo.isBusy();
        long generation = repo == null ? -1L : repo.generation();
        return new ShareCoordinator.ShareContext(
                StoreSession.currentSaveToken(),
                StoreSession.currentDimensionId(),
                generation,
                active);
    }
}
