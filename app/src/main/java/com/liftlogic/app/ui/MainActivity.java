package com.liftlogic.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.recyclerview.widget.RecyclerView;

import com.liftlogic.app.R;
import com.liftlogic.app.background.DailyCheckWorker;
import com.liftlogic.app.background.ReminderScheduler;
import com.liftlogic.app.core.engine.RestClock;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.ProfilePhotoStore;
import com.liftlogic.app.data.RestStore;
import com.liftlogic.app.ui.views.GlassTabBar;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The main screen: a header with a meaningful heading and the account avatar,
 * four tabs at the bottom (Today, Plan, Progress, Coach), and a fragment for
 * the selected tab in the middle. The avatar opens the account.
 * <p>
 * The four fragments are created once and then shown or hidden, so a tab
 * keeps its scroll position and its state (also the Coach draft) when the
 * user comes back to it.
 */
public class MainActivity extends BaseActivity implements HeaderHost {

    /** Which tab to open, as the id of its menu item. */
    public static final String EXTRA_TAB = "tab";
    private static final String KEY_TAB = "tab";
    private static final int[] TABS = {R.id.nav_today, R.id.nav_plan, R.id.nav_progress, R.id.nav_coach};

    /** Back on any other tab goes to Today first. On Today the system handles back. */
    private final OnBackPressedCallback backToToday = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            navigation.select(R.id.nav_today, true);
        }
    };

    private GlassTabBar navigation;
    private View bottomStack;
    private int imeHeight;
    /** The scrolling views of the tabs with their own bottom padding, so content clears the bar. */
    private final Map<View, Integer> insetViews = new WeakHashMap<>();
    private TextView headerTitle;
    private TextView headerSubtitle;
    private View headerAvatar;
    private AccountWindow account;
    private final Handler miniHandler = new Handler(Looper.getMainLooper());
    private final Runnable miniTick = new Runnable() {
        public void run() {
            Workout workout = AppData.get().activeWorkout();
            View mini = findViewById(R.id.miniPlayer);
            if (mini == null) {
                return;
            }
            // Today has its own resume card, so the row appears only on the other tabs.
            int wanted = workout == null || currentTab == R.id.nav_today ? View.GONE : View.VISIBLE;
            if (mini.getVisibility() != wanted) {
                mini.setVisibility(wanted);
            }
            if (workout != null) {
                RestStore store = new RestStore(MainActivity.this);
                RestClock clock = store.read();
                long left = clock != null && workout.getId().equals(clock.sessionId) ? store.left(clock) : 0;
                TextView title = findViewById(R.id.miniTitle);
                String name = Formats.sessionName(MainActivity.this, workout);
                if (!name.contentEquals(title.getText())) {
                    title.setText(name);
                    findViewById(R.id.miniReturn).setContentDescription(getString(R.string.rd_resume_named, name));
                }
                Button rest = findViewById(R.id.miniRest);
                rest.setVisibility(left > 0 ? View.VISIBLE : View.GONE);
                String label =
                        Formats.clock((int) Math.ceil(left / 1000.0)) + (clock != null && clock.paused ? getString(
                                R.string.ux_paused) : "");
                if (!rest.getText().toString().equals(label)) {
                    rest.setText(label);
                    rest.setContentDescription(getString(R.string.ux_rest_remaining, label));
                }
                rest.setOnClickListener(v -> RestEditor.show(MainActivity.this, workout));
            }
            miniHandler.postDelayed(this, 500);
        }
    };
    private int currentTab = R.id.nav_today;
    private final Runnable projectionChanged = () -> {
        Fragment visible = getSupportFragmentManager().findFragmentByTag(tag(currentTab));
        if (visible != null && visible.isAdded() && visible.getView() != null) {
            visible.onHiddenChanged(false);
        }
    };

    @Override
    protected void onStart() {
        super.onStart();
        AppData.get().observe(projectionChanged);
        miniHandler.post(miniTick);
        projectionChanged.run();
    }

    @Override
    protected void onStop() {
        AppData.get().unobserve(projectionChanged);
        miniHandler.removeCallbacksAndMessages(null);
        super.onStop();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        getSupportFragmentManager().registerFragmentLifecycleCallbacks(
                new FragmentManager.FragmentLifecycleCallbacks() {
                    @Override
                    public void onFragmentViewCreated(@NonNull FragmentManager manager, @NonNull Fragment fragment,
                            @NonNull View view, Bundle state) {
                        registerInsets(view);
                    }
                }, false);
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        setContentView(R.layout.activity_main);
        SystemBars.padTop(findViewById(R.id.header));
        headerTitle = findViewById(R.id.headerTitle);
        headerSubtitle = findViewById(R.id.headerSubtitle);
        headerAvatar = findViewById(R.id.headerAvatar);
        account = new AccountWindow(this, headerAvatar);
        bindAvatar();

        currentTab = validTab(savedInstanceState == null ? getIntent().getIntExtra(EXTRA_TAB, R.id.nav_today)
                : savedInstanceState.getInt(KEY_TAB, R.id.nav_today));
        findViewById(R.id.miniReturn).setOnClickListener(v -> startActivity(new Intent(this, WorkoutActivity.class)));
        navigation = findViewById(R.id.bottomNav);
        navigation.addTab(R.id.nav_today, R.drawable.ic_today, R.string.tab_today);
        navigation.addTab(R.id.nav_plan, R.drawable.ic_plan, R.string.tab_plan);
        navigation.addTab(R.id.nav_progress, R.drawable.ic_progress, R.string.tab_progress);
        navigation.addTab(R.id.nav_coach, R.drawable.ic_chat, R.string.tab_coach);
        navigation.setBackdrop(findViewById(R.id.fragmentContainer));
        navigation.select(currentTab, false);
        navigation.setListener(this::showTab);
        bottomStack = findViewById(R.id.bottomStack);
        LowScreen.dock(findViewById(R.id.bottomStack));
        bottomStack.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) {
                v.post(this::applyBottomInsets);
            }
        });
        // With the keyboard open the bar steps aside and the list can scroll above the keyboard.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.fragmentContainer),
                (v, insets) -> {
                    imeHeight = insets.isVisible(WindowInsetsCompat.Type.ime())
                            ? insets.getInsets(WindowInsetsCompat.Type.ime()).bottom : 0;
                    bottomStack.setVisibility(imeHeight > 0 ? View.INVISIBLE : View.VISIBLE);
                    applyBottomInsets();
                    return insets;
                });
        // Registered before the first tab is shown, also for tabs restored after a recreation.
        showTab(currentTab);
        getOnBackPressedDispatcher().addCallback(this, backToToday);

        ReminderScheduler.follow(this, AppData.get().getProfile());
        DailyCheckWorker.schedule(this);
        account.restore(savedInstanceState);
        if (savedInstanceState == null) {
            openFriendsIfAsked(getIntent());
            account.openIfAsked(getIntent());
        }
    }

    /** Group was a tab. An intent that still asks for it opens Friends over Today. */
    private void openFriendsIfAsked(Intent intent) {
        if (intent.getIntExtra(EXTRA_TAB, 0) == R.id.nav_group) {
            intent.removeExtra(EXTRA_TAB);
            startActivity(new Intent(this, FriendsActivity.class));
        }
    }

    /**
     * A tab saved by an older version (the former Profile and Group tabs) or an unknown
     * id opens Today, the default root.
     */
    private static int validTab(int id) {
        for (int tab : TABS) {
            if (tab == id) {
                return id;
            }
        }
        return R.id.nav_today;
    }

    /** Another screen asked for a tab, for example with {@code putExtra("tab", R.id.nav_coach)}. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.hasExtra(EXTRA_TAB) && navigation != null) {
            navigation.select(validTab(intent.getIntExtra(EXTRA_TAB, R.id.nav_today)), true);
        }
        if (navigation != null) {
            openFriendsIfAsked(intent);
            account.openIfAsked(intent);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (headerAvatar == null) {
            return;
        }
        // A new photo or name from the account appears at once on every tab.
        bindAvatar();
        account.refreshIfOpen();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_TAB, currentTab);
        if (account != null) {
            account.save(outState);
        }
    }

    @Override
    protected void onDestroy() {
        if (account != null) {
            account.forget();
        }
        super.onDestroy();
    }

    /** The visible tab updates its offline or online state (for example the Coach status row). */
    @Override
    public void onNetworkChanged(boolean online) {
        super.onNetworkChanged(online);
        if (navigation != null) {
            projectionChanged.run();
        }
    }

    private void bindAvatar() {
        String name = AppData.get().getProfile().getName();
        Avatars.bind(this, findViewById(R.id.headerAvatarPhoto), findViewById(R.id.headerAvatarInitials),
                name, ProfilePhotoStore.load(this));
    }

    /** Shows the fragment of the tab. It is created the first time and kept after that. */
    private void showTab(int itemId) {
        FragmentManager manager = getSupportFragmentManager();
        FragmentTransaction transaction = manager.beginTransaction().setReorderingAllowed(true);
        for (int tab : TABS) {
            Fragment other = manager.findFragmentByTag(tag(tab));
            if (other != null && tab != itemId) {
                transaction.hide(other);
            }
        }
        Fragment target = manager.findFragmentByTag(tag(itemId));
        if (target == null) {
            transaction.add(R.id.fragmentContainer, createFragment(itemId), tag(itemId));
        } else {
            transaction.show(target);
        }
        transaction.commit();
        if (target != null && target.getView() != null && itemId != currentTab) {
            Motion.fadeIn(target.getView());
        }

        currentTab = itemId;
        miniHandler.removeCallbacks(miniTick);
        miniHandler.post(miniTick);
        backToToday.setEnabled(itemId != R.id.nav_today);
        // The heading is the name of the tab. The tab may add a line under it.
        setHeader(getString(titleOf(itemId)), itemId == R.id.nav_today ? Formats.today() : null);
    }

    /** Finds what scrolls in a tab, so its last row can always be scrolled above the bar. */
    private void registerInsets(View root) {
        if ("pad_root".equals(root.getTag())) {
            // The tab has its own bottom bar (the Coach composer): the whole column moves up.
            insetViews.put(root, root.getPaddingBottom());
            applyBottomInsets();
            return;
        }
        View scrolling = findScrolling(root);
        if (scrolling != null) {
            insetViews.put(scrolling, scrolling.getPaddingBottom());
            if (scrolling instanceof ViewGroup) {
                ((ViewGroup) scrolling).setClipToPadding(false);
            }
        }
        if (root instanceof FrameLayout) {
            ViewGroup frame = (ViewGroup) root;
            for (int i = 0; i < frame.getChildCount(); i++) {
                View child = frame.getChildAt(i);
                if (child != scrolling) {
                    insetViews.put(child, child.getPaddingBottom());
                }
            }
        }
        applyBottomInsets();
    }

    private static View findScrolling(View root) {
        ArrayDeque<View> queue = new ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            View view = queue.poll();
            if (view instanceof NestedScrollView || view instanceof ScrollView
                    || view instanceof RecyclerView) {
                return view;
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    queue.add(group.getChildAt(i));
                }
            }
        }
        return null;
    }

    private void applyBottomInsets() {
        if (bottomStack == null) {
            return;
        }
        int clearance =
                Math.max(bottomStack.getHeight(), imeHeight) + getResources().getDimensionPixelSize(R.dimen.space_m);
        for (Map.Entry<View, Integer> entry : insetViews.entrySet()) {
            View view = entry.getKey();
            int wanted = entry.getValue() + clearance;
            if (view.getPaddingBottom() != wanted) {
                view.setPaddingRelative(view.getPaddingStart(), view.getPaddingTop(), view.getPaddingEnd(), wanted);
            }
        }
    }

    /** Messages appear above the navigation layer and never cover it. */
    @Override
    protected View snackbarAnchor() {
        return bottomStack;
    }

    private static String tag(int itemId) {
        return "tab:" + itemId;
    }

    private static Fragment createFragment(int itemId) {
        if (itemId == R.id.nav_plan) {
            return new PlanFragment();
        } else if (itemId == R.id.nav_progress) {
            return new ProgressFragment();
        } else if (itemId == R.id.nav_coach) {
            return new CoachFragment();
        }
        return new TodayFragment();
    }

    private static int titleOf(int itemId) {
        return itemId == R.id.nav_plan ? R.string.tab_plan : itemId == R.id.nav_progress ? R.string.tab_progress
                : itemId == R.id.nav_coach ? R.string.tab_coach : R.string.tab_today;
    }

    @Override
    public void setHeader(CharSequence title, CharSequence subtitle) {
        headerTitle.setText(title);
        headerTitle.setVisibility(TextUtils.isEmpty(title) ? View.GONE : View.VISIBLE);
        headerSubtitle.setText(subtitle);
        headerSubtitle.setVisibility(TextUtils.isEmpty(subtitle) ? View.GONE : View.VISIBLE);
    }

    @Override
    public void selectTab(int navigationItemId) {
        navigation.select(navigationItemId, true);
    }
}
