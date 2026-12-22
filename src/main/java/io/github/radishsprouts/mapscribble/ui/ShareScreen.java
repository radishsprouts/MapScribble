package io.github.radishsprouts.mapscribble.ui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.radishsprouts.mapscribble.MapScribble;
import io.github.radishsprouts.mapscribble.compat.Gfx;
import io.github.radishsprouts.mapscribble.compat.GuiCompat;
import io.github.radishsprouts.mapscribble.compat.ScreenCompat;
import io.github.radishsprouts.mapscribble.compat.Texts;
import io.github.radishsprouts.mapscribble.compat.WidgetCompat;
import io.github.radishsprouts.mapscribble.draw.DrawingController;
import io.github.radishsprouts.mapscribble.geom.Rect;
import io.github.radishsprouts.mapscribble.model.Memo;
import io.github.radishsprouts.mapscribble.share.ShareClient;
import io.github.radishsprouts.mapscribble.share.ShareCode;
import io.github.radishsprouts.mapscribble.share.ShareCoordinator;
import io.github.radishsprouts.mapscribble.share.ShareFailure;
import io.github.radishsprouts.mapscribble.share.ShareFormat;
import io.github.radishsprouts.mapscribble.share.ShareLayout;
import io.github.radishsprouts.mapscribble.share.ShareLedger;
import io.github.radishsprouts.mapscribble.share.SharePickState;
import io.github.radishsprouts.mapscribble.share.ShareResult;
import io.github.radishsprouts.mapscribble.share.ShareSession;
import io.github.radishsprouts.mapscribble.share.ShareText;
import io.github.radishsprouts.mapscribble.share.ShareUiState;
import io.github.radishsprouts.mapscribble.store.MemoRepository;
import io.github.radishsprouts.mapscribble.store.StoreSession;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} elif >=1.20 {
/*import net.minecraft.client.gui.GuiGraphics;
*///?} else {
/*import com.mojang.blaze3d.vertex.PoseStack;
*///?}
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.11 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}
import net.minecraft.network.chat.Component;

/**
 * メモの共有画面（設計書 4.1〜4.8）。タブ 3 つ（書き出す・取り込む・自分のコード）。
 * 通信・台帳保存・判定は {@link ShareCoordinator} と {@link ShareFormat} / {@link ShareCode} に委譲し、
 * 画面は表示と入力の受け付けだけを担う。
 */
public final class ShareScreen extends Screen {
    private static final int CURTAIN = 0x80000000;
    private static final int PANEL_BG = 0xFF202428;
    private static final int PANEL_EDGE = 0xFF50565E;
    private static final int LIST_BG = 0x8C000000;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int LIGHT = 0xFFE0E0E0;
    private static final int GRAY = 0xFFA0A0A0;
    private static final int YELLOW = 0xFFFFE600;
    private static final int RED = 0xFFFF8080;

    private final Screen parent;
    private final DrawingController controller;
    private final ShareCoordinator coordinator;
    private final ShareUiState uiState;
    private final SharePickState pickState;
    private final Rect visibleSnapshot;
    private final Supplier<String> notebookNameSupplier;
    private final Supplier<Boolean> loadingSupplier;
    private final ShareCoordinator.Scope scope;
    private boolean scopeClosed;
    private boolean cleanedUp;
    private boolean ledgerLoaded;
    private boolean ledgerListening;
    /** クリックの処理の最中か（{@link #moveFocus} が移し直しを予約するかの判断に使う）。 */
    private boolean inMouseClick;
    /** クリックの処理が終わった後に、もう一度フォーカスを移す先。 */
    private AbstractWidget focusAfterClick;
    private final Runnable ledgerListener = this::onLedgerUpdated;
    private boolean parentFailed;
    /** 同意画面・確認画面へ一時的に移っている間だけ真（戻ってくるので後始末を走らせない）。 */
    private boolean navigatingToChild;
    private boolean suppressInputClear;

    private ShareTab exportTab;
    private ShareTab importTab;
    private ShareTab codesTab;

    private ShareScopeList scopeList;
    private Button pickButton;
    private Button exportButton;
    private Button copyExportedButton;
    private Button exportAgainButton;

    private EditBox codeInput;
    private Button previewButton;
    private Button importButton;
    private Button undoImportButton;
    private Button importAgainButton;

    private ShareCodeList codeList;
    private Button copyCodeButton;
    private Button deleteCodeButton;
    private Button emptyExportButton;
    private Button resetLedgerButton;

    private Button doneButton;

    private final List<Truncated> truncated = new ArrayList<>();

    private record Truncated(int x, int y, int w, String text) {
    }

    private enum Role {
        NONE, TAB_EXPORT, TAB_IMPORT, TAB_CODES,
        SCOPE, PICK, EXPORT, COPY_EXPORTED, EXPORT_AGAIN,
        CODE_INPUT, PREVIEW, IMPORT, UNDO_IMPORT, IMPORT_AGAIN,
        CODE_LIST, COPY_CODE, DELETE_CODE, EMPTY_EXPORT, RESET_LEDGER,
        DONE
    }

    private Role keptFocus = Role.NONE;
    /** 前の画面で始めた書き出しの終わりを待っているか（この画面には結果が届かないので、通知で送信中を解く）。 */
    private boolean inheritedExport;

    public ShareScreen(Screen parent, DrawingController controller, Rect visibleSnapshot,
            Supplier<String> notebookNameSupplier, Supplier<Boolean> loadingSupplier) {
        this(parent, controller, ShareSession.coordinator(), ShareSession.uiState(), ShareSession.pickState(),
                visibleSnapshot, notebookNameSupplier, loadingSupplier);
    }

    ShareScreen(Screen parent, DrawingController controller, ShareCoordinator coordinator,
            ShareUiState uiState, SharePickState pickState, Rect visibleSnapshot,
            Supplier<String> notebookNameSupplier, Supplier<Boolean> loadingSupplier) {
        super(Texts.tr("mapscribble.share.title"));
        this.parent = parent;
        this.controller = controller;
        this.coordinator = coordinator;
        this.uiState = uiState;
        this.pickState = pickState;
        this.visibleSnapshot = visibleSnapshot;
        this.notebookNameSupplier = notebookNameSupplier == null ? () -> null : notebookNameSupplier;
        this.loadingSupplier = loadingSupplier == null ? () -> false : loadingSupplier;
        this.scope = coordinator.newScope();
        ShareSession.onOpeningNewScreen(this.scope, coordinator.rememberedImportCode());
        if (coordinator.isExportInFlight()) {
            this.inheritedExport = true;
            this.uiState.setBusy(true, "export");
            this.uiState.setExportMessage(new ShareUiState.StatusMessage("mapscribble.share.waiting",
                    ShareUiState.MessageTone.PROGRESS));
        }
    }

