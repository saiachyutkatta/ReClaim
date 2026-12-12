package com.reclaim.app.ui;

import android.animation.ObjectAnimator;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.reclaim.app.MainActivity;
import com.reclaim.app.R;
import com.reclaim.app.adapter.ReportAdapter;
import com.reclaim.app.chat.ChatInboxActivity;
import com.reclaim.app.model.ItemReport;
import com.reclaim.app.report.ReportFormActivity;
import com.reclaim.app.report.ReportRepository;
import com.reclaim.app.util.MatchingEngine;
import com.reclaim.app.util.MatchingEngine.Match;
import com.reclaim.app.util.UiAnimations;

import java.util.ArrayList;
import java.util.List;

/**
 * Home: brand header, forest gradient hero banner with LOST/FOUND entry points,
 * quick category shortcuts, intelligent potential matches, and live community feed.
 */
public class HomeFragment extends Fragment {

    private final List<ItemReport> allReports = new ArrayList<>();

    private ReportRepository.Subscription communitySubscription;

    private ReportAdapter adapter;
    private ReportAdapter matchesAdapter;
    private RecyclerView matchesList;
    private View matchesTitle;
    private EditText searchInput;
    private View emptyState;
    private LinearLayout categoryRow;
    private ObjectAnimator liveDotPulse;

    @Nullable
    private ItemReport.Status statusFilter;
    private String query = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        emptyState = view.findViewById(R.id.home_empty_state);
        searchInput = view.findViewById(R.id.home_search_input);
        matchesList = view.findViewById(R.id.home_matches_list);
        matchesTitle = view.findViewById(R.id.home_matches_title);
        categoryRow = view.findViewById(R.id.home_category_row);

        // Staggered entrance animation for top sections
        UiAnimations.animateEntranceStagger(
                view.findViewById(R.id.home_header),
                view.findViewById(R.id.home_hero_card),
                view.findViewById(R.id.home_search_card),
                view.findViewById(R.id.home_categories_section)
        );

        View liveDot = view.findViewById(R.id.home_live_dot);
        if (liveDot != null) {
            liveDotPulse = UiAnimations.startSubtlePulse(liveDot, 0.35f, 1.25f);
        }

        setUpFeed(view);
        setUpMatches(view);
        setUpCategories(view);
        setUpFilters(view);
        setUpActions(view);

        if (ReportRepository.isAvailable(requireContext())) {
            communitySubscription = ReportRepository.observeCommunity(requireContext(),
                    new ReportRepository.ListCallback() {
                        @Override
                        public void onData(@NonNull List<ItemReport> reports) {
                            allReports.clear();
                            allReports.addAll(reports);
                            applyFilters();
                            refreshMatches();
                        }

                        @Override
                        public void onError(@NonNull String message) {
                            if (allReports.isEmpty()) {
                                allReports.clear();
                                applyFilters();
                            }
                        }
                    });
        } else {
            allReports.clear();
            applyFilters();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (liveDotPulse != null) {
            liveDotPulse.cancel();
            liveDotPulse = null;
        }
        if (communitySubscription != null) {
            communitySubscription.cancel();
            communitySubscription = null;
        }
    }

    // ================================================================
    // Wiring
    // ================================================================

