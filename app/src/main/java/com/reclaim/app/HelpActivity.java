package com.reclaim.app;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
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
import java.util.Locale;

public class HelpActivity extends AppCompatActivity {

    static class Faq {
        final String cat;
        final String q;
        final String a;

        Faq(String cat, String q, String a) {
            this.cat = cat;
            this.q = q;
            this.a = a;
        }
    }

    private final List<Faq> all = new ArrayList<>();
    private LinearLayout container;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_help);
        applyEdgeToEdgeInsets();

        container = findViewById(R.id.help_container);
        EditText search = findViewById(R.id.help_search);
        findViewById(R.id.help_back).setOnClickListener(v -> finish());

        buildFaqs();
        render(all);

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {
            }

            public void onTextChanged(CharSequence s, int st, int b, int c) {
                filter(s.toString());
            }

            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void applyEdgeToEdgeInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        View root = findViewById(R.id.help_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(getWindow(), root);
        controller.setAppearanceLightStatusBars(true);
        controller.setAppearanceLightNavigationBars(true);
    }

    private void buildFaqs() {
        add("Getting Started", "What is ReClaim?", "ReClaim is a lost and found app. Report lost or found items and browse community reports.");
        add("Getting Started", "How do I use ReClaim?", "Use Home to search and report. Explore to browse. My Reports for your submissions.");
        add("Getting Started", "How do I find a lost item?", "Search by name or category on Home/Explore. Check potential matches.");
        add("Lost & Found Reports", "How do I report a lost item?", "Tap Report Lost on Home, fill details, add photo, submit.");
        add("Lost & Found Reports", "How do I report a found item?", "Tap Report Found on Home and complete the form.");
        add("Lost & Found Reports", "What information should I provide?", "Item name, category, description, location, date, photo.");
        add("Lost & Found Reports", "How do I upload a photo?", "In the form, tap the photo area to capture or select an image.");
        add("Lost & Found Reports", "Can I edit or delete my report?", "Edit/delete are available from item details for your own reports.");
        add("Lost & Found Reports", "Where can I see my submitted reports?", "Open My Reports.");
        add("Search & Matching", "How do I search?", "Type in the search bar; results filter live.");
        add("Search & Matching", "How do category filters work?", "Tap category chips to filter reports.");
        add("Search & Matching", "What are potential matches?", "Suggestions based on category, name, description, location and date.");
        add("Search & Matching", "Why no matches?", "No similar reports yet. Try broader terms.");
        add("Search & Matching", "Does a potential match mean found?", "No, it is only a suggestion.");
        add("Communication", "How do I contact another user?", "Request private chat from item details.");
        add("Communication", "How does chat work?", "Chat unlocks after the report owner accepts your request.");
        add("Communication", "Can I share personal contact details?", "Avoid sharing sensitive info in chat.");
        add("Account & Privacy", "How do I create an account?", "Use Create Account on login screen.");
        add("Account & Privacy", "How do I sign out?", "Profile row signs out when signed in.");
        add("Account & Privacy", "Who can see my reports?", "Reports are community-visible.");
        add("Account & Privacy", "How is my information handled?", "Email stays in auth; alias is public.");
        add("Troubleshooting", "I cannot upload a photo.", "Check camera permission and image size under 8MB.");
        add("Troubleshooting", "My report is not appearing.", "Ensure Firebase is configured and you are online.");
        add("Troubleshooting", "App not loading reports.", "Check network and Firebase configuration.");
        add("Troubleshooting", "I cannot log in.", "Verify email/password and Firebase config.");
        add("Troubleshooting", "Buggy not answering.", "Buggy uses guided responses; try rephrasing.");
    }

    private void add(String cat, String q, String a) {
        all.add(new Faq(cat, q, a));
    }

    private void render(List<Faq> list) {
        container.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        for (Faq f : list) {
            View card = inflater.inflate(R.layout.item_expandable_card, container, false);
            TextView tag = card.findViewById(R.id.exp_tag);
            TextView title = card.findViewById(R.id.exp_title);
            TextView body = card.findViewById(R.id.exp_body);
            ImageView chevron = card.findViewById(R.id.exp_chevron);

            tag.setVisibility(View.VISIBLE);
            tag.setText(f.cat);
            title.setText(f.q);
            body.setText(f.a);

            card.setOnClickListener(v -> UiAnimations.toggleExpandable(body, chevron));
            container.addView(card);
        }
    }

    private void filter(String query) {
        if (query.trim().isEmpty()) {
            render(all);
            return;
        }
        List<Faq> filtered = new ArrayList<>();
        String ql = query.toLowerCase(Locale.ROOT);
        for (Faq f : all) {
            if (f.q.toLowerCase(Locale.ROOT).contains(ql)
                    || f.a.toLowerCase(Locale.ROOT).contains(ql)
                    || f.cat.toLowerCase(Locale.ROOT).contains(ql)) {
                filtered.add(f);
            }
        }
        render(filtered);
    }
}
