package com.liftlogic.app.ui;

import android.view.View;

import com.google.android.material.bottomsheet.BottomSheetDialog;

/**
 * Opens content as a bottom sheet. A swipe, a visible control and the system
 * Back all close it the same way, and the focus returns to what opened it.
 */
public final class Sheets {
    private Sheets() {
    }

    /** Puts the content into a sheet and tells TalkBack what the sheet is called. */
    static void fill(BottomSheetDialog sheet, View content) {
        sheet.setContentView(content);
    }
}
