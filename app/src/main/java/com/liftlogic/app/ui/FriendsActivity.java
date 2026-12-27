package com.liftlogic.app.ui;

import android.os.Bundle;
import android.text.TextUtils;

import com.liftlogic.app.R;

/** The group of friends with its table of the week, opened from the account and from Today. */
public class FriendsActivity extends BaseActivity implements HeaderHost {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requireData()) {
            return;
        }
        setContentView(R.layout.activity_friends);
        setUpToolbar(R.string.tab_group, true);
        padBottom(R.id.friendsContainer);
        if (state == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.friendsContainer, new GroupFragment()).commit();
        }
    }

    /** The name of the group is the title. Before there is a group, the screen keeps its own name. */
    @Override
    public void setHeader(CharSequence title, CharSequence subtitle) {
        CharSequence shown = TextUtils.isEmpty(title) ? getString(R.string.tab_group) : title;
        getSupportActionBar().setTitle(shown);
        setTitle(shown);
    }

    @Override
    public void selectTab(int navigationItemId) {
        startActivity(Places.tab(this, navigationItemId));
    }
}