    private void setUpFeed(@NonNull View view) {
        RecyclerView list = view.findViewById(R.id.home_list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new ReportAdapter(this::openDetail);
        list.setAdapter(adapter);
    }

    private void setUpFilters(@NonNull View view) {
        ChipGroup group = (ChipGroup) view.findViewById(R.id.home_chip_all).getParent();
        group.setOnCheckedStateChangeListener((chipGroup, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            statusFilter = statusForChip(checkedIds.get(0));
            applyFilters();
        });
    }

    private void setUpActions(@NonNull View view) {
        MaterialButton reportLost = view.findViewById(R.id.btn_report_lost);
        UiAnimations.applyPressFeedback(reportLost, 0.96f);
        reportLost.setOnClickListener(v -> startActivity(
                ReportFormActivity.newIntent(requireContext(), "LOST")));

        MaterialButton reportFound = view.findViewById(R.id.btn_report_found);
        UiAnimations.applyPressFeedback(reportFound, 0.96f);
        reportFound.setOnClickListener(v -> startActivity(
                ReportFormActivity.newIntent(requireContext(), "FOUND")));

        MaterialButton seeAll = view.findViewById(R.id.home_see_all);
        seeAll.setOnClickListener(v -> openExplore(searchInput.getText().toString()));

        searchInput.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            public void afterTextChanged(Editable editable) {
                query = editable == null ? "" : editable.toString();
                applyFilters();
            }
        });
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            openExplore(searchInput.getText().toString());
            return true;
        });

        View searchGo = view.findViewById(R.id.home_search_go);
        UiAnimations.applyPressFeedback(searchGo, 0.92f);
        searchGo.setOnClickListener(v -> openExplore(searchInput.getText().toString()));

        View messagesBtn = view.findViewById(R.id.home_messages_btn);
        if (messagesBtn != null) {
            UiAnimations.applyPressFeedback(messagesBtn, 0.92f);
            messagesBtn.setOnClickListener(v ->
                    startActivity(ChatInboxActivity.newIntent(requireContext())));
        }

        FrameLayout avatar = view.findViewById(R.id.home_avatar);
        UiAnimations.applyPressFeedback(avatar, 0.92f);
        avatar.setOnClickListener(v -> activity().openProfile());
    }

    // ================================================================
    // Filtering & sections
    // ================================================================

    private void setUpMatches(@NonNull View view) {
        matchesList.setLayoutManager(new LinearLayoutManager(requireContext()));
        matchesAdapter = new ReportAdapter(this::openDetail);
        matchesList.setAdapter(matchesAdapter);
    }

    private void setUpCategories(@NonNull View view) {
        String[] categories = {"Electronics", "Bags", "Keys", "Books", "Clothing", "Other"};
        float density = getResources().getDisplayMetrics().density;
        for (String c : categories) {
            MaterialButton btn = new MaterialButton(requireContext(), null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btn.setText(c);
            btn.setAllCaps(false);
            btn.setTextSize(13f);
            btn.setTextColor(ContextCompat.getColor(requireContext(), R.color.forest_primary));
            btn.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.white));
            btn.setStrokeColorResource(R.color.border_soft);
            btn.setStrokeWidth(Math.round(1 * density));
            btn.setCornerRadius(Math.round(100 * density));
            btn.setMinHeight(Math.round(38 * density));
            btn.setInsetTop(0);
            btn.setInsetBottom(0);
            btn.setPadding(Math.round(16 * density), 0, Math.round(16 * density), 0);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(Math.round(8 * density));
            btn.setLayoutParams(lp);
            UiAnimations.applyPressFeedback(btn, 0.95f);
            btn.setOnClickListener(v -> openExplore(c));
            categoryRow.addView(btn);
        }
    }

    private void refreshMatches() {
        List<Match> matches = MatchingEngine.findMatches(allReports, 3);
        List<ItemReport> visible = new ArrayList<>();
        for (Match m : matches) visible.add(m.lost);
        matchesAdapter.submit(visible);
        int vis = matches.isEmpty() ? View.GONE : View.VISIBLE;
        matchesTitle.setVisibility(vis);
        matchesList.setVisibility(vis);
    }

    private void applyFilters() {
        List<ItemReport> visible = new ArrayList<>();
        for (ItemReport report : allReports) {
            boolean statusMatches = statusFilter == null || report.getStatus() == statusFilter;
            if (statusMatches && report.matchesQuery(query)) {
                visible.add(report);
            }
        }
        adapter.submit(visible);
        emptyState.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
        refreshMatches();
    }

    @Nullable
    private static ItemReport.Status statusForChip(int chipId) {
        if (chipId == R.id.home_chip_lost) {
            return ItemReport.Status.LOST;
        }
        if (chipId == R.id.home_chip_found) {
            return ItemReport.Status.FOUND;
        }
        return null;
    }

    // ================================================================
    // Navigation
    // ================================================================

    private void openDetail(@NonNull ItemReport report) {
        activity().openReportDetail(report);
    }

    private void openExplore(@NonNull String query) {
        activity().openExploreWithQuery(query);
    }

    @NonNull
    private MainActivity activity() {
        return (MainActivity) requireActivity();
    }

    private abstract static class SimpleTextWatcher implements TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }
    }
}
