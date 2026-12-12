package com.reclaim.app;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.reclaim.app.auth.AuthManager;
import com.reclaim.app.auth.LoginActivity;
import com.reclaim.app.chat.ChatRepository;
import com.reclaim.app.model.ItemReport;
import com.reclaim.app.report.ReportFormActivity;
import com.reclaim.app.report.ReportRepository;
import com.reclaim.app.util.ItemImageLoader;
import com.reclaim.app.util.ReportStyler;
import com.reclaim.app.util.UiAnimations;

import java.util.Locale;

/**
 * Full report details screen with photo-led hero, reporter alias, structured
 * metadata, private chat request action, and owner management controls.
 */
public class ReportDetailActivity extends AppCompatActivity {

    private static final String EXTRA_NAME = "extra_name";
    private static final String EXTRA_DESCRIPTION = "extra_description";
    private static final String EXTRA_LOCATION = "extra_location";
    private static final String EXTRA_DATE = "extra_date";
    private static final String EXTRA_CATEGORY = "extra_category";
    private static final String EXTRA_LOST = "extra_lost";
    private static final String EXTRA_ILLUSTRATION = "extra_illustration";
    private static final String EXTRA_IMAGE_URL = "extra_image_url";
    private static final String EXTRA_OWNER_UID = "extra_owner_uid";
    private static final String EXTRA_REPORT_ID = "extra_report_id";
    private static final String EXTRA_OWNER_ALIAS = "extra_owner_alias";

    /** Builds the intent used by every list on every screen. */
    public static Intent newIntent(@NonNull Context context, @NonNull ItemReport report) {
        Intent intent = new Intent(context, ReportDetailActivity.class);
        intent.putExtra(EXTRA_REPORT_ID, report.getId());
        intent.putExtra(EXTRA_NAME, report.getName());
        intent.putExtra(EXTRA_DESCRIPTION, report.getDescription());
        intent.putExtra(EXTRA_LOCATION, report.getLocation());
        intent.putExtra(EXTRA_DATE, report.getDateLabel());
        intent.putExtra(EXTRA_CATEGORY, report.getCategory());
        intent.putExtra(EXTRA_LOST, report.isLost());
        intent.putExtra(EXTRA_ILLUSTRATION, report.getIllustrationRes());
        intent.putExtra(EXTRA_IMAGE_URL, report.getImageUrl());
        intent.putExtra(EXTRA_OWNER_UID, report.getOwnerUid());
        intent.putExtra(EXTRA_OWNER_ALIAS, report.getOwnerAlias());
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_report_detail);
        applyEdgeToEdgeInsets();

        TextView name = findViewById(R.id.detail_name);
        TextView statusPill = findViewById(R.id.detail_status);
        TextView statusValue = findViewById(R.id.detail_status_value);
        TextView location = findViewById(R.id.detail_location);
        TextView date = findViewById(R.id.detail_date);
        TextView category = findViewById(R.id.detail_category);
        TextView description = findViewById(R.id.detail_description);
        TextView ownerName = findViewById(R.id.detail_owner_name);
        TextView ownerAvatar = findViewById(R.id.detail_owner_avatar);
        ImageView glyph = findViewById(R.id.detail_glyph);
        View decor = findViewById(R.id.detail_decor);
        View scrim = findViewById(R.id.detail_media_scrim);
        View back = findViewById(R.id.detail_back);

        Intent intent = getIntent();
        CharSequence itemName = intent.getCharSequenceExtra(EXTRA_NAME);
        String categoryText = intent.getStringExtra(EXTRA_CATEGORY);
        boolean lost = intent.getBooleanExtra(EXTRA_LOST, true);

        name.setText(itemName);
        location.setText(intent.getCharSequenceExtra(EXTRA_LOCATION));
        date.setText(intent.getCharSequenceExtra(EXTRA_DATE));
        category.setText(categoryText);
        description.setText(intent.getCharSequenceExtra(EXTRA_DESCRIPTION));

        int illustration = ReportStyler.illustrationFor(
                categoryText,
                intent.getIntExtra(EXTRA_ILLUSTRATION, R.drawable.ic_item_placeholder));
        String imageUrl = intent.getStringExtra(EXTRA_IMAGE_URL);
        if (imageUrl != null && !imageUrl.trim().isEmpty()) {
            ViewGroup.LayoutParams lp = glyph.getLayoutParams();
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            glyph.setLayoutParams(lp);
            if (decor != null) decor.setVisibility(View.GONE);
            if (scrim != null) scrim.setVisibility(View.VISIBLE);
            ItemImageLoader.loadHero(this, glyph, imageUrl);
        } else {
            glyph.setImageResource(illustration);
        }

        ItemReport.Status status = lost ? ItemReport.Status.LOST : ItemReport.Status.FOUND;
        ReportStyler.applyStatusPill(this, statusPill, status);
        statusValue.setText(ReportStyler.statusLabel(this, status));

        back.setOnClickListener(v -> finish());

        String reportId = intent.getStringExtra(EXTRA_REPORT_ID);
        String ownerUid = intent.getStringExtra(EXTRA_OWNER_UID);
        String ownerAlias = intent.getStringExtra(EXTRA_OWNER_ALIAS);
        String reportTitle = itemName == null ? "" : itemName.toString();