    @Override
    protected void init() {
        navigatingToChild = false;
        int px = ShareLayout.panelX(width);
        int py = ShareLayout.panelY(height);
        int left = px + ShareLayout.MARGIN;

        exportTab = addRenderableWidget(new ShareTab(font, px + ShareLayout.tabX(0), py + ShareLayout.TAB_Y,
                ShareLayout.TAB_WIDTH, ShareLayout.TAB_HEIGHT, Texts.tr("mapscribble.share.tab.export"),
                () -> switchTab(ShareText.Tab.EXPORT)));
        importTab = addRenderableWidget(new ShareTab(font, px + ShareLayout.tabX(1), py + ShareLayout.TAB_Y,
                ShareLayout.TAB_WIDTH, ShareLayout.TAB_HEIGHT, Texts.tr("mapscribble.share.tab.import"),
                () -> switchTab(ShareText.Tab.IMPORT)));
        codesTab = addRenderableWidget(new ShareTab(font, px + ShareLayout.tabX(2), py + ShareLayout.TAB_Y,
                ShareLayout.TAB_WIDTH, ShareLayout.TAB_HEIGHT, Texts.tr("mapscribble.share.tab.codes"),
                () -> switchTab(ShareText.Tab.CODES)));

        // 書き出すタブ
        scopeList = addRenderableWidget(new ShareScopeList(font, left, py + ShareLayout.SCOPE_Y,
                ShareLayout.CONTENT_WIDTH, s -> {
                    uiState.setExportScope(s);
                    uiState.setExportMessage(null);
                    syncWidgets();
                }));
        pickButton = addRenderableWidget(WidgetCompat.button(left, py + ShareLayout.PICK_BUTTON_Y,
                ShareLayout.HALF_BUTTON_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("mapscribble.share.pick"), b -> openPickMode()));
        exportButton = addRenderableWidget(WidgetCompat.button(left, py + ShareLayout.EXPORT_BUTTON_Y,
                ShareLayout.CONTENT_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.empty(), b -> onExportPressed()));
        copyExportedButton = addRenderableWidget(WidgetCompat.button(left, py + ShareLayout.EXPORTED_BUTTON_Y,
                ShareLayout.HALF_BUTTON_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("mapscribble.share.copy"), b -> copyExportedCode()));
        exportAgainButton = addRenderableWidget(WidgetCompat.button(px + ShareLayout.RIGHT_HALF_X,
                py + ShareLayout.EXPORTED_BUTTON_Y, ShareLayout.HALF_BUTTON_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("mapscribble.share.export.again"), b -> {
                    uiState.setExported(null);
                    uiState.setExportMessage(null);
                    syncWidgets();
                }));

        // 取り込むタブ
        if (codeInput == null) {
            codeInput = new EditBox(font, left, py + ShareLayout.IMPORT_INPUT_Y,
                    ShareLayout.IMPORT_INPUT_WIDTH, ShareLayout.BUTTON_HEIGHT,
                    Texts.tr("mapscribble.share.code"));
            codeInput.setMaxLength(64);
            codeInput.setValue(uiState.importInput());
            codeInput.setResponder(this::onCodeInputChanged);
        }
        WidgetCompat.setPosition(codeInput, left, py + ShareLayout.IMPORT_INPUT_Y);
        addRenderableWidget(codeInput);
        previewButton = addRenderableWidget(WidgetCompat.button(px + ShareLayout.IMPORT_PREVIEW_BTN_X,
                py + ShareLayout.IMPORT_INPUT_Y, ShareLayout.IMPORT_PREVIEW_BTN_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("mapscribble.share.preview"), b -> onPreviewPressed()));
        importButton = addRenderableWidget(WidgetCompat.button(left, py + ShareLayout.IMPORT_BUTTON_Y,
                ShareLayout.CONTENT_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("mapscribble.share.import.plain"), b -> onImportPressed()));
        undoImportButton = addRenderableWidget(WidgetCompat.button(left, py + ShareLayout.IMPORT_BUTTON_Y,
                ShareLayout.HALF_BUTTON_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.empty(), b -> onUndoImportPressed()));
        importAgainButton = addRenderableWidget(WidgetCompat.button(px + ShareLayout.RIGHT_HALF_X,
                py + ShareLayout.IMPORT_BUTTON_Y, ShareLayout.HALF_BUTTON_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("mapscribble.share.import.again"), b -> onImportAgainPressed()));

        // 自分のコードタブ
        codeList = addRenderableWidget(new ShareCodeList(font, left, py + ShareLayout.CODES_LIST_Y,
                ShareLayout.CONTENT_WIDTH,
                code -> {
                    uiState.setSelectedCode(code);
                    uiState.setCodesMessage(null);
                    syncWidgets();
                },
                uiState::setCodeScroll));
        copyCodeButton = addRenderableWidget(WidgetCompat.button(left, py + ShareLayout.CODES_BUTTON_Y,
                ShareLayout.HALF_BUTTON_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("mapscribble.share.copy"), b -> copySelectedCode()));
        deleteCodeButton = addRenderableWidget(WidgetCompat.button(px + ShareLayout.RIGHT_HALF_X,
                py + ShareLayout.CODES_BUTTON_Y, ShareLayout.HALF_BUTTON_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("mapscribble.share.delete"), b -> askDeleteSelected()));
        emptyExportButton = addRenderableWidget(WidgetCompat.button(left, py + ShareLayout.CODES_BUTTON_Y,
                ShareLayout.CONTENT_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("mapscribble.share.codes.empty.action"), b -> switchTab(ShareText.Tab.EXPORT)));
        resetLedgerButton = addRenderableWidget(WidgetCompat.button(left, py + ShareLayout.CODES_BUTTON_Y,
                ShareLayout.CONTENT_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("mapscribble.share.reset"), b -> askResetLedger()));

        doneButton = addRenderableWidget(WidgetCompat.button(px + ShareLayout.DONE_X, py + ShareLayout.DONE_Y,
                ShareLayout.DONE_WIDTH, ShareLayout.BUTTON_HEIGHT,
                Texts.tr("gui.done"), b -> closeScreen()));

        if (!ledgerListening) {
            ledgerListening = true;
            coordinator.addLedgerListener(ledgerListener);
            releaseInheritedExport();
        }
        if (!ledgerLoaded) {
            ledgerLoaded = true;
            reloadLedger();
        }
        syncWidgets();
        restoreFocusWithoutInitialFocus();
    }

    /**
     * 引数なしの setInitialFocus を持たない版（1.20.1）でだけ、init() の末尾から復元する。
     * >=1.20.5 では setInitialFocus() の上書きで復元する（NotebookScreen と同じ形）。
     */
    private void restoreFocusWithoutInitialFocus() {
        //? if <1.20.5 {
        /*restoreFocusAfterInit();
        *///?}
    }

    //? if >=1.20.5 {
    @Override
    protected void setInitialFocus() {
        // 開いた時はフォーカス無し。作り直し・確認画面戻りの時は保持していたフォーカスを戻す
        restoreFocusAfterInit();
    }
    //?}

    private void restoreFocusAfterInit() {
        if (keptFocus != Role.NONE) {
            Role role = keptFocus;
            keptFocus = Role.NONE;
            WidgetCompat.focus(this, widgetFor(role));
        } else {
            WidgetCompat.focus(this, null);
        }
    }

