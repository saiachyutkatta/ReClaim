package com.reclaim.app.ui;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.reclaim.app.MainActivity;
import com.reclaim.app.R;
import com.reclaim.app.adapter.ReportAdapter;
import com.reclaim.app.report.ReportRepository;
import com.reclaim.app.model.ItemReport;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.List;

/**
 * Explore: the fully searchable, fully filterable view of every demo report.
 * Search, status and category controls all operate on the in-memory data set,
 * so nothing here is decorative.
 */
public class ExploreFragment extends Fragment {

    private static final String ARG_QUERY = "arg_query";

    private final List<ItemReport> allReports = new ArrayList<>();

    private ReportRepository.Subscription communitySubscription;
    private String activeReportUid;
    private com.google.firebase.auth.FirebaseAuth.AuthStateListener authStateListener;

    private ReportAdapter adapter;
    private EditText searchInput;
    private ImageView clearQuery;
    private TextView resultCount;
    private View emptyState;
    private ChipGroup statusGroup;
    private ChipGroup categoryGroup;

    /** Enabled only while a search term is active, so back clears it first. */
    private OnBackPressedCallback clearSearchOnBack;

    @Nullable
    private ItemReport.Status statusFilter;
    @Nullable
    private String categoryFilter;
    @NonNull
    private String query = "";

    /** Query handed over from Home while this fragment was already alive. */
    @Nullable
    private String pendingQuery;