        String displayAlias = (ownerAlias == null || ownerAlias.trim().isEmpty())
                ? getString(R.string.detail_community_member)
                : ownerAlias.trim();
        if (ownerName != null) {
            ownerName.setText(getString(R.string.detail_reported_by, displayAlias));
        }
        if (ownerAvatar != null) {
            ownerAvatar.setText(String.valueOf(displayAlias.charAt(0)).toUpperCase(Locale.ROOT));
        }

        MaterialButton connectButton = findViewById(R.id.detail_connect_chat);
        MaterialButton editButton = findViewById(R.id.detail_edit);
        MaterialButton deleteButton = findViewById(R.id.detail_delete);
        View chatCard = findViewById(R.id.detail_chat_card);
        View ownerActions = findViewById(R.id.detail_owner_actions);

        String meUid = AuthManager.get(this).currentUid();
        boolean isOwner = meUid != null && meUid.equals(ownerUid);

        if (isOwner) {
            connectButton.setVisibility(View.GONE);
            if (chatCard != null) chatCard.setVisibility(View.GONE);
            if (ownerActions != null) ownerActions.setVisibility(View.VISIBLE);
            editButton.setVisibility(View.VISIBLE);
            deleteButton.setVisibility(View.VISIBLE);
        } else {
            connectButton.setVisibility(View.VISIBLE);
            if (chatCard != null) chatCard.setVisibility(View.VISIBLE);
            if (ownerActions != null) ownerActions.setVisibility(View.GONE);
            editButton.setVisibility(View.GONE);
            deleteButton.setVisibility(View.GONE);
        }

        UiAnimations.applyPressFeedback(connectButton, 0.97f);
        UiAnimations.applyPressFeedback(editButton, 0.97f);
        UiAnimations.applyPressFeedback(deleteButton, 0.97f);

        UiAnimations.animateEntranceStagger(
                findViewById(R.id.detail_media_card),
                findViewById(R.id.detail_title_block),
                findViewById(R.id.detail_info_card)
        );

        connectButton.setOnClickListener(v -> {
            if (meUid == null) {
                startActivity(new Intent(this, LoginActivity.class));
                return;
            }
            if (ownerUid == null || ownerUid.isEmpty()) {
                Toast.makeText(this, R.string.detail_chat_signin, Toast.LENGTH_SHORT).show();
                return;
            }
            connectButton.setEnabled(false);
            ChatRepository.isBlockedEitherWay(this, meUid, ownerUid, blocked -> {
                if (blocked) {
                    connectButton.setEnabled(true);
                    Toast.makeText(this, R.string.detail_chat_blocked, Toast.LENGTH_SHORT).show();
                    return;
                }
                ChatRepository.createRequest(this, reportId == null ? "" : reportId,
                        reportTitle, meUid, AuthManager.get(this).displayName(),
                        ownerUid, ownerAlias == null ? "" : ownerAlias, null,
                        new ChatRepository.IdCallback() {
                            @Override
                            public void onSuccess(@NonNull String id) {
                                if (!isFinishing() && !isDestroyed()) {
                                    Toast.makeText(ReportDetailActivity.this,
                                            R.string.chat_request_sent, Toast.LENGTH_SHORT).show();
                                    connectButton.setText(R.string.detail_request_sent_btn);
                                    connectButton.setIconResource(R.drawable.ic_check);
                                    connectButton.setEnabled(true);
                                }
                            }

                            @Override
                            public void onFailure(@NonNull String message) {
                                if (!isFinishing() && !isDestroyed()) {
                                    Toast.makeText(ReportDetailActivity.this,
                                            message, Toast.LENGTH_LONG).show();
                                    connectButton.setEnabled(true);
                                }
                            }
                        });
            });
        });

        editButton.setOnClickListener(v -> {
            if (reportId != null) {
                startActivity(ReportFormActivity.editIntent(this, reportId));
            }
        });

        deleteButton.setOnClickListener(v -> {
            if (reportId == null) return;
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.detail_delete_title)
                    .setMessage(R.string.detail_delete_body)
                    .setPositiveButton(R.string.detail_delete_confirm, (d, w) ->
                            ReportRepository.delete(this, reportId, ownerUid,
                                    new ReportRepository.ActionCallback() {
                                        @Override
                                        public void onSuccess(@NonNull String id) {
                                            Toast.makeText(ReportDetailActivity.this,
                                                    R.string.detail_deleted, Toast.LENGTH_SHORT).show();
                                            finish();
                                        }

                                        @Override
                                        public void onFailure(@NonNull String message) {
                                            Toast.makeText(ReportDetailActivity.this,
                                                    R.string.detail_delete_failed, Toast.LENGTH_SHORT).show();
                                        }
                                    }))
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
        });
    }

    /** Draws behind the system bars and pads content out of the way. */
    private void applyEdgeToEdgeInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        final View root = findViewById(R.id.detail_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            androidx.core.graphics.Insets bars =
                    insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(getWindow(), root);
        controller.setAppearanceLightStatusBars(true);
        controller.setAppearanceLightNavigationBars(true);
    }
}