    private void onLedgerUpdated() {
        if (!scopeClosed) {
            releaseInheritedExport();
            syncWidgets();
            reloadLedger();
        }
    }

    private void releaseInheritedExport() {
        if (inheritedExport && !coordinator.isExportInFlight()) {
            inheritedExport = false;
            uiState.setBusy(false, "");
            uiState.setExportMessage(null);
        }
    }

    private void reloadLedger() {
        coordinator.listShares(scope, state -> {
            if (scopeClosed) {
                return;
            }
            uiState.setLedgerState(state);
            syncWidgets();
        });
    }

    private void switchTab(ShareText.Tab next) {
        if (uiState.isBusy()) {
            return;
        }
        uiState.setTab(next);
        uiState.setExportMessage(null);
        uiState.setImportHint(null);
        uiState.setImportBottomError(null);
        uiState.setCodesMessage(null);
        syncWidgets();
        if (next == ShareText.Tab.IMPORT && inMouseClick) {
            moveFocus(codeInput);
        }
    }

    /** フォーカスを移す。クリックの処理の最中なら、バニラが押した部品へ移し直した後にもう一度移す。 */
    private void moveFocus(AbstractWidget target) {
        WidgetCompat.focus(this, target);
        if (inMouseClick) {
            focusAfterClick = target;
        }
    }

    private void afterMouseClick() {
        inMouseClick = false;
        AbstractWidget target = focusAfterClick;
        focusAfterClick = null;
        if (target != null && target.visible) {
            WidgetCompat.focus(this, target);
        }
        WidgetCompat.clearStaleFocus(this);
    }

