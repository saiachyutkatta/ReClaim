package com.reclaim.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.reclaim.app.MainActivity;
import com.reclaim.app.R;
import com.reclaim.app.adapter.ReportAdapter;
import com.reclaim.app.model.ItemReport;
import com.reclaim.app.report.ReportFormActivity;
import com.reclaim.app.report.ReportRepository;
import com.reclaim.app.util.UiAnimations;

import java.util.List;

/**
 * My Reports: personal report dashboard showing reports created by the signed-in user.
 */
public class MyReportsFragment extends Fragment {

    private ReportRepository.Subscription myReportsSubscription;
    private String activeReportUid;
    private com.google.firebase.auth.FirebaseAuth.AuthStateListener authStateListener;

    private TextView totalCountView;
    private TextView lostCountView;
    private TextView foundCountView;
    private View emptyStateView;
    private TextView emptyBodyView;
    private View tipBannerView;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_my_reports, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        totalCountView = view.findViewById(R.id.my_reports_total_count);
        lostCountView = view.findViewById(R.id.my_reports_lost_count);
        foundCountView = view.findViewById(R.id.my_reports_found_count);
        emptyStateView = view.findViewById(R.id.my_reports_empty_state);
        emptyBodyView = view.findViewById(R.id.my_reports_empty_body);
        tipBannerView = view.findViewById(R.id.my_reports_tip_banner);

        RecyclerView list = view.findViewById(R.id.my_reports_list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        ReportAdapter adapter = new ReportAdapter(this::openDetail);
        list.setAdapter(adapter);

        adapter.setSampleBadgeVisible(false);
        if (ReportRepository.isAvailable(requireContext())) {
            com.google.firebase.auth.FirebaseAuth auth = com.google.firebase.auth.FirebaseAuth.getInstance();
            authStateListener = firebaseAuth -> {
                if (!isAdded() || getView() == null) return;
                String uid = firebaseAuth.getUid();
                if (uid == null) {
                    if (myReportsSubscription != null) {
                        myReportsSubscription.cancel();
                        myReportsSubscription = null;
                    }
                    activeReportUid = null;
                    java.util.List<ItemReport> empty = new java.util.ArrayList<>();
                    adapter.submit(empty);
                    updateDashboard(empty, false);
                    return;
                }
                if (uid.equals(activeReportUid) && myReportsSubscription != null) return;
                if (myReportsSubscription != null) {
                    myReportsSubscription.cancel();
                    myReportsSubscription = null;
                }
                activeReportUid = uid;
                myReportsSubscription = ReportRepository.observeMine(requireContext(), uid,
                        new ReportRepository.ListCallback() {
                            @Override
                            public void onData(@NonNull List<ItemReport> reports) {
                                if (!isAdded() || getView() == null) return;
                                adapter.submit(reports);
                                updateDashboard(reports, true);
                            }

                            @Override
                            public void onError(@NonNull String message) {
                                if (!isAdded() || getView() == null) return;
                                Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                            }
                        });
            };
            auth.addAuthStateListener(authStateListener);
        } else {
            java.util.List<ItemReport> empty = new java.util.ArrayList<>();
            adapter.submit(empty);
            updateDashboard(empty, false);
        }

        MaterialButton createReport = view.findViewById(R.id.my_reports_create_cta);
        UiAnimations.applyPressFeedback(createReport, 0.97f);
        createReport.setOnClickListener(v -> startActivity(
                ReportFormActivity.newIntent(requireContext(), null)));

        UiAnimations.animateEntranceStagger(
                view.findViewById(R.id.my_reports_stats_card),
                createReport
        );
    }

    private void updateDashboard(@NonNull List<ItemReport> reports, boolean signedIn) {
        int total = reports.size();
        int lost = 0;
        int found = 0;
        for (ItemReport report : reports) {
            if (report.isLost()) {
                lost++;
            } else {
                found++;
            }
        }
        if (totalCountView != null) totalCountView.setText(String.valueOf(total));
        if (lostCountView != null) lostCountView.setText(String.valueOf(lost));
        if (foundCountView != null) foundCountView.setText(String.valueOf(found));

        boolean isEmpty = reports.isEmpty();
        if (emptyStateView != null) {
            emptyStateView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        }
        if (tipBannerView != null) {
            tipBannerView.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        }
        if (emptyBodyView != null) {
            emptyBodyView.setText(signedIn
                    ? R.string.my_reports_empty_body
                    : R.string.my_reports_signed_out_body);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (myReportsSubscription != null) {
            myReportsSubscription.cancel();
            myReportsSubscription = null;
            activeReportUid = null;
        }
        if (authStateListener != null) {
            com.google.firebase.auth.FirebaseAuth.getInstance().removeAuthStateListener(authStateListener);
            authStateListener = null;
        }
    }

    private void openDetail(@NonNull ItemReport report) {
        ((MainActivity) requireActivity()).openReportDetail(report);
    }
}
