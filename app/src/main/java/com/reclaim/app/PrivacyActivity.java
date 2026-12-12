package com.reclaim.app;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.reclaim.app.util.UiAnimations;

import java.util.ArrayList;
import java.util.List;

public class PrivacyActivity extends AppCompatActivity {

    static class Section {
        final String title;
        final String body;

        Section(String t, String b) {
            title = t;
            body = b;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_privacy);
        applyEdgeToEdgeInsets();

        findViewById(R.id.privacy_back).setOnClickListener(v -> finish());
        LinearLayout container = findViewById(R.id.privacy_container);

        List<Section> sections = new ArrayList<>();
        sections.add(new Section("Privacy overview", "ReClaim stores reports in Firebase Realtime Database. Reports are community-visible so community members can help return lost belongings."));
        sections.add(new Section("Information collected", "Account email via Firebase Auth; report details you submit; optional item photos hosted via Cloudinary."));
        sections.add(new Section("Profile information", "Only your chosen display alias is visible on reports and chats. Your email address stays private."));
        sections.add(new Section("Report information", "Lost and found reports are visible to authenticated users."));
        sections.add(new Section("Photos and camera", "Camera permission captures report photos when you choose to take one; avoid uploading visible ID numbers or sensitive info."));
        sections.add(new Section("Search and matching", "Potential matching compares category, name, description keywords, location, and date."));
        sections.add(new Section("Chat privacy", "Private conversations only open after a chat request is accepted between the two participants."));
        sections.add(new Section("Backend handling", "Authentication and database sync run on Firebase; uploaded images are delivered via Cloudinary."));
        sections.add(new Section("Account security", "Sign in with email and password; you can update your alias or sign out anytime from Profile."));
        sections.add(new Section("Data retention", "Your reports remain listed until you delete them from Report Details."));
        sections.add(new Section("Safety controls", "You can close a conversation, block a user, or report abuse directly inside any chat."));

        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < sections.size(); i++) {
            Section s = sections.get(i);
            View card = inflater.inflate(R.layout.item_expandable_card, container, false);
            TextView title = card.findViewById(R.id.exp_title);
            TextView body = card.findViewById(R.id.exp_body);
            ImageView chevron = card.findViewById(R.id.exp_chevron);

            title.setText(s.title);
            body.setText(s.body);
            if (i == 0) {
                body.setVisibility(View.VISIBLE);
                chevron.setRotation(180f);
            }

            card.setOnClickListener(v -> UiAnimations.toggleExpandable(body, chevron));
            container.addView(card);
        }
    }

    private void applyEdgeToEdgeInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        View root = findViewById(R.id.privacy_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(getWindow(), root);
        controller.setAppearanceLightStatusBars(true);
        controller.setAppearanceLightNavigationBars(true);
    }
}
