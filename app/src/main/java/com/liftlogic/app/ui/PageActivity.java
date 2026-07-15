package com.liftlogic.app.ui;

import android.os.Bundle;
import android.widget.LinearLayout;

import androidx.annotation.StringRes;

import com.liftlogic.app.R;

/** A plain screen under a tab: a back arrow, a title and rows that are drawn again on every return. */
abstract class PageActivity extends BaseActivity {
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireData()) {
            return;
        }
        setContentView(R.layout.activity_page);
        setUpToolbar(title(), true);
        SystemBars.padBottomWithKeyboard(findViewById(R.id.pageScroll));
        content = findViewById(R.id.pageContent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        redraw();
    }

    /** Something deleted on another screen came back. */
    @Override
    void onRestored() {
        redraw();
    }

    final void redraw() {
        if (content != null) {
            content.removeAllViews();
            draw(content);
        }
    }

    @StringRes
    abstract int title();

    /** Adds the rows. The content is empty before every call. */
    abstract void draw(LinearLayout content);
}
