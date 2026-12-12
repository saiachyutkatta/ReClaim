package com.reclaim.app.util;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.reclaim.app.R;
import com.reclaim.app.model.ItemReport;

import java.util.Locale;

/**
 * Shared presentation rules for report status and category illustrations so
 * Home, Explore, My Reports and detail screens render consistently.
 */
public final class ReportStyler {

    private ReportStyler() {
        // Utility class - not instantiable.
    }

    /** Applies the correct label and colour pair to a status pill. */
    public static void applyStatusPill(@NonNull Context context,
                                       @NonNull TextView pill,
                                       @NonNull ItemReport.Status status) {
        boolean lost = status == ItemReport.Status.LOST;
        @ColorRes int background = lost ? R.color.status_lost_bg : R.color.status_found_bg;
        @ColorRes int foreground = lost ? R.color.status_lost_text : R.color.status_found_text;

        pill.setText(lost ? R.string.filter_lost : R.string.filter_found);
        pill.setBackgroundTintList(
                ColorStateList.valueOf(ContextCompat.getColor(context, background)));
        pill.setTextColor(ContextCompat.getColor(context, foreground));
    }

    /** Tints an item thumbnail tile with the colour assigned to that item. */
    public static void applyThumbnailTile(@NonNull Context context,
                                          @NonNull View tile,
                                          @ColorRes int tileColorRes) {
        tile.setBackgroundTintList(
                ColorStateList.valueOf(ContextCompat.getColor(context, tileColorRes)));
    }

    /** Human readable status word, resolved from resources. */
    @NonNull
    public static String statusLabel(@NonNull Context context, @NonNull ItemReport.Status status) {
        return context.getString(
                status == ItemReport.Status.LOST ? R.string.filter_lost : R.string.filter_found);
    }

    /** Picks a crisp category-matched illustration when a report has no photo. */
    @DrawableRes
    public static int illustrationFor(@Nullable String category, @DrawableRes int fallback) {
        if (category == null) {
            return fallback;
        }
        String key = category.trim().toLowerCase(Locale.ROOT);
        switch (key) {
            case "wallet":
                return R.drawable.ic_item_wallet;
            case "keys":
                return R.drawable.ic_item_keys;
            case "water bottles":
                return R.drawable.ic_item_bottle;
            case "id card":
                return R.drawable.ic_item_idcard;
            case "books":
            case "documents":
                return R.drawable.ic_item_notebook;
            case "electronics":
                return R.drawable.ic_item_earbuds;
            default:
                return fallback != 0 ? fallback : R.drawable.ic_item_placeholder;
        }
    }
}
