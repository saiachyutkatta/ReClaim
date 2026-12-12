package com.reclaim.app.ui;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.reclaim.app.R;
import com.reclaim.app.auth.AuthManager;
import com.reclaim.app.data.ActivityRepository;
import com.reclaim.app.model.ActivityEntry;
import com.reclaim.app.util.UiAnimations;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ActivityFragment extends Fragment {
    private ActivityRepository repo;
    private String filter = "All";
    private LinearLayout list;
    private View emptyState;
    private TextView empty;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_activity, container, false);
        repo = new ActivityRepository(requireContext());
        list = v.findViewById(R.id.activity_list);
        emptyState = v.findViewById(R.id.activity_empty_state);
        empty = v.findViewById(R.id.empty);

        String[] filters = {"All", "Reports", "Chats", "Matches", "Account"};
        ChipGroup chips = v.findViewById(R.id.chips);
        for (int i = 0; i < filters.length; i++) {
            String f = filters[i];
            Chip chip = new Chip(requireContext());
            chip.setId(View.generateViewId());
            chip.setText(f);
            chip.setCheckable(true);
            chip.setChecked(i == 0);
            chip.setEnsureMinTouchTargetSize(false);
            chip.setOnClickListener(x -> {
                filter = f;
                load();
            });
            chips.addView(chip);
        }
        load();
        return v;
    }

    private void load() {
        list.removeAllViews();
        String uid = AuthManager.get(requireContext()).currentUid();
        if (uid == null) {
            empty.setText("Sign in to see your activity.");
            emptyState.setVisibility(View.VISIBLE);
            return;
        }
        try {
            List<ActivityEntry> entries = repo.forUser(uid, filter);
            if (entries.isEmpty()) {
                empty.setText("No activity yet.");
                emptyState.setVisibility(View.VISIBLE);
                return;
            }
            emptyState.setVisibility(View.GONE);
            SimpleDateFormat fmt = new SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault());
            LayoutInflater inflater = LayoutInflater.from(requireContext());
            for (int i = 0; i < entries.size(); i++) {
                ActivityEntry e = entries.get(i);
                View card = inflater.inflate(R.layout.item_activity, list, false);
                TextView title = card.findViewById(R.id.activity_item_title);
                TextView cat = card.findViewById(R.id.activity_item_category);
                TextView desc = card.findViewById(R.id.activity_item_desc);
                TextView time = card.findViewById(R.id.activity_item_time);
                ImageView icon = card.findViewById(R.id.activity_icon);
                View iconBg = card.findViewById(R.id.activity_icon_bg);

                title.setText(e.title);
                cat.setText(e.type);
                desc.setText(e.description);
                time.setText(fmt.format(new Date(e.timestamp)));

                applyCategoryVisuals(e.type, icon, iconBg);
                list.addView(card);
                UiAnimations.animateCardEntrance(card, i, -1);
            }
        } catch (Exception ex) {
            empty.setText("Could not load activity.");
            emptyState.setVisibility(View.VISIBLE);
        }
    }

    private void applyCategoryVisuals(@Nullable String category, @NonNull ImageView icon, @NonNull View iconBg) {
        String c = category == null ? "" : category.toLowerCase(Locale.ROOT);
        int bgColor = R.color.forest_mist;
        int tintColor = R.color.forest_primary;
        int iconRes = R.drawable.ic_nav_activity;

        if (c.contains("report")) {
            iconRes = R.drawable.ic_nav_reports;
            bgColor = R.color.terracotta_soft;
            tintColor = R.color.terracotta_dark;
        } else if (c.contains("chat")) {
            iconRes = R.drawable.ic_chat;
            bgColor = R.color.found_soft;
            tintColor = R.color.found_emerald;
        } else if (c.contains("match")) {
            iconRes = R.drawable.ic_sparkle;
            bgColor = R.color.amber_soft;
            tintColor = R.color.amber_text;
        } else if (c.contains("account")) {
            iconRes = R.drawable.ic_account;
            bgColor = R.color.forest_mist;
            tintColor = R.color.forest_primary;
        }

        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), tintColor)));
        iconBg.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), bgColor)));
    }

    @Override
    public void onResume() {
        super.onResume();
        if (list != null) load();
    }
}
