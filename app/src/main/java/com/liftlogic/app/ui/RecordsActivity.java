package com.liftlogic.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.liftlogic.app.R;
import com.liftlogic.app.data.AppData;

import java.util.List;

/**
 * All records in one list, the newest first: those of the workouts and those the user typed. Every row says where
 * it comes from. A typed one opens for editing, one of a workout opens the results of its exercise.
 */
public final class RecordsActivity extends BaseActivity {
    /** Search helps only once there is a real list to search. */
    private static final int SEARCH_FROM = 8;

    private LinearLayout list;
    private EditText search;
    private View searchBox;
    private boolean loadFailed;
    /** Older workouts may arrive while the list is open. */
    private final Runnable historyChanged = this::render;

    static Intent intent(Context context) {
        return new Intent(context, RecordsActivity.class);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireData()) {
            return;
        }
        setContentView(R.layout.activity_page);
        setUpToolbar(R.string.records_title, true);
        padBottom(R.id.pageBar);
        LinearLayout content = findViewById(R.id.pageContent);
        TextInputLayout box = new TextInputLayout(this);
        box.setHint(getString(R.string.gx_search_exercises));
        search = new TextInputEditText(box.getContext());
        search.setSingleLine(true);
        box.addView(search);
        content.addView(box);
        searchBox = box;
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                render();
            }
        });
        list = PageUi.column(this);
        content.addView(list);

        findViewById(R.id.pageBar).setVisibility(View.VISIBLE);
        MaterialButton add = findViewById(R.id.pageAction);
        add.setText(R.string.gx_add_record);
        add.setIconResource(R.drawable.ic_add);
        add.setOnClickListener(view -> startActivity(StrengthRecordActivity.create(this)));
    }

    @Override
    protected View snackbarAnchor() {
        return findViewById(R.id.pageBar);
    }

    @Override
    protected void onStart() {
        super.onStart();
        AppData.get().observe(historyChanged);
    }

    @Override
    protected void onStop() {
        AppData.get().unobserve(historyChanged);
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (list != null) {
            render();
            load();
        }
    }

    /** A record that was just deleted came back. */
    @Override
    void onRestored() {
        render();
    }

    private void load() {
        RecordList.load(this, () -> {
            loadFailed = false;
            render();
        }, () -> {
            loadFailed = true;
            render();
        });
    }

    private void render() {
        if (list == null) {
            return;
        }
        list.removeAllViews();
        List<RecordList.Entry> records = RecordList.all(this);
        searchBox.setVisibility(records.size() >= SEARCH_FROM ? View.VISIBLE : View.GONE);
        if (records.size() < SEARCH_FROM && search.length() > 0) {
            search.setText("");
            return; // the empty search draws the list
        }
        // Records of the workouts are on this phone already; only the typed ones can be on their way.
        boolean waiting = AppData.get().strength().cached() == null;
        if (records.isEmpty() && !waiting) {
            EmptyState.add(list, R.drawable.ic_eq_barbell, getString(R.string.gx_records_empty_title),
                    getString(R.string.records_none_note), 0, null);
            return;
        }
        LinearLayout group = Rows.group(list);
        String query = search.getText().toString().trim();
        for (RecordList.Entry record : records) {
            if (record.matches(query)) {
                record.addTo(group, true);
            }
        }
        if (group.getChildCount() == 0) {
            list.removeView(group);
            if (!waiting) {
                note(R.string.gx_no_results_title);
            }
        }
        if (waiting && loadFailed) {
            // A persistent problem is written here, with one way to recover.
            note(R.string.gx_records_failed);
            list.addView(PageUi.action(this, getString(R.string.gx_retry), false, this::load));
        } else if (waiting) {
            note(R.string.gx_records_loading);
        }
        note(R.string.gx_records_separate);
        if (AppData.get().historyMayBeIncomplete()) {
            note(R.string.rd_records_limited);
        }
    }

    private void note(int text) {
        list.addView(PageUi.text(this, getString(text), R.style.Text_Secondary));
    }
}
