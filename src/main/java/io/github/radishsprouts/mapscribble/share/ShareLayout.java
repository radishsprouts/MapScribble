package io.github.radishsprouts.mapscribble.share;

/**
 * 共有の画面（設計書 4.1〜4.6）の寸法と座標。パネル左上が原点。Minecraft に依存しない。
 */
public final class ShareLayout {
    public static final int PANEL_WIDTH = 300;
    public static final int PANEL_HEIGHT = 226;
    public static final int MARGIN = 7;
    public static final int CONTENT_WIDTH = 286;

    // 共通の枠（4.1）
    public static final int TITLE_Y = 7;
    public static final int TAB_Y = 19;
    public static final int TAB_WIDTH = 94;
    public static final int TAB_HEIGHT = 16;
    public static final int TAB_GAP = 2;
    public static final int DONE_X = 100;
    public static final int DONE_Y = 199;
    public static final int DONE_WIDTH = 100;
    public static final int BUTTON_HEIGHT = 20;
    public static final int LINE_HEIGHT = 11;

    // 書き出す（4.2）
    public static final int EXPORT_LABEL_Y = 42;
    public static final int SCOPE_Y = 53;
    public static final int SCOPE_HEIGHT = 44;
    public static final int SCOPE_ROW_HEIGHT = 14;
    public static final int PICK_BUTTON_Y = 101;
    public static final int HALF_BUTTON_WIDTH = 141;
    public static final int RIGHT_HALF_X = 152;
    public static final int PICK_HINT_Y = 107;
    public static final int EXPORT_NOTE1_Y = 126;
    public static final int EXPORT_NOTE2_Y = 137;
    public static final int EXPORT_BUTTON_Y = 150;
    public static final int EXPORT_RESULT_Y = 176;

    // 書き出した後（4.2）
    public static final int EXPORTED_TITLE_Y = 42;
    public static final int CODE_BOX_Y = 54;
    public static final int CODE_BOX_HEIGHT = 38;
    public static final int CODE_TEXT_Y = 65;
    public static final int EXPORTED_BUTTON_Y = 98;
    public static final int EXPORTED_RESULT_Y = 123;
    public static final int EXPORTED_INFO1_Y = 142;
    public static final int EXPORTED_INFO2_Y = 153;
    public static final int EXPORTED_INFO3_Y = 164;

    // 選択の帯（4.3）
    public static final int PICK_BAND_WIDTH = 256;
    public static final int PICK_BAND_HEIGHT = 41;
    public static final int PICK_BAND_LABEL_X = 6;
    public static final int PICK_BAND_LABEL_Y = 7;
    public static final int PICK_BAND_BTN_Y = 21;
    public static final int PICK_BAND_BTN_W = 80;
    public static final int PICK_BAND_BTN_H = 17;
    public static final int PICK_BAND_BTN_GAP = 4;
    public static final int PICK_BAND_BTN_START_X = 3;

    // 同意（4.4）
    public static final int CONSENT_SERVER_Y = 19;
    public static final int CONSENT_ITEMS_Y = 33;
    public static final int CONSENT_LABEL_WIDTH = 66;
    public static final int CONSENT_VALUE_X = 77;
    public static final int CONSENT_VALUE_WIDTH = 216;
    public static final int CONSENT_ITEM_GAP = 4;
    public static final int CONSENT_WARNING_Y = 154;
    public static final int CONSENT_ONCE_Y = 165;
    public static final int CONSENT_MORE_Y = 176;
    public static final int CONSENT_BUTTON_Y = 199;

    // 取り込む（4.5）
    public static final int IMPORT_LABEL_Y = 42;
    public static final int IMPORT_INPUT_Y = 53;
    public static final int IMPORT_INPUT_WIDTH = 174;
    public static final int IMPORT_PREVIEW_BTN_X = 186;
    public static final int IMPORT_PREVIEW_BTN_WIDTH = 107;
    public static final int IMPORT_HINT_Y = 77;
    public static final int IMPORT_PREVIEW_BOX_Y = 98;
    public static final int IMPORT_PREVIEW_BOX_HEIGHT = 60;
    public static final int IMPORT_PREVIEW_TEXT_X = 12;
    public static final int IMPORT_PREVIEW_TEXT_WIDTH = 276;
    public static final int IMPORT_PREVIEW_FIRST_Y = 102;
    public static final int IMPORT_BUTTON_Y = 161;
    public static final int IMPORT_NOTE_Y = 185;
    public static final int IMPORTED_TITLE_Y = 114;
    public static final int IMPORTED_NOTE_Y = 130;

    // 自分のコード（4.6）
    public static final int CODES_LABEL_Y = 42;
    public static final int CODES_LIST_Y = 53;
    public static final int CODES_VISIBLE_ROWS = 6;
    public static final int CODES_ROW_HEIGHT = 14;
    public static final int CODES_LIST_HEIGHT = 86;
    public static final int CODES_RESULT_Y = 143;
    public static final int CODES_BUTTON_Y = 167;
    public static final int CODES_SCROLLBAR_X = 286;
    public static final int CODES_SCROLLBAR_WIDTH = 4;
    public static final int CODES_DIM_X = 76;
    public static final int CODES_DIM_WIDTH = 82;
    public static final int CODES_COUNT_RIGHT_X = 212;
    public static final int CODES_DATE_RIGHT_X = 281;

    private ShareLayout() {
    }

    public static int panelX(int screenWidth) {
        return (screenWidth - PANEL_WIDTH) / 2;
    }

    public static int panelY(int screenHeight) {
        return (screenHeight - PANEL_HEIGHT) / 2;
    }

    public static int tabX(int index) {
        return MARGIN + index * (TAB_WIDTH + TAB_GAP);
    }

    public static int pickBandButtonX(int index) {
        return PICK_BAND_BTN_START_X + index * (PICK_BAND_BTN_W + PICK_BAND_BTN_GAP);
    }
}