    //? if >=1.21.11 {
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        inMouseClick = true;
        try {
            return super.mouseClicked(event, doubleClick);
        } finally {
            afterMouseClick();
        }
    }
    //?} else {
    /*@Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        inMouseClick = true;
        try {
            return super.mouseClicked(mouseX, mouseY, button);
        } finally {
            afterMouseClick();
        }
    }
    *///?}

    private List<Memo> allMemos() {
        MemoRepository repo = controller == null ? null : controller.repository();
        return repo == null ? List.of() : repo.memos();
    }

    private List<Memo> visibleMemos() {
        return ShareText.filterVisible(allMemos(), visibleSnapshot);
    }

    private List<Memo> pickedMemos() {
        List<Memo> all = allMemos();
        pickState.prune(all);
        return ShareText.filterPicked(all, pickState.pickedIds());
    }

    private List<Memo> selectedExportMemos() {
        return switch (uiState.exportScope()) {
            case VISIBLE -> visibleMemos();
            case ALL -> allMemos();
            case PICKED -> pickedMemos();
        };
    }

    private boolean isRepoBusy() {
        MemoRepository repo = controller == null ? null : controller.repository();
        return Boolean.TRUE.equals(loadingSupplier.get()) || (repo != null && repo.isBusy());
    }

    private void syncWidgets() {
        if (exportTab == null) {
            return;
        }
        boolean busy = uiState.isBusy();
        ShareText.Tab tab = uiState.tab();

        exportTab.setSelected(tab == ShareText.Tab.EXPORT);
        importTab.setSelected(tab == ShareText.Tab.IMPORT);
        codesTab.setSelected(tab == ShareText.Tab.CODES);
        exportTab.active = !busy;
        importTab.active = !busy;
        codesTab.active = !busy;

        // 書き出す
        boolean onExport = tab == ShareText.Tab.EXPORT;
        boolean hasExported = uiState.exported() != null;
        scopeList.visible = onExport && !hasExported;
        pickButton.visible = onExport && !hasExported;
        exportButton.visible = onExport && !hasExported;
        copyExportedButton.visible = onExport && hasExported;
        exportAgainButton.visible = onExport && hasExported;
        if (onExport && !hasExported) {
            List<Memo> vis = visibleMemos();
            List<Memo> all = allMemos();
            List<Memo> picked = pickedMemos();
            scopeList.setSelected(uiState.exportScope());
            scopeList.setCounts(vis.size(), all.size(), picked.size());
            scopeList.active = !busy;
            pickButton.active = !busy;

            int targetCount = selectedExportMemos().size();
            boolean ledgerBroken = uiState.ledgerStatus() == ShareLedger.ReadStatus.BROKEN;
            boolean repoBusy = isRepoBusy();
            if (busy && "export".equals(uiState.busyAction())) {
                exportButton.setMessage(Texts.tr("mapscribble.share.export.busy"));
                exportButton.active = false;
            } else {
                exportButton.setMessage(Texts.tr("mapscribble.share.export", ShareText.count(targetCount)));
                exportButton.active = !busy && !repoBusy && !ledgerBroken
                        && targetCount > 0 && targetCount <= ShareFormat.MAX_MEMOS;
            }
        }
        if (onExport && hasExported) {
            copyExportedButton.active = !busy;
            exportAgainButton.active = !busy;
        }

        // 取り込む
        boolean onImport = tab == ShareText.Tab.IMPORT;
        boolean hasImported = uiState.importedCount() > 0 && !uiState.importUndone();
        codeInput.visible = onImport;
        previewButton.visible = onImport;
        importButton.visible = onImport && !hasImported;
        undoImportButton.visible = onImport && hasImported;
        importAgainButton.visible = onImport && hasImported;
        if (onImport) {
            codeInput.setEditable(!busy);
            if (busy && "preview".equals(uiState.busyAction())) {
                previewButton.setMessage(Texts.tr("mapscribble.share.preview.busy"));
                previewButton.active = false;
            } else {
                previewButton.setMessage(Texts.tr("mapscribble.share.preview"));
                previewButton.active = !busy && !codeInput.getValue().isBlank();
            }
            ShareCoordinator.ImportPreview preview = uiState.preview();
            if (hasImported) {
                boolean canUndo = controller != null && controller.canUndoToken(uiState.importedToken());
                undoImportButton.setMessage(Texts.tr("mapscribble.share.undo", ShareText.count(uiState.importedCount())));
                undoImportButton.active = !busy && !isRepoBusy() && canUndo;
                importAgainButton.active = !busy;
            } else if (preview == null) {
                importButton.setMessage(Texts.tr("mapscribble.share.import.plain"));
                importButton.active = false;
            } else {
                boolean sameDim = isSameDimension(preview.dimension());
                importButton.setMessage(Texts.tr("mapscribble.share.import", ShareText.count(preview.memoCount())));
                importButton.active = !busy && sameDim && !isRepoBusy();
            }
        }

        // 自分のコード
        boolean onCodes = tab == ShareText.Tab.CODES;
        boolean broken = uiState.ledgerStatus() == ShareLedger.ReadStatus.BROKEN;
        boolean empty = !broken && uiState.ledgerEntries().isEmpty();
        codeList.visible = onCodes;
        copyCodeButton.visible = onCodes && !broken && !empty;
        deleteCodeButton.visible = onCodes && !broken && !empty;
        emptyExportButton.visible = onCodes && empty;
        resetLedgerButton.visible = onCodes && broken;
        if (onCodes) {
            codeList.setData(uiState.ledgerStatus(), uiState.ledgerEntries(),
                    uiState.selectedCode(), uiState.codeScroll());
            codeList.active = !busy;
            boolean hasSel = uiState.selectedCode() != null;
            copyCodeButton.active = !busy && hasSel;
            deleteCodeButton.active = !busy && hasSel;
            emptyExportButton.active = !busy;
            resetLedgerButton.active = !busy;
        }

        doneButton.active = true;
        WidgetCompat.clearStaleFocus(this);
    }

    private boolean isSameDimension(String dimension) {
        String current = StoreSession.currentDimensionId();
        return current != null && current.equals(dimension);
    }

    // ---- 書き出す操作 ----

    private void openPickMode() {
        if (uiState.isBusy()) {
            return;
        }
        // 地図から戻った時に新しく ShareScreen を作るため、今の scope とリスナーは閉じ、タブと範囲だけ残す
        navigatingToChild = true;
        detachAndCloseScope();
        pickState.begin(allMemos());
        ScreenCompat.setScreen(parent);
    }

    private void onExportPressed() {
        if (uiState.isBusy()) {
            return;
        }
        List<Memo> targets = selectedExportMemos();
        if (targets.isEmpty() || targets.size() > ShareFormat.MAX_MEMOS) {
            syncWidgets();
            return;
        }
        if (uiState.ledgerStatus() == ShareLedger.ReadStatus.BROKEN) {
            uiState.setExportMessage(new ShareUiState.StatusMessage("mapscribble.share.error.ledger",
                    ShareUiState.MessageTone.WARNING));
            syncWidgets();
            return;
        }
        String dim = StoreSession.currentDimensionId();
        String modVersion = io.github.radishsprouts.mapscribble.map.api.ModVersions
                .version(MapScribble.MOD_ID).orElse("unknown");
        String json = ShareFormat.toJson(dim, modVersion, targets);
        if (ShareFormat.exceedsMaxBytes(json)) {
            uiState.setExportMessage(new ShareUiState.StatusMessage("mapscribble.share.error.too_large",
                    ShareUiState.MessageTone.ERROR));
            syncWidgets();
            return;
        }
        if (!coordinator.hasConsent()) {
            keepFocusForRebuild();
            navigatingToChild = true;
            ScreenCompat.setScreen(new ShareConsentScreen(this, coordinator.endpoint(), () -> {
                coordinator.grantConsent();
                startExport(targets, dim);
            }, () -> {
                // キャンセル時は送らずに戻る
                syncWidgets();
            }));
            return;
        }
        startExport(targets, dim);
    }

    private void startExport(List<Memo> targets, String dim) {
        uiState.setBusy(true, "export");
        uiState.setExportMessage(new ShareUiState.StatusMessage("mapscribble.share.waiting",
                ShareUiState.MessageTone.PROGRESS));
        syncWidgets();
        coordinator.exportMemos(targets, dim, scope, result -> {
            if (scopeClosed) {
                return;
            }
            uiState.setBusy(false, "");
            if (result.ok()) {
                ShareCoordinator.ExportOutcome outcome = result.value();
                uiState.setExported(outcome);
                uiState.setExportMessage(null);
                reloadLedger();
                syncWidgets();
                moveFocus(copyExportedButton);
            } else if (result.failure() == ShareFailure.CONTEXT_CHANGED) {
                uiState.setExportMessage(null);
                syncWidgets();
            } else {
                String key = ShareText.errorKey(ShareText.Operation.EXPORT, result.failure());
                uiState.setExportMessage(key == null ? null : new ShareUiState.StatusMessage(key,
                        result.failure() == ShareFailure.LEDGER_BROKEN
                                ? ShareUiState.MessageTone.WARNING : ShareUiState.MessageTone.ERROR));
                syncWidgets();
            }
        });
    }

    private void copyExportedCode() {
        ShareCoordinator.ExportOutcome outcome = uiState.exported();
        if (outcome == null) {
            return;
        }
        setClipboard(outcome.entry().formattedCode());
        uiState.setExportMessage(new ShareUiState.StatusMessage("mapscribble.share.copied",
                ShareUiState.MessageTone.INFO));
        syncWidgets();
    }

    // ---- 取り込む操作 ----

    private void onCodeInputChanged(String value) {
        if (suppressInputClear) {
            return;
        }
        uiState.setImportInput(value);
        uiState.setPreview(null);
        uiState.setImportHint(null);
        uiState.setImportBottomError(null);
        uiState.setImportedCount(0);
        uiState.setImportedToken(null);
        uiState.setImportUndone(false);
        syncWidgets();
    }

    private void onPreviewPressed() {
        if (uiState.isBusy()) {
            return;
        }
        String raw = codeInput.getValue();
        if (raw.isBlank()) {
            return;
        }
        String formatted = ShareCode.format(raw);
        if (formatted == null) {
            uiState.setPreview(null);
            uiState.setImportHint(new ShareUiState.StatusMessage("mapscribble.share.error.syntax",
                    ShareUiState.MessageTone.ERROR));
            syncWidgets();
            return;
        }
        suppressInputClear = true;
        codeInput.setValue(formatted);
        suppressInputClear = false;
        uiState.setImportInput(formatted);
        uiState.setPreview(null);
        uiState.setImportedCount(0);
        uiState.setImportUndone(false);
        uiState.setImportBottomError(null);
        uiState.setBusy(true, "preview");
        uiState.setImportHint(new ShareUiState.StatusMessage("mapscribble.share.waiting",
                ShareUiState.MessageTone.PROGRESS));
        syncWidgets();

        coordinator.previewImport(formatted, scope, result -> {
            if (scopeClosed) {
                return;
            }
            uiState.setBusy(false, "");
            if (result.ok()) {
                ShareCoordinator.ImportPreview preview = result.value();
                uiState.setPreview(preview);
                uiState.setImportHint(null);
                if (!isSameDimension(preview.dimension())) {
                    coordinator.setRememberedImportCode(formatted);
                } else {
                    coordinator.setRememberedImportCode("");
                }
                syncWidgets();
                if (isSameDimension(preview.dimension()) && importButton.active) {
                    moveFocus(importButton);
                }
            } else if (result.failure() == ShareFailure.CONTEXT_CHANGED) {
                // 接続先やディメンションが替わった結果は表示せず、下見を捨てて入力状態へ戻す
                uiState.setPreview(null);
                uiState.setImportHint(null);
                syncWidgets();
            } else {
                String key = ShareText.errorKey(ShareText.Operation.IMPORT, result.failure());
                uiState.setImportHint(key == null ? null : new ShareUiState.StatusMessage(key,
                        ShareUiState.MessageTone.ERROR));
                syncWidgets();
            }
        });
    }

    private void onImportPressed() {
        if (uiState.isBusy()) {
            return;
        }
        ShareCoordinator.ImportPreview preview = uiState.preview();
        if (preview == null || !isSameDimension(preview.dimension())) {
            return;
        }
        ShareResult<Integer> applied = coordinator.applyImport(preview, scope);
        if (applied.ok()) {
            uiState.setImportedCount(applied.value());
            uiState.setImportedToken(ShareSession.consumeLastImportedToken());
            uiState.setImportUndone(false);
            uiState.setImportBottomError(null);
            coordinator.setRememberedImportCode("");
            syncWidgets();
            moveFocus(importAgainButton);
        } else if (applied.failure() == ShareFailure.CONTEXT_CHANGED) {
            uiState.setPreview(null);
            uiState.setImportHint(null);
            uiState.setImportBottomError(null);
            syncWidgets();
        } else {
            String key = ShareText.errorKey(ShareText.Operation.IMPORT, applied.failure());
            uiState.setImportBottomError(key == null ? null : new ShareUiState.StatusMessage(key,
                    ShareUiState.MessageTone.ERROR));
            syncWidgets();
        }
    }

    private void onUndoImportPressed() {
        if (uiState.isBusy() || controller == null) {
            return;
        }
        DrawingController.UndoToken token = uiState.importedToken();
        if (!controller.canUndoToken(token)) {
            syncWidgets();
            return;
        }
        if (controller.undoToken(token)) {
            uiState.setImportUndone(true);
            uiState.setImportedCount(0);
            uiState.setImportedToken(null);
            uiState.setPreview(null);
            uiState.setImportBottomError(null);
            syncWidgets();
        } else {
            uiState.setImportBottomError(new ShareUiState.StatusMessage("mapscribble.share.error.undo",
                    ShareUiState.MessageTone.ERROR));
            syncWidgets();
        }
    }

    private void onImportAgainPressed() {
        uiState.setPreview(null);
        uiState.setImportedCount(0);
        uiState.setImportedToken(null);
        uiState.setImportUndone(false);
        uiState.setImportHint(null);
        uiState.setImportBottomError(null);
        suppressInputClear = true;
        codeInput.setValue("");
        suppressInputClear = false;
        uiState.setImportInput("");
        coordinator.setRememberedImportCode("");
        syncWidgets();
        moveFocus(codeInput);
    }

    // ---- 自分のコード操作 ----

    private ShareLedger.Entry selectedEntry() {
        String code = uiState.selectedCode();
        if (code == null) {
            return null;
        }
        for (ShareLedger.Entry e : uiState.ledgerEntries()) {
            if (e.code().equals(code)) {
                return e;
            }
        }
        return null;
    }

    private void copySelectedCode() {
        ShareLedger.Entry entry = selectedEntry();
        if (entry == null) {
            return;
        }
        setClipboard(entry.formattedCode());
        uiState.setCodesMessage(new ShareUiState.StatusMessage("mapscribble.share.copied",
                ShareUiState.MessageTone.INFO));
        syncWidgets();
    }

    private void askDeleteSelected() {
        ShareLedger.Entry entry = selectedEntry();
        if (entry == null || uiState.isBusy()) {
            return;
        }
        keepFocusForRebuild();
        navigatingToChild = true;
        String formatted = entry.formattedCode();
        ScreenCompat.setScreen(new ConfirmScreen(yes -> {
            ScreenCompat.setScreen(this);
            if (yes) {
                doDelete(entry.code(), formatted);
            }
        }, Texts.tr("mapscribble.share.delete.title", formatted),
                Texts.tr("mapscribble.share.delete.body"),
                Texts.tr("mapscribble.share.delete.confirm"),
                Texts.tr("gui.cancel")));
    }

    private void doDelete(String code, String formatted) {
        uiState.setBusy(true, "delete");
        uiState.setCodesMessage(new ShareUiState.StatusMessage("mapscribble.share.waiting",
                ShareUiState.MessageTone.PROGRESS));
        syncWidgets();
        coordinator.deleteShare(code, scope, result -> {
            if (scopeClosed) {
                return;
            }
            uiState.setBusy(false, "");
            if (result.ok()) {
                ShareCoordinator.DeleteOutcome out = result.value();
                if (out.alreadyGone()) {
                    uiState.setCodesMessage(new ShareUiState.StatusMessage("mapscribble.share.deleted.gone",
                            ShareUiState.MessageTone.INFO));
                } else {
                    uiState.setCodesMessage(new ShareUiState.StatusMessage("mapscribble.share.deleted",
                            ShareUiState.MessageTone.INFO, List.of(formatted)));
                }
                reloadLedger();
            } else if (result.failure() == ShareFailure.CONTEXT_CHANGED) {
                uiState.setCodesMessage(null);
            } else {
                String key = ShareText.errorKey(ShareText.Operation.DELETE, result.failure());
                uiState.setCodesMessage(key == null ? null : new ShareUiState.StatusMessage(key,
                        ShareUiState.MessageTone.ERROR));
            }
            syncWidgets();
        });
    }

    private void askResetLedger() {
        if (uiState.isBusy()) {
            return;
        }
        keepFocusForRebuild();
        navigatingToChild = true;
        ScreenCompat.setScreen(new ConfirmScreen(yes -> {
            ScreenCompat.setScreen(this);
            if (yes) {
                coordinator.resetBrokenLedger(scope, res -> {
                    if (scopeClosed) {
                        return;
                    }
                    if (res.ok()) {
                        uiState.setCodesMessage(null);
                        reloadLedger();
                    } else {
                        uiState.setCodesMessage(new ShareUiState.StatusMessage("mapscribble.share.error.reset",
                                ShareUiState.MessageTone.ERROR));
                    }
                    syncWidgets();
                });
            }
        }, Texts.tr("mapscribble.share.reset.title"),
                Texts.tr("mapscribble.share.reset.body"),
                Texts.tr("mapscribble.share.reset.confirm"),
                Texts.tr("gui.cancel")));
    }

    private static void setClipboard(String text) {
        Minecraft.getInstance().keyboardHandler.setClipboard(text == null ? "" : text);
    }

    // ---- キー・フォーカス・ライフサイクル ----

    private Role roleOf(GuiEventListener f) {
        if (f == null) {
            return Role.NONE;
        }
        if (f == exportTab) return Role.TAB_EXPORT;
        if (f == importTab) return Role.TAB_IMPORT;
        if (f == codesTab) return Role.TAB_CODES;
        if (f == scopeList) return Role.SCOPE;
        if (f == pickButton) return Role.PICK;
        if (f == exportButton) return Role.EXPORT;
        if (f == copyExportedButton) return Role.COPY_EXPORTED;
        if (f == exportAgainButton) return Role.EXPORT_AGAIN;
        if (f == codeInput) return Role.CODE_INPUT;
        if (f == previewButton) return Role.PREVIEW;
        if (f == importButton) return Role.IMPORT;
        if (f == undoImportButton) return Role.UNDO_IMPORT;
        if (f == importAgainButton) return Role.IMPORT_AGAIN;
        if (f == codeList) return Role.CODE_LIST;
        if (f == copyCodeButton) return Role.COPY_CODE;
        if (f == deleteCodeButton) return Role.DELETE_CODE;
        if (f == emptyExportButton) return Role.EMPTY_EXPORT;
        if (f == resetLedgerButton) return Role.RESET_LEDGER;
        if (f == doneButton) return Role.DONE;
        return Role.NONE;
    }

    private GuiEventListener widgetFor(Role role) {
        return switch (role) {
            case TAB_EXPORT -> exportTab;
            case TAB_IMPORT -> importTab;
            case TAB_CODES -> codesTab;
            case SCOPE -> scopeList;
            case PICK -> pickButton;
            case EXPORT -> exportButton;
            case COPY_EXPORTED -> copyExportedButton;
            case EXPORT_AGAIN -> exportAgainButton;
            case CODE_INPUT -> codeInput;
            case PREVIEW -> previewButton;
            case IMPORT -> importButton;
            case UNDO_IMPORT -> undoImportButton;
            case IMPORT_AGAIN -> importAgainButton;
            case CODE_LIST -> codeList;
            case COPY_CODE -> copyCodeButton;
            case DELETE_CODE -> deleteCodeButton;
            case EMPTY_EXPORT -> emptyExportButton;
            case RESET_LEDGER -> resetLedgerButton;
            case DONE -> doneButton;
            case NONE -> null;
        };
    }

    private void keepFocusForRebuild() {
        keptFocus = roleOf(getFocused());
    }

    //? if >=1.21.11 {
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (handleKey(event.key())) {
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void resize(int newWidth, int newHeight) {
        keepFocusForRebuild();
        if (parent != null) {
            parent.resize(newWidth, newHeight);
        }
        super.resize(newWidth, newHeight);
    }
    //?} else {
    /*@Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (handleKey(keyCode)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void resize(Minecraft mc, int newWidth, int newHeight) {
        keepFocusForRebuild();
        if (parent != null) {
            parent.resize(mc, newWidth, newHeight);
        }
        super.resize(mc, newWidth, newHeight);
    }
    *///?}

    private boolean handleKey(int keyCode) {
        if (keyCode == InputConstants.KEY_ESCAPE) {
            closeScreen();
            return true;
        }
        if ((keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER)
                && uiState.tab() == ShareText.Tab.IMPORT && getFocused() == codeInput && previewButton.active) {
            onPreviewPressed();
            return true;
        }
        return false;
    }

    private void closeScreen() {
        cleanupOnce();
        ScreenCompat.setScreen(parent);
    }

    @Override
    public void onClose() {
        closeScreen();
    }

    @Override
    public void removed() {
        if (!navigatingToChild) {
            cleanupOnce();
        }
        super.removed();
    }

    /** closeScreen() と（子画面へ移らない時の）removed() の両方から呼ぶ共通の後始末。二重には走らない。 */
    private void cleanupOnce() {
        if (cleanedUp) {
            return;
        }
        cleanedUp = true;
        if (uiState.importedCount() > 0 && !uiState.importUndone()) {
            NoticeTimer.shared().push(ShareText.NOTICE_IMPORTED, NoticeTimer.nowMs(),
                    ShareText.count(uiState.importedCount()));
        } else if (uiState.importUndone()) {
            NoticeTimer.shared().push(ShareText.NOTICE_IMPORT_UNDONE, NoticeTimer.nowMs());
        }
        detachAndCloseScope();
        uiState.clearTransientOnClose(coordinator.rememberedImportCode());
    }

    private void detachAndCloseScope() {
        if (ledgerListening) {
            ledgerListening = false;
            coordinator.removeLedgerListener(ledgerListener);
        }
        if (!scopeClosed) {
            scopeClosed = true;
            scope.close();
        }
        ShareSession.onScreenClosed(scope);
    }

    // ---- 描画 ----

    //? if >=26.1 {
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        drawBg(Gfx.of(g), partialTick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        drawFg(Gfx.of(g), mouseX, mouseY);
    }
    //?} elif >=1.20.5 {
    /*@Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        drawBg(Gfx.of(g), partialTick);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        drawFg(Gfx.of(g), mouseX, mouseY);
    }
    *///?} elif >=1.20 {
    /*// 1.20.5 より前の Screen#render は背景を描かないので、ここで先に呼ぶ
    @Override
    public void renderBackground(GuiGraphics g) {
        drawBg(Gfx.of(g), 0f);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        drawFg(Gfx.of(g), mouseX, mouseY);
    }
    *///?} else {
    /*@Override
    public void renderBackground(PoseStack g) {
        drawBg(Gfx.of(g), 0f);
    }

    @Override
    public void render(PoseStack g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        drawFg(Gfx.of(g), mouseX, mouseY);
    }
    *///?}

    private void drawBg(Gfx g, float partialTick) {
        if (!renderParent(g, partialTick)) {
            //? if >=26.1 {
            super.extractBackground(g.raw(), -1, -1, partialTick);
            //?} elif >=1.20.5 {
            /*super.renderBackground(g.raw(), -1, -1, partialTick);
            *///?} else {
            /*super.renderBackground(g.raw());
            *///?}
        }
        GuiCompat.nextLayer(g);
        GuiCompat.fill(g, 0, 0, width, height, CURTAIN);
        int px = ShareLayout.panelX(width);
        int py = ShareLayout.panelY(height);
        GuiCompat.fill(g, px, py, px + ShareLayout.PANEL_WIDTH, py + ShareLayout.PANEL_HEIGHT, PANEL_BG);
        GuiCompat.outline(g, px, py, ShareLayout.PANEL_WIDTH, ShareLayout.PANEL_HEIGHT, PANEL_EDGE);
    }

    private boolean renderParent(Gfx g, float partialTick) {
        if (parentFailed || parent == null) {
            return false;
        }
        try {
            //? if >=26.1 {
            parent.extractRenderState(g.raw(), -1, -1, partialTick);
            //?} else {
            /*parent.render(g.raw(), -1, -1, partialTick);
            *///?}
            return true;
        } catch (RuntimeException e) {
            parentFailed = true;
            MapScribble.LOGGER.warn("MapScribble: 共有画面の背景描画に失敗したためバニラ背景に切り替えます: {}",
                    e.getClass().getSimpleName());
            return false;
        }
    }

    private void drawFg(Gfx g, int mouseX, int mouseY) {
        truncated.clear();
        int px = ShareLayout.panelX(width);
        int py = ShareLayout.panelY(height);
        int left = px + ShareLayout.MARGIN;

        GuiCompat.centeredText(g, font, title, px + ShareLayout.PANEL_WIDTH / 2, py + ShareLayout.TITLE_Y, WHITE, false);

        switch (uiState.tab()) {
            case EXPORT -> drawExportFg(g, px, py, left);
            case IMPORT -> drawImportFg(g, px, py, left);
            case CODES -> drawCodesFg(g, px, py, left);
        }

        for (Truncated t : truncated) {
            if (mouseX >= t.x() && mouseX < t.x() + t.w() && mouseY >= t.y() - 1 && mouseY < t.y() + 9) {
                GuiCompat.drawWrappedTooltip(g, font, width, List.of(Texts.lit(t.text())), mouseX, mouseY);
                return;
            }
        }
        if (uiState.tab() == ShareText.Tab.CODES && codeList.hoveredFullDimension() != null) {
            GuiCompat.drawWrappedTooltip(g, font, width, List.of(Texts.lit(codeList.hoveredFullDimension())),
                    mouseX, mouseY);
        }
    }

    private void drawExportFg(Gfx g, int px, int py, int left) {
        ShareCoordinator.ExportOutcome exported = uiState.exported();
        if (exported != null) {
            String countStr = ShareText.count(exported.entry().memoCount());
            GuiCompat.centeredText(g, font, Texts.tr("mapscribble.share.exported", countStr),
                    px + ShareLayout.PANEL_WIDTH / 2, py + ShareLayout.EXPORTED_TITLE_Y, WHITE, false);

            int boxY = py + ShareLayout.CODE_BOX_Y;
            GuiCompat.fill(g, left, boxY, left + ShareLayout.CONTENT_WIDTH, boxY + ShareLayout.CODE_BOX_HEIGHT, LIST_BG);
            GuiCompat.outline(g, left, boxY, ShareLayout.CONTENT_WIDTH, ShareLayout.CODE_BOX_HEIGHT, WHITE);

            String code = exported.entry().formattedCode();
            GuiCompat.pushPose(g);
            GuiCompat.translate2D(g, px + ShareLayout.PANEL_WIDTH / 2f, py + ShareLayout.CODE_TEXT_Y);
            GuiCompat.scale2D(g, 2f, 2f);
            GuiCompat.centeredText(g, font, Texts.lit(code), 0, 0, WHITE, false);
            GuiCompat.popPose(g);

            if (!exported.recorded()) {
                drawWrappedMessage(g, Texts.tr("mapscribble.share.error.record").getString(), left,
                        py + ShareLayout.EXPORTED_RESULT_Y, YELLOW);
            } else if (uiState.exportMessage() != null) {
                drawStatus(g, uiState.exportMessage(), left, py + ShareLayout.EXPORTED_RESULT_Y);
            }

            drawLine(g, Texts.tr("mapscribble.share.exported.give").getString(), left,
                    py + ShareLayout.EXPORTED_INFO1_Y, GRAY, ShareLayout.CONTENT_WIDTH);
            if (exported.recorded()) {
                drawLine(g, Texts.tr("mapscribble.share.exported.delete").getString(), left,
                        py + ShareLayout.EXPORTED_INFO2_Y, GRAY, ShareLayout.CONTENT_WIDTH);
            }
            drawLine(g, Texts.tr("mapscribble.share.note.expire").getString(), left,
                    py + ShareLayout.EXPORTED_INFO3_Y, GRAY, ShareLayout.CONTENT_WIDTH);
            return;
        }

        GuiCompat.text(g, font, Texts.tr("mapscribble.share.scope"), left, py + ShareLayout.EXPORT_LABEL_Y, LIGHT, false);
        String dim = ShareCodeList.dimensionDisplay(StoreSession.currentDimensionId());
        String dimShown = NotebookPanel.ellipsize(dim, 160, font::width);
        GuiCompat.text(g, font, Texts.lit(dimShown),
                left + ShareLayout.CONTENT_WIDTH - font.width(dimShown), py + ShareLayout.EXPORT_LABEL_Y, GRAY, false);

        GuiCompat.text(g, font, Texts.tr("mapscribble.share.pick.note"),
                px + ShareLayout.RIGHT_HALF_X, py + ShareLayout.PICK_HINT_Y, GRAY, false);
        drawLine(g, Texts.tr("mapscribble.share.note.anyone").getString(), left,
                py + ShareLayout.EXPORT_NOTE1_Y, GRAY, ShareLayout.CONTENT_WIDTH);
        drawLine(g, Texts.tr("mapscribble.share.note.expire").getString(), left,
                py + ShareLayout.EXPORT_NOTE2_Y, GRAY, ShareLayout.CONTENT_WIDTH);

        ShareUiState.StatusMessage msg = uiState.exportMessage();
        if (msg != null) {
            drawStatus(g, msg, left, py + ShareLayout.EXPORT_RESULT_Y);
        } else if (isRepoBusy()) {
            drawLine(g, Texts.tr("mapscribble.share.loading").getString(), left,
                    py + ShareLayout.EXPORT_RESULT_Y, GRAY, ShareLayout.CONTENT_WIDTH);
        } else if (uiState.ledgerStatus() == ShareLedger.ReadStatus.BROKEN) {
            drawWrappedMessage(g, Texts.tr("mapscribble.share.error.ledger").getString(), left,
                    py + ShareLayout.EXPORT_RESULT_Y, YELLOW);
        } else {
            int n = selectedExportMemos().size();
            if (n == 0) {
                drawLine(g, Texts.tr("mapscribble.share.export.none").getString(), left,
                        py + ShareLayout.EXPORT_RESULT_Y, YELLOW, ShareLayout.CONTENT_WIDTH);
            } else if (n > ShareFormat.MAX_MEMOS) {
                drawWrappedMessage(g, Texts.tr("mapscribble.share.error.too_many", ShareText.count(n)).getString(),
                        left, py + ShareLayout.EXPORT_RESULT_Y, RED);
            }
        }
    }

    private void drawImportFg(Gfx g, int px, int py, int left) {
        GuiCompat.text(g, font, Texts.tr("mapscribble.share.code"), left, py + ShareLayout.IMPORT_LABEL_Y, LIGHT, false);

        ShareUiState.StatusMessage hint = uiState.importHint();
        if (hint != null) {
            drawStatus(g, hint, left, py + ShareLayout.IMPORT_HINT_Y);
        } else {
            drawLine(g, Texts.tr("mapscribble.share.code.hint").getString(), left,
                    py + ShareLayout.IMPORT_HINT_Y, GRAY, ShareLayout.CONTENT_WIDTH);
            drawLine(g, Texts.tr("mapscribble.share.preview.note").getString(), left,
                    py + ShareLayout.IMPORT_HINT_Y + ShareLayout.LINE_HEIGHT, GRAY, ShareLayout.CONTENT_WIDTH);
        }

        int boxY = py + ShareLayout.IMPORT_PREVIEW_BOX_Y;
        GuiCompat.fill(g, left, boxY, left + ShareLayout.CONTENT_WIDTH,
                boxY + ShareLayout.IMPORT_PREVIEW_BOX_HEIGHT, LIST_BG);
        GuiCompat.outline(g, left, boxY, ShareLayout.CONTENT_WIDTH,
                ShareLayout.IMPORT_PREVIEW_BOX_HEIGHT, PANEL_EDGE);

        if (uiState.importedCount() > 0 && !uiState.importUndone()) {
            GuiCompat.centeredText(g, font,
                    Texts.tr("mapscribble.share.imported", ShareText.count(uiState.importedCount())),
                    px + ShareLayout.PANEL_WIDTH / 2, py + ShareLayout.IMPORTED_TITLE_Y, WHITE, false);
            GuiCompat.centeredText(g, font, Texts.tr("mapscribble.share.imported.undo_note"),
                    px + ShareLayout.PANEL_WIDTH / 2, py + ShareLayout.IMPORTED_NOTE_Y, GRAY, false);
            if (uiState.importBottomError() != null) {
                drawStatus(g, uiState.importBottomError(), left, py + ShareLayout.IMPORT_NOTE_Y);
            }
            return;
        }

        if (uiState.importUndone()) {
            GuiCompat.centeredText(g, font, Texts.tr("mapscribble.msg.share_import_undone"),
                    px + ShareLayout.PANEL_WIDTH / 2, py + ShareLayout.IMPORTED_TITLE_Y + 6, WHITE, false);
            return;
        }

        ShareCoordinator.ImportPreview preview = uiState.preview();
        if (preview == null) {
            GuiCompat.centeredText(g, font, Texts.tr("mapscribble.share.import.empty1"),
                    px + ShareLayout.PANEL_WIDTH / 2, boxY + 19, GRAY, false);
            GuiCompat.centeredText(g, font, Texts.tr("mapscribble.share.import.empty2"),
                    px + ShareLayout.PANEL_WIDTH / 2, boxY + 32, GRAY, false);
            return;
        }

        int tx = px + ShareLayout.IMPORT_PREVIEW_TEXT_X;
        int ty = py + ShareLayout.IMPORT_PREVIEW_FIRST_Y;
        ShareText.KindCounts kc = ShareText.countKinds(preview.memos());
        drawLine(g, Texts.tr("mapscribble.share.import.count",
                ShareText.count(kc.total()), ShareText.count(kc.regions()),
                ShareText.count(kc.lines()), ShareText.count(kc.texts())).getString(),
                tx, ty, WHITE, ShareLayout.IMPORT_PREVIEW_TEXT_WIDTH);

        String pDim = ShareCodeList.dimensionDisplay(preview.dimension());
        boolean sameDim = isSameDimension(preview.dimension());
        String dimLine = sameDim
                ? Texts.tr("mapscribble.share.import.dimension", pDim).getString()
                : Texts.tr("mapscribble.share.import.dimension.other", pDim,
                        ShareCodeList.dimensionDisplay(StoreSession.currentDimensionId())).getString();
        drawLine(g, dimLine, tx, ty + ShareLayout.LINE_HEIGHT, sameDim ? WHITE : YELLOW,
                ShareLayout.IMPORT_PREVIEW_TEXT_WIDTH);

        long[] area = ShareText.roundedArea(preview.bounds());
        drawLine(g, Texts.tr("mapscribble.share.import.area",
                Long.toString(area[0]), Long.toString(area[1]),
                Long.toString(area[2]), Long.toString(area[3])).getString(),
                tx, ty + ShareLayout.LINE_HEIGHT * 2, WHITE, ShareLayout.IMPORT_PREVIEW_TEXT_WIDTH);

        String nbName = notebookNameSupplier.get();
        String targetLine = nbName != null && !nbName.isBlank()
                ? Texts.tr("mapscribble.share.import.target", nbName).getString()
                : Texts.tr("mapscribble.share.import.target.plain").getString();
        drawLine(g, targetLine, tx, ty + ShareLayout.LINE_HEIGHT * 3, WHITE,
                ShareLayout.IMPORT_PREVIEW_TEXT_WIDTH);

        drawLine(g, Texts.tr(sameDim ? "mapscribble.share.import.same_place"
                        : "mapscribble.share.import.go_there").getString(),
                tx, ty + ShareLayout.LINE_HEIGHT * 4, sameDim ? GRAY : YELLOW,
                ShareLayout.IMPORT_PREVIEW_TEXT_WIDTH);

        if (uiState.importBottomError() != null) {
            drawStatus(g, uiState.importBottomError(), left, py + ShareLayout.IMPORT_NOTE_Y);
        } else if (isRepoBusy()) {
            drawLine(g, Texts.tr("mapscribble.share.loading").getString(), left,
                    py + ShareLayout.IMPORT_NOTE_Y, GRAY, ShareLayout.CONTENT_WIDTH);
        } else if (sameDim) {
            drawLine(g, Texts.tr("mapscribble.share.import.undo_note").getString(), left,
                    py + ShareLayout.IMPORT_NOTE_Y, GRAY, ShareLayout.CONTENT_WIDTH);
        }
    }

    private void drawCodesFg(Gfx g, int px, int py, int left) {
        GuiCompat.text(g, font, Texts.tr("mapscribble.share.codes"), left, py + ShareLayout.CODES_LABEL_Y, LIGHT, false);
        boolean broken = uiState.ledgerStatus() == ShareLedger.ReadStatus.BROKEN;
        if (!broken && !uiState.ledgerEntries().isEmpty()) {
            String until = Texts.tr("mapscribble.share.codes.until").getString();
            GuiCompat.text(g, font, Texts.lit(until),
                    left + ShareLayout.CONTENT_WIDTH - font.width(until), py + ShareLayout.CODES_LABEL_Y, GRAY, false);
        }
        if (broken) {
            drawLine(g, Texts.tr("mapscribble.share.codes.broken.effect").getString(), left,
                    py + ShareLayout.CODES_RESULT_Y, YELLOW, ShareLayout.CONTENT_WIDTH);
        } else if (uiState.codesMessage() != null) {
            drawStatus(g, uiState.codesMessage(), left, py + ShareLayout.CODES_RESULT_Y);
        }
    }

    private void drawStatus(Gfx g, ShareUiState.StatusMessage msg, int x, int y) {
        int color = switch (msg.tone()) {
            case INFO -> WHITE;
            case PROGRESS -> GRAY;
            case WARNING -> YELLOW;
            case ERROR -> RED;
        };
        Component comp = msg.args().isEmpty()
                ? Texts.tr(msg.key())
                : Texts.tr(msg.key(), msg.args().toArray());
        drawWrappedMessage(g, comp.getString(), x, y, color);
    }

    private void drawWrappedMessage(Gfx g, String text, int x, int y, int color) {
        List<String> lines = TooltipWrap.wrap(text, ShareLayout.CONTENT_WIDTH, font::width);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            GuiCompat.text(g, font, Texts.lit(lines.get(i)), x, y + i * ShareLayout.LINE_HEIGHT, color, false);
        }
    }

    private void drawLine(Gfx g, String text, int x, int y, int color, int maxWidth) {
        String shown = NotebookPanel.ellipsize(text, maxWidth, font::width);
        GuiCompat.text(g, font, Texts.lit(shown), x, y, color, false);
        if (!shown.equals(text)) {
            truncated.add(new Truncated(x, y, font.width(shown), text));
        }
    }

    /** 画面を閉じずに入れ替える時（選択モード等）に、呼び出し側から scope を閉じるために公開しない。 */
    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
