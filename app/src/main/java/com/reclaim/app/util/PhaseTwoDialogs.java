package com.reclaim.app.util;

import android.app.Activity;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.reclaim.app.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Every action in Phase 1 that belongs to a later phase funnels through here so
 * the app never pretends to submit a report or save an account.
 */
public final class PhaseTwoDialogs {

    private PhaseTwoDialogs() {
        // Utility class - not instantiable.
    }

    /** Generic "this arrives in Phase 2" dialog. */
    public static void show(@NonNull Activity activity,
                            @StringRes int titleRes,
                            @StringRes int messageRes) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(titleRes)
                .setMessage(messageRes)
                .setPositiveButton(R.string.dialog_got_it, null)
                .create();
        dialog.show();
    }

    public static void showReportLost(@NonNull Activity activity) {
        show(activity, R.string.phase2_title, R.string.phase2_report_lost_body);
    }

    public static void showReportFound(@NonNull Activity activity) {
        show(activity, R.string.phase2_title, R.string.phase2_report_found_body);
    }

    public static void showReportManagement(@NonNull Activity activity) {
        show(activity, R.string.phase2_title, R.string.phase2_detail_body);
    }

    public static void showAccounts(@NonNull Activity activity) {
        show(activity, R.string.phase2_title, R.string.phase2_account_body);
    }

    public static void showPrivacy(@NonNull Activity activity) {
        show(activity, R.string.phase2_title, R.string.phase2_privacy_body);
    }

    public static void showHelp(@NonNull Activity activity) {
        show(activity, R.string.phase2_title, R.string.phase2_help_body);
    }

    public static void showAbout(@NonNull Activity activity) {
        show(activity, R.string.about_title, R.string.about_body);
    }

    public static void showCreateReport(@NonNull Activity activity) {
        show(activity, R.string.phase2_title, R.string.my_reports_banner_body);
    }
}
