package io.github.radishsprouts.mapscribble.share;

import java.util.List;

/**
 * 共有画面が地図を開いている間・リサイズ・確認画面からの戻りで保持する状態。Minecraft に依存しない。
 */
public final class ShareUiState {
    /** 結果の行の色種別。 */
    public enum MessageTone {
        INFO,
        PROGRESS,
        WARNING,
        ERROR
    }

    /** 結果の行 1 つ。 */
    public record StatusMessage(String key, MessageTone tone, List<Object> args) {
        public StatusMessage(String key, MessageTone tone) {
            this(key, tone, List.of());
        }

        public StatusMessage {
            args = args == null ? List.of() : List.copyOf(args);
        }
    }

    private ShareText.Tab tab = ShareText.Tab.EXPORT;
    private ShareText.ExportScope exportScope = ShareText.ExportScope.VISIBLE;
    private ShareCoordinator.ExportOutcome exported;
    private StatusMessage exportMessage;

    private String importInput = "";
    private ShareCoordinator.ImportPreview preview;
    private StatusMessage importHint;
    private StatusMessage importBottomError;
    private int importedCount;
    private boolean importUndone;

    private ShareLedger.ReadStatus ledgerStatus = ShareLedger.ReadStatus.MISSING;
    private List<ShareLedger.Entry> ledgerEntries = List.of();
    private String selectedCode;
    private int codeScroll;
    private StatusMessage codesMessage;

    private boolean busy;
    private String busyAction = "";

    public ShareText.Tab tab() {
        return tab;
    }

    public void setTab(ShareText.Tab tab) {
        this.tab = tab == null ? ShareText.Tab.EXPORT : tab;
    }

    public ShareText.ExportScope exportScope() {
        return exportScope;
    }

    public void setExportScope(ShareText.ExportScope exportScope) {
        this.exportScope = exportScope == null ? ShareText.ExportScope.VISIBLE : exportScope;
    }

    public ShareCoordinator.ExportOutcome exported() {
        return exported;
    }

    public void setExported(ShareCoordinator.ExportOutcome exported) {
        this.exported = exported;
    }

    public StatusMessage exportMessage() {
        return exportMessage;
    }

    public void setExportMessage(StatusMessage exportMessage) {
        this.exportMessage = exportMessage;
    }

    public String importInput() {
        return importInput;
    }

    public void setImportInput(String importInput) {
        this.importInput = importInput == null ? "" : importInput;
    }

    public ShareCoordinator.ImportPreview preview() {
        return preview;
    }

    public void setPreview(ShareCoordinator.ImportPreview preview) {
        this.preview = preview;
    }

    public StatusMessage importHint() {
        return importHint;
    }

    public void setImportHint(StatusMessage importHint) {
        this.importHint = importHint;
    }

    public StatusMessage importBottomError() {
        return importBottomError;
    }

    public void setImportBottomError(StatusMessage importBottomError) {
        this.importBottomError = importBottomError;
    }

    public int importedCount() {
        return importedCount;
    }

    public void setImportedCount(int importedCount) {
        this.importedCount = importedCount;
    }

    public boolean importUndone() {
        return importUndone;
    }

    public void setImportUndone(boolean importUndone) {
        this.importUndone = importUndone;
    }

    public ShareLedger.ReadStatus ledgerStatus() {
        return ledgerStatus;
    }

    public List<ShareLedger.Entry> ledgerEntries() {
        return ledgerEntries;
    }

    public void setLedgerState(ShareCoordinator.LedgerState state) {
        if (state == null) {
            return;
        }
        this.ledgerStatus = state.status();
        this.ledgerEntries = state.entries();
        if (ledgerEntries.isEmpty()) {
            selectedCode = null;
            codeScroll = 0;
        } else if (selectedCode == null || ledgerEntries.stream().noneMatch(e -> e.code().equals(selectedCode))) {
            selectedCode = ledgerEntries.get(0).code();
        }
    }

    public String selectedCode() {
        return selectedCode;
    }

    public void setSelectedCode(String selectedCode) {
        this.selectedCode = selectedCode;
    }

    public int codeScroll() {
        return codeScroll;
    }

    public void setCodeScroll(int codeScroll) {
        this.codeScroll = Math.max(0, codeScroll);
    }

    public StatusMessage codesMessage() {
        return codesMessage;
    }

    public void setCodesMessage(StatusMessage codesMessage) {
        this.codesMessage = codesMessage;
    }

    public boolean isBusy() {
        return busy;
    }

    public String busyAction() {
        return busyAction;
    }

    public void setBusy(boolean busy, String action) {
        this.busy = busy;
        this.busyAction = busy && action != null ? action : "";
    }

    /** 画面を閉じた時のリセット（地図を開いている間覚えるタブと、接続内コード記憶は残す）。 */
    public void clearTransientOnClose(String rememberedCode) {
        exported = null;
        exportMessage = null;
        preview = null;
        importHint = null;
        importBottomError = null;
        importedCount = 0;
        importUndone = false;
        codesMessage = null;
        busy = false;
        busyAction = "";
        if (rememberedCode != null && !rememberedCode.isEmpty()) {
            tab = ShareText.Tab.IMPORT;
            importInput = rememberedCode;
        } else {
            importInput = "";
        }
    }

    /** 地図画面を閉じた時にタブ記憶もリセットする。 */
    public void clearOnMapClose() {
        tab = ShareText.Tab.EXPORT;
    }

    /** 接続を離れた時にすべて捨てる。 */
    public void clearOnDisconnect() {
        tab = ShareText.Tab.EXPORT;
        exportScope = ShareText.ExportScope.VISIBLE;
        exported = null;
        exportMessage = null;
        importInput = "";
        preview = null;
        importHint = null;
        importBottomError = null;
        importedCount = 0;
        importUndone = false;
        codesMessage = null;
        selectedCode = null;
        codeScroll = 0;
        busy = false;
        busyAction = "";
    }
}