    public static ExploreFragment newInstance(@Nullable String query) {
        ExploreFragment fragment = new ExploreFragment();
        Bundle args = new Bundle();
        args.putString(ARG_QUERY, query == null ? "" : query);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_explore, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        searchInput = view.findViewById(R.id.explore_search_input);
        clearQuery = view.findViewById(R.id.explore_clear_query);
        resultCount = view.findViewById(R.id.explore_result_count);
        emptyState = view.findViewById(R.id.explore_empty_state);
        statusGroup = view.findViewById(R.id.explore_status_group);
        categoryGroup = view.findViewById(R.id.explore_category_group);

        setUpList(view);
        setUpSearch();
        setUpStatusFilter();
        setUpCategoryFilter();
        setUpClearFilters(view);
        registerBackToClearSearch();

        query = initialQuery();
        pendingQuery = null;
        searchInput.setText(query);
        searchInput.setSelection(searchInput.getText().length());

        if (ReportRepository.isAvailable(requireContext())) {
            com.google.firebase.auth.FirebaseAuth auth = com.google.firebase.auth.FirebaseAuth.getInstance();
            authStateListener = firebaseAuth -> {
                if (!isAdded() || getView() == null) return;
                String uid = firebaseAuth.getUid();
                if (uid == null) {
                    if (communitySubscription != null) {
                        communitySubscription.cancel();
                        communitySubscription = null;
                    }
                    activeReportUid = null;
                    return;
                }
                if (uid.equals(activeReportUid) && communitySubscription != null) return;
                if (communitySubscription != null) {
                    communitySubscription.cancel();
                    communitySubscription = null;
                }
                activeReportUid = uid;
                communitySubscription = ReportRepository.observeCommunity(requireContext(),
                        new ReportRepository.ListCallback() {
                            @Override
                            public void onData(@NonNull List<ItemReport> reports) {
                                if (!isAdded() || getView() == null) return;
                                allReports.clear();
                                allReports.addAll(reports);
                                setUpCategoryFilter();
                                applyFilters();
                            }

                            @Override
                            public void onError(@NonNull String message) {
                                if (!isAdded() || getView() == null) return;
                                if (allReports.isEmpty()) {
                                    allReports.clear();
                                    setUpCategoryFilter();
                                    applyFilters();
                                }
                            }
                        });
            };
            auth.addAuthStateListener(authStateListener);
        } else {
            allReports.clear();
            setUpCategoryFilter();
            applyFilters();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (communitySubscription != null) {
            communitySubscription.cancel();
            communitySubscription = null;
            activeReportUid = null;
        }
        if (authStateListener != null) {
            com.google.firebase.auth.FirebaseAuth.getInstance().removeAuthStateListener(authStateListener);
            authStateListener = null;
        }
    }

    // ================================================================
    // Wiring
    // ================================================================

    private void setUpList(@NonNull View view) {
        RecyclerView list = view.findViewById(R.id.explore_list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new ReportAdapter(this::openDetail);
        list.setAdapter(adapter);
    }

    private void setUpSearch() {
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                // Not needed.
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                // Not needed.
            }

            @Override
            public void afterTextChanged(Editable editable) {
                query = editable == null ? "" : editable.toString();
                applyFilters();
            }
        });

        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            hideKeyboard();
            return true;
        });

        clearQuery.setOnClickListener(v -> {
            searchInput.setText("");
            hideKeyboard();
        });
    }

    private void setUpStatusFilter() {
        statusGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            statusFilter = statusForChip(checkedIds.get(0));
            applyFilters();
        });
    }

    /** Category chips are built from the demo data so they never drift apart. */
    private void setUpCategoryFilter() {
        categoryGroup.removeAllViews();
        categoryGroup.addView(createCategoryChip(getString(R.string.category_all), null, true));
        for (String category : com.reclaim.app.util.Categories.all()) {
            categoryGroup.addView(createCategoryChip(category, category, false));
        }
        categoryGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            View checked = group.findViewById(checkedIds.get(0));
            categoryFilter = checked == null ? null : (String) checked.getTag();
            applyFilters();
        });
    }

    private void setUpClearFilters(@NonNull View view) {
        MaterialButton clearFilters = view.findViewById(R.id.explore_clear_filters);
        clearFilters.setOnClickListener(v -> {
            searchInput.setText("");
            statusGroup.check(R.id.explore_status_all);
            if (categoryGroup.getChildCount() > 0) {
                categoryGroup.check(categoryGroup.getChildAt(0).getId());
            }
            hideKeyboard();
        });
    }

    /** First back press clears an active search instead of leaving the screen. */
    private void registerBackToClearSearch() {
        clearSearchOnBack = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                searchInput.setText("");
                hideKeyboard();
            }
        };
        requireActivity().getOnBackPressedDispatcher()
                .addCallback(getViewLifecycleOwner(), clearSearchOnBack);
    }

    // ================================================================
    // Filtering
    // ================================================================

    private void applyFilters() {
        List<ItemReport> visible = new ArrayList<>();
        for (ItemReport report : allReports) {
            boolean statusMatches = statusFilter == null || report.getStatus() == statusFilter;
            boolean categoryMatches = categoryFilter == null
                    || categoryFilter.equals(report.getCategory());
            if (statusMatches && categoryMatches && report.matchesQuery(query)) {
                visible.add(report);
            }
        }

        adapter.submit(visible);

        int count = visible.size();
        resultCount.setText(getResources().getQuantityString(
                R.plurals.explore_result_count, count, count));

        emptyState.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);

        boolean hasQuery = !query.trim().isEmpty();
        clearQuery.setVisibility(hasQuery ? View.VISIBLE : View.GONE);
        if (clearSearchOnBack != null) {
            clearSearchOnBack.setEnabled(hasQuery);
        }
    }

    @Nullable
    private static ItemReport.Status statusForChip(int chipId) {
        if (chipId == R.id.explore_status_lost) {
            return ItemReport.Status.LOST;
        }
        if (chipId == R.id.explore_status_found) {
            return ItemReport.Status.FOUND;
        }
        return null;
    }

    @NonNull
    private Chip createCategoryChip(@NonNull String label,
                                    @Nullable String categoryKey,
                                    boolean checked) {
        Chip chip = new Chip(requireContext());
        chip.setId(View.generateViewId());
        chip.setText(label);
        chip.setCheckable(true);
        chip.setChecked(checked);
        chip.setTag(categoryKey);
        chip.setEnsureMinTouchTargetSize(false);
        return chip;
    }

    @NonNull
    private String initialQuery() {
        if (pendingQuery != null) {
            return pendingQuery;
        }
        Bundle args = getArguments();
        return args == null ? "" : args.getString(ARG_QUERY, "");
    }

    // ================================================================
    // Public API used by MainActivity
    // ================================================================

    /** Applies a query handed over from another screen. */
    public void applyExternalQuery(@Nullable String newQuery) {
        String value = newQuery == null ? "" : newQuery;
        query = value;
        if (searchInput == null) {
            pendingQuery = value;
            return;
        }
        searchInput.setText(value);
        searchInput.setSelection(searchInput.getText().length());
        applyFilters();
    }

    // ================================================================
    // Helpers
    // ================================================================

    private void openDetail(@NonNull ItemReport report) {
        ((MainActivity) requireActivity()).openReportDetail(report);
    }

    private void hideKeyboard() {
        View focused = requireActivity().getCurrentFocus();
        if (focused == null) {
            return;
        }
        InputMethodManager manager =
                (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null) {
            manager.hideSoftInputFromWindow(focused.getWindowToken(), 0);
        }
        focused.clearFocus();
    }
}
