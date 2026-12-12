package com.reclaim.app;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.reclaim.app.auth.AuthManager;
import com.reclaim.app.auth.LoginActivity;
import com.reclaim.app.auth.RegisterActivity;
import com.reclaim.app.model.ItemReport;
import com.reclaim.app.report.ReportFormActivity;
import com.reclaim.app.ui.ActivityFragment;
import com.reclaim.app.ui.ExploreFragment;
import com.reclaim.app.ui.HomeFragment;
import com.reclaim.app.ui.MyReportsFragment;
import com.reclaim.app.ui.ProfileFragment;
import com.reclaim.app.util.BuggyChatAdapter;
import com.reclaim.app.util.BuggyMessage;
import com.reclaim.app.util.BuggyResponder;
import com.reclaim.app.util.UiAnimations;

/**
 * Main app shell owning the shared bottom navigation and swapping the five
 * top-level fragments while preserving scroll position and filter state.
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG_HOME = "home";
    private static final String TAG_EXPLORE = "explore";
    private static final String TAG_REPORTS = "reports";
    private static final String TAG_ACTIVITY = "activity";
    private static final String TAG_PROFILE = "profile";

    private static final String STATE_CURRENT_TAG = "state_current_tag";

    private BottomNavigationView bottomNav;
    private String currentTag = TAG_HOME;
    private ObjectAnimator buggyBobAnimator;
    private boolean welcomeDialogShown = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applyEdgeToEdgeInsets();

        View root = findViewById(R.id.main_root);
        if (UiAnimations.animationsEnabled(this)) {
            root.setAlpha(0f);
            root.animate()
                    .alpha(1f)
                    .setDuration(260L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }

        bottomNav = findViewById(R.id.bottom_nav);

        FloatingActionButton buggy = findViewById(R.id.buggy_fab);
        buggy.setClickable(true);
        buggy.setFocusable(true);
        buggy.bringToFront();
        UiAnimations.applyPressFeedback(buggy, 0.92f);
        buggy.setOnClickListener(v -> { android.util.Log.e("ReClaimBuggy", "FAB clicked"); showBuggyDialog(); });

        if (UiAnimations.animationsEnabled(this)) {
            float bobPx = 5f * getResources().getDisplayMetrics().density;
            buggyBobAnimator = ObjectAnimator.ofFloat(buggy, View.TRANSLATION_Y, 0f, -bobPx, 0f);
            buggyBobAnimator.setDuration(2400L);
            buggyBobAnimator.setRepeatCount(ValueAnimator.INFINITE);
            buggyBobAnimator.setInterpolator(new DecelerateInterpolator());
            buggyBobAnimator.start();
        }

        currentTag = savedInstanceState != null
                ? savedInstanceState.getString(STATE_CURRENT_TAG, TAG_HOME)
                : TAG_HOME;

        // Select before attaching the listener so restoring state does not re-add fragments.
        bottomNav.setSelectedItemId(menuIdFor(currentTag));
        bottomNav.setOnItemSelectedListener(item -> {
            String tag = tagFor(item.getItemId());
            BuggyResponder.setScreen(tag);
            if (!tag.equals(currentTag)) {
                View icon = bottomNav.findViewById(item.getItemId());
                if (icon != null && UiAnimations.animationsEnabled(this)) {
                    icon.animate()
                            .scaleX(1.12f)
                            .scaleY(1.12f)
                            .setDuration(110L)
                            .withEndAction(() -> icon.animate()
                                    .scaleX(1f)
                                    .scaleY(1f)
                                    .setDuration(150L)
                                    .setInterpolator(new OvershootInterpolator(1.4f))
                                    .start())
                            .start();
                }
                android.util.Log.d("ReClaimNav", "selected menuId=" + item.getItemId() + " tag=" + tag);
                showTab(item.getItemId(), tag, null);
            }
            return true;
        });

        if (savedInstanceState == null) {
            showTab(R.id.nav_home, TAG_HOME, new HomeFragment());
        }

        registerBackNavigation();

        // Welcome popup for logged-out users (once per fresh launch), only after auth state is known.
        FirebaseAuth auth = AuthManager.get(this).auth();
        if (auth != null) {
            auth.addAuthStateListener(firebaseAuth -> {
                if (firebaseAuth.getCurrentUser() == null && !isFinishing() && !isDestroyed() && !welcomeDialogShown) {
                    welcomeDialogShown = true;
                    showWelcomeDialog();
                }
            });
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_CURRENT_TAG, currentTag);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (buggyBobAnimator != null) {
            buggyBobAnimator.cancel();
            buggyBobAnimator = null;
        }
    }

    private void showWelcomeDialog() {
        View view = getLayoutInflater().inflate(R.layout.dialog_welcome, null);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(view)
                .setCancelable(false)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        View btnSignIn = view.findViewById(R.id.welcome_btn_signin);
        View btnRegister = view.findViewById(R.id.welcome_btn_register);
        View btnGuest = view.findViewById(R.id.welcome_btn_guest);

        UiAnimations.applyPressFeedback(btnSignIn);
        UiAnimations.applyPressFeedback(btnRegister);

        btnSignIn.setOnClickListener(v -> {
            dialog.dismiss();
            startActivity(LoginActivity.newIntent(this, null));
        });
        btnRegister.setOnClickListener(v -> {
            dialog.dismiss();
            startActivity(new Intent(this, RegisterActivity.class));
        });
        btnGuest.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
    }

    // ================================================================
    // Public entry points used by the fragments
    // ================================================================

    private void showBuggyDialog() {
        android.util.Log.e("ReClaimBuggy", "showBuggyDialog");
        android.util.Log.e("ReClaimBuggy", "before inflate");
        View view = getLayoutInflater().inflate(R.layout.dialog_buggy_chat, null);
        android.util.Log.e("ReClaimBuggy", "after inflate view=" + (view==null?"null":view.getClass().getName()));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(view)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        RecyclerView recycler = view.findViewById(R.id.chat_recycler);
        BuggyChatAdapter adapter = new BuggyChatAdapter();
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        adapter.add(new BuggyMessage("Hey! I'm Buggy, your ReClaim guide. Ask me anything about finding or reporting lost items!", false));

        EditText input = view.findViewById(R.id.input);
        ProgressBar typing = view.findViewById(R.id.typing);
        TextView typingLabel = view.findViewById(R.id.typing_label);
        Handler mainHandler = new Handler(Looper.getMainLooper());

        Runnable send = () -> {
            String q = input.getText().toString().trim();
            if (q.isEmpty()) return;
            adapter.add(new BuggyMessage(q, true));
            input.setText("");
            recycler.smoothScrollToPosition(adapter.getItemCount() - 1);
            typing.setVisibility(View.VISIBLE);
            if (typingLabel != null) typingLabel.setVisibility(View.VISIBLE);
            mainHandler.postDelayed(() -> {
                if (!dialog.isShowing()) return;
                typing.setVisibility(View.GONE);
                if (typingLabel != null) typingLabel.setVisibility(View.GONE);
                adapter.add(new BuggyMessage(BuggyResponder.respond(q), false));
                recycler.smoothScrollToPosition(adapter.getItemCount() - 1);
            }, 380L);
        };

        View sendBtn = view.findViewById(R.id.send_btn);
        UiAnimations.applyPressFeedback(sendBtn, 0.94f);
        sendBtn.setOnClickListener(v -> send.run());
        input.setOnEditorActionListener((v, actionId, event) -> {
            send.run();
            return true;
        });

        view.findViewById(R.id.close_btn).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.q_find).setOnClickListener(v -> {
            dialog.dismiss();
            openExploreWithQuery("");
        });
        view.findViewById(R.id.q_lost).setOnClickListener(v -> {
            dialog.dismiss();
            startActivity(ReportFormActivity.newIntent(this, "LOST"));
        });
        view.findViewById(R.id.q_found).setOnClickListener(v -> {
            dialog.dismiss();
            startActivity(ReportFormActivity.newIntent(this, "FOUND"));
        });
        view.findViewById(R.id.q_reports).setOnClickListener(v -> {
            dialog.dismiss();
            showTab(R.id.nav_my_reports, TAG_REPORTS, null);
        });
        view.findViewById(R.id.q_matches).setOnClickListener(v -> {
            dialog.dismiss();
            openExploreWithQuery("");
        });

        android.util.Log.e("ReClaimBuggy", "before show");
        dialog.show();
        android.util.Log.e("ReClaimBuggy", "after show isShowing=" + dialog.isShowing());
        if (dialog.getWindow() != null) {
            dialog.getWindow().setGravity(android.view.Gravity.CENTER);
            dialog.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        android.util.Log.e("ReClaimBuggy", "dialog window=" + (dialog.getWindow()==null?"null":dialog.getWindow().getAttributes().width + "x" + dialog.getWindow().getAttributes().height));
        android.util.Log.e("ReClaimBuggy", "content view=" + (dialog.getWindow().getDecorView()==null?"null":dialog.getWindow().getDecorView().getWidth() + "x" + dialog.getWindow().getDecorView().getHeight()));
    }

    public void openExploreWithQuery(@Nullable String query) {
        FragmentManager manager = getSupportFragmentManager();
        ExploreFragment explore = (ExploreFragment) manager.findFragmentByTag(TAG_EXPLORE);
        if (explore == null) {
            explore = ExploreFragment.newInstance(query);
            showTab(R.id.nav_explore, TAG_EXPLORE, explore);
        } else {
            showTab(R.id.nav_explore, TAG_EXPLORE, null);
            explore.applyExternalQuery(query);
        }
    }

    /** Opens the read-only preview/detail screen for a report card. */
    public void openReportDetail(@NonNull ItemReport report) {
        startActivity(ReportDetailActivity.newIntent(this, report));
    }

    /** Jump to the Profile destination from the Home header avatar. */
    public void openProfile() {
        showTab(R.id.nav_profile, TAG_PROFILE, null);
    }

    // ================================================================
    // Fragment plumbing
    // ================================================================

    private void showTab(@IdRes int menuId, @NonNull String tag, @Nullable Fragment fragment) {
        FragmentManager manager = getSupportFragmentManager();
        Fragment target = fragment != null ? fragment : manager.findFragmentByTag(tag);
        if (target == null) {
            target = createFragment(tag);
        }

        FragmentTransaction transaction = manager.beginTransaction().setReorderingAllowed(true);
        if (UiAnimations.animationsEnabled(this) && !tag.equals(currentTag)) {
            transaction.setCustomAnimations(R.anim.fade_in, android.R.anim.fade_out);
        }
        if (!target.isAdded()) {
            transaction.add(R.id.fragment_container, target, tag);
        } else {
            transaction.show(target);
        }
        for (Fragment existing : manager.getFragments()) {
            if (existing != target && !existing.isHidden()) {
                transaction.hide(existing);
            }
        }
        transaction.commit();
        android.util.Log.d("ReClaimNav", "showTab tag=" + tag + " target=" + target.getClass().getName());

        currentTag = tag;
        if (bottomNav.getSelectedItemId() != menuId) {
            bottomNav.setSelectedItemId(menuId);
        }
    }

    @NonNull
    private Fragment createFragment(@NonNull String tag) {
        switch (tag) {
            case TAG_EXPLORE:
                return new ExploreFragment();
            case TAG_REPORTS:
                return new MyReportsFragment();
            case TAG_ACTIVITY:
                return new ActivityFragment();
            case TAG_PROFILE:
                return new ProfileFragment();
            case TAG_HOME:
            default:
                return new HomeFragment();
        }
    }

    private static String tagFor(@IdRes int menuId) {
        if (menuId == R.id.nav_explore) {
            return TAG_EXPLORE;
        }
        if (menuId == R.id.nav_my_reports) {
            return TAG_REPORTS;
        }
        if (menuId == R.id.nav_activity) {
            return TAG_ACTIVITY;
        }
        if (menuId == R.id.nav_profile) {
            return TAG_PROFILE;
        }
        return TAG_HOME;
    }

    private static int menuIdFor(@NonNull String tag) {
        switch (tag) {
            case TAG_EXPLORE:
                return R.id.nav_explore;
            case TAG_REPORTS:
                return R.id.nav_my_reports;
            case TAG_ACTIVITY:
                return R.id.nav_activity;
            case TAG_PROFILE:
                return R.id.nav_profile;
            case TAG_HOME:
            default:
                return R.id.nav_home;
        }
    }

    private void registerBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!TAG_HOME.equals(currentTag)) {
                    showTab(R.id.nav_home, TAG_HOME, null);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    /** Draws behind the system bars and keeps content clear of them. */
    private void applyEdgeToEdgeInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        final View root = findViewById(R.id.main_root);
        final View navigation = findViewById(R.id.bottom_nav);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, 0);
            navigation.setPadding(0, 0, 0, bars.bottom);
            return insets;
        });

        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(getWindow(), root);
        controller.setAppearanceLightStatusBars(true);
        controller.setAppearanceLightNavigationBars(true);
    }
}
