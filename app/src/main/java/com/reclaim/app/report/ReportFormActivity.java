package com.reclaim.app.report;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.reclaim.app.R;
import com.reclaim.app.auth.AuthManager;
import com.reclaim.app.camera.CameraActivity;
import com.reclaim.app.cloud.CloudinaryManager;
import com.reclaim.app.data.ActivityRepository;
import com.reclaim.app.model.ItemReport;
import com.reclaim.app.util.Categories;
import com.reclaim.app.util.ItemImageLoader;
import com.reclaim.app.util.UiAnimations;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.Map;

/**
 * Creates or edits a lost/found report. The photo is held locally until the
 * user submits, at which point it is uploaded to Cloudinary and the resulting
 * URL is written to Firebase together with the rest of the report.
 */
public class ReportFormActivity extends AppCompatActivity {

    public static final String EXTRA_REPORT_ID = "extra_report_id";
    public static final String EXTRA_REPORT_TYPE = "extra_report_type"; // "LOST" or "FOUND"
    public static final String RESULT_CHANGED = "result_changed";

    public static Intent newIntent(@NonNull Context context, @Nullable String type) {
        Intent intent = new Intent(context, ReportFormActivity.class);
        if (type != null) {
            intent.putExtra(EXTRA_REPORT_TYPE, type);
        }
        return intent;
    }

    public static Intent editIntent(@NonNull Context context, @NonNull String reportId) {
        Intent intent = new Intent(context, ReportFormActivity.class);
        intent.putExtra(EXTRA_REPORT_ID, reportId);
        return intent;
    }

    private boolean lost = true;
    private String editingReportId;
    private ActivityRepository activityRepo;
    private String existingImageUrl;
    private File pendingPhotoFile;
    private long reportDateMillis = System.currentTimeMillis();

    private TextInputLayout titleLayout;
    private TextInputLayout categoryLayout;
    private TextInputLayout descriptionLayout;
    private TextInputLayout locationLayout;
    private TextInputEditText titleInput;
    private AutoCompleteTextView categoryInput;
    private TextInputEditText descriptionInput;
    private TextInputEditText locationInput;
    private TextView dateValue;
    private ImageView photoPreview;
    private View photoPlaceholder;
    private MaterialButton addPhotoButton;
    private MaterialButton removePhotoButton;
    private MaterialButton submitButton;
    private View progressCard;
    private LinearProgressIndicator progress;
    private TextView progressLabel;
    private MaterialButton typeLostButton;
    private MaterialButton typeFoundButton;
    private View successOverlay;
    private View successIcon;
    private TextView successTitle;

    private final ActivityResultLauncher<Intent> cameraLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                    return;
                }
                String path = result.getData().getStringExtra(CameraActivity.EXTRA_IMAGE_PATH);
                if (path == null || path.isEmpty()) {
                    return;
                }
                File captured = new File(path);
                if (captured.exists()) {
                    pendingPhotoFile = captured;
                    showPendingPhoto();
                } else {
                    Toast.makeText(this, R.string.camera_capture_failed, Toast.LENGTH_LONG).show();
                }
            });

    private final ActivityResultLauncher<String> galleryLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    File compressed = com.reclaim.app.camera.ImageProcessor.compress(this, uri);
                    if (compressed != null) {
                        pendingPhotoFile = compressed;
                        showPendingPhoto();
                    } else {
                        Toast.makeText(this, R.string.camera_capture_failed, Toast.LENGTH_LONG).show();
                    }
                }
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_report_form);
        applyEdgeToEdgeInsets();
        activityRepo = new ActivityRepository(this);

        editingReportId = getIntent().getStringExtra(EXTRA_REPORT_ID);
        String requestedType = getIntent().getStringExtra(EXTRA_REPORT_TYPE);
        if ("FOUND".equalsIgnoreCase(requestedType)) {
            lost = false;
        }

        bindViews();
        wireTypeToggle();
        wireCategory();
        wireDate();
        wirePhoto();
        wireSubmit();

        findViewById(R.id.form_close).setOnClickListener(v -> finish());

        if (editingReportId != null) {
            loadExistingReport();
            setTitle(R.string.report_edit);
        } else {
            setTitle(lost ? R.string.report_new_lost : R.string.report_new_found);
            updateTypeButtons();
            updateDateLabel();
        }
    }

    private void applyEdgeToEdgeInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        View root = findViewById(R.id.form_root);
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

    private void bindViews() {
        titleLayout = findViewById(R.id.form_title_layout);
        categoryLayout = findViewById(R.id.form_category_layout);
        descriptionLayout = findViewById(R.id.form_description_layout);
        locationLayout = findViewById(R.id.form_location_layout);
        titleInput = findViewById(R.id.form_name);
        categoryInput = findViewById(R.id.form_category);
        descriptionInput = findViewById(R.id.form_description);
        locationInput = findViewById(R.id.form_location);
        dateValue = findViewById(R.id.form_date_value);
        photoPreview = findViewById(R.id.form_photo_preview);
        photoPlaceholder = findViewById(R.id.form_photo_placeholder);
        addPhotoButton = findViewById(R.id.form_add_photo);
        removePhotoButton = findViewById(R.id.form_remove_photo);
        submitButton = findViewById(R.id.form_submit);
        progressCard = findViewById(R.id.form_progress_card);
        progress = findViewById(R.id.form_progress);
        progressLabel = findViewById(R.id.form_progress_label);
        typeLostButton = findViewById(R.id.form_type_lost);
        typeFoundButton = findViewById(R.id.form_type_found);
        successOverlay = findViewById(R.id.form_success_overlay);
        successIcon = findViewById(R.id.form_success_icon);
        successTitle = findViewById(R.id.form_success_title);

        UiAnimations.applyPressFeedback(submitButton, 0.97f);
        UiAnimations.applyPressFeedback(addPhotoButton, 0.97f);
    }

    private void wireTypeToggle() {
        UiAnimations.applyPressFeedback(typeLostButton, 0.96f);
        UiAnimations.applyPressFeedback(typeFoundButton, 0.96f);
        typeLostButton.setOnClickListener(v -> {
            lost = true;
            if (editingReportId == null) {
                setTitle(R.string.report_new_lost);
            }
            updateTypeButtons();
        });
        typeFoundButton.setOnClickListener(v -> {
            lost = false;
            if (editingReportId == null) {
                setTitle(R.string.report_new_found);
            }
            updateTypeButtons();
        });
    }

    private void updateTypeButtons() {
        int white = ContextCompat.getColor(this, R.color.white);
        int terracotta = ContextCompat.getColor(this, R.color.terracotta);
        int forest = ContextCompat.getColor(this, R.color.forest_primary);
        int muted = ContextCompat.getColor(this, R.color.text_muted);
        int border = ContextCompat.getColor(this, R.color.border_soft);

        if (lost) {
            typeLostButton.setBackgroundTintList(ColorStateList.valueOf(terracotta));
            typeLostButton.setTextColor(white);
            typeLostButton.setIconTint(ColorStateList.valueOf(white));
            typeLostButton.setStrokeWidth(0);

            typeFoundButton.setBackgroundTintList(ColorStateList.valueOf(white));
            typeFoundButton.setTextColor(muted);
            typeFoundButton.setIconTint(ColorStateList.valueOf(muted));
            typeFoundButton.setStrokeColor(ColorStateList.valueOf(border));
            typeFoundButton.setStrokeWidth(Math.round(1.25f * getResources().getDisplayMetrics().density));
        } else {
            typeFoundButton.setBackgroundTintList(ColorStateList.valueOf(forest));
            typeFoundButton.setTextColor(white);
            typeFoundButton.setIconTint(ColorStateList.valueOf(white));
            typeFoundButton.setStrokeWidth(0);

            typeLostButton.setBackgroundTintList(ColorStateList.valueOf(white));
            typeLostButton.setTextColor(muted);
            typeLostButton.setIconTint(ColorStateList.valueOf(muted));
            typeLostButton.setStrokeColor(ColorStateList.valueOf(border));
            typeLostButton.setStrokeWidth(Math.round(1.25f * getResources().getDisplayMetrics().density));
        }
    }

    private void wireCategory() {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, Categories.all());
        categoryInput.setAdapter(adapter);
        categoryInput.setOnClickListener(v -> categoryInput.showDropDown());
    }

    private void wireDate() {
        dateValue.setOnClickListener(v -> openDatePicker());
        findViewById(R.id.form_date_row).setOnClickListener(v -> openDatePicker());
    }

    private void openDatePicker() {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(reportDateMillis);
        DatePickerDialog dialog = new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            Calendar chosen = Calendar.getInstance();
            chosen.set(year, month, dayOfMonth, 12, 0, 0);
            reportDateMillis = chosen.getTimeInMillis();
            updateDateLabel();
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH));
        dialog.show();
    }

    private void updateDateLabel() {
        dateValue.setText(new SimpleDateFormat("d MMM yyyy", Locale.getDefault())
                .format(reportDateMillis));
    }

    private void wirePhoto() {
        addPhotoButton.setOnClickListener(v -> choosePhotoSource());
        photoPreview.setOnClickListener(v -> choosePhotoSource());
        View photoFrame = findViewById(R.id.form_photo_frame);
        if (photoFrame != null) {
            photoFrame.setOnClickListener(v -> choosePhotoSource());
        }
        removePhotoButton.setOnClickListener(v -> {
            pendingPhotoFile = null;
            existingImageUrl = null;
            photoPreview.setVisibility(View.GONE);
            photoPlaceholder.setVisibility(View.VISIBLE);
            removePhotoButton.setVisibility(View.GONE);
            addPhotoButton.setText(R.string.form_add_photo);
        });
    }

    private void launchDeviceCamera() {
        cameraLauncher.launch(CameraActivity.newIntent(this));
    }

    private void choosePhotoSource() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.form_photo)
                .setItems(new CharSequence[]{
                        getString(R.string.action_take_photo),
                        getString(R.string.action_choose_gallery)
                }, (dialog, which) -> {
                    if (which == 0) {
                        launchDeviceCamera();
                    } else {
                        galleryLauncher.launch("image/*");
                    }
                })
                .show();
    }

    private void showPendingPhoto() {
        photoPlaceholder.setVisibility(View.GONE);
        removePhotoButton.setVisibility(View.VISIBLE);
        addPhotoButton.setText(R.string.form_change_photo);
        ItemImageLoader.loadThumbnail(this, photoPreview, null, R.drawable.ic_image_placeholder);
        photoPreview.setImageURI(Uri.fromFile(pendingPhotoFile));
        photoPreview.setPadding(0, 0, 0, 0);
        photoPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        UiAnimations.popIn(photoPreview);
    }

    private void showExistingPhoto(@Nullable String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        existingImageUrl = url;
        photoPlaceholder.setVisibility(View.GONE);
        removePhotoButton.setVisibility(View.VISIBLE);
        addPhotoButton.setText(R.string.form_change_photo);
        ItemImageLoader.loadThumbnail(this, photoPreview, url, R.drawable.ic_image_placeholder);
        UiAnimations.popIn(photoPreview);
    }

    private void wireSubmit() {
        submitButton.setOnClickListener(v -> submit());
    }

    private void submit() {
        android.util.Log.e("ReClaimReport", "Submit clicked");
        String title = text(titleInput);
        String category = categoryInput.getText() == null ? "" : categoryInput.getText().toString().trim();
        String description = text(descriptionInput);
        String location = text(locationInput);

        boolean ok = true;
        if (title.isEmpty() || title.length() < 3) {
            titleLayout.setError(getString(R.string.form_error_title));
            ok = false;
        } else {
            titleLayout.setError(null);
        }
        if (!Categories.isValid(category)) {
            categoryLayout.setError(getString(R.string.form_error_category));
            ok = false;
        } else {
            categoryLayout.setError(null);
        }
        if (description.length() < 10) {
            descriptionLayout.setError(getString(R.string.form_error_description));
            ok = false;
        } else {
            descriptionLayout.setError(null);
        }
        if (location.isEmpty()) {
            locationLayout.setError(getString(R.string.form_error_location));
            ok = false;
        } else {
            locationLayout.setError(null);
        }

        if (!ok) {
            Toast.makeText(this, R.string.form_error_required, Toast.LENGTH_SHORT).show();
            return;
        }

        String uid = AuthManager.get(this).currentUid();
        android.util.Log.e("ReClaimReport", "uid=" + uid);
        if (uid == null) {
            promptSignIn();
            return;
        }
        if (!ReportRepository.isAvailable(this)) {
            Toast.makeText(this, R.string.form_no_cloud, Toast.LENGTH_LONG).show();
            return;
        }

        submitButton.setEnabled(false);
        setProgress(true, 0, getString(R.string.form_saving));

        if (pendingPhotoFile != null) {
            setProgress(true, 0, getString(R.string.form_uploading, 0));
            android.util.Log.e("ReClaimReport", "Cloudinary upload start");
            CloudinaryManager.upload(pendingPhotoFile, new CloudinaryManager.UploadCallback() {
                @Override
                public void onProgress(int percent) {
                    runOnUiThread(() -> setProgress(true, percent,
                            getString(R.string.form_uploading, percent)));
                }

                @Override
                public void onSuccess(@NonNull String secureUrl) {
                    android.util.Log.e("ReClaimReport", "Cloudinary upload success urlEmpty=" + secureUrl.isEmpty());
                    runOnUiThread(() -> saveReport(uid, secureUrl));
                }

                @Override
                public void onFailure(@NonNull String message) {
                    android.util.Log.e("ReClaimReport", "Cloudinary upload failed: " + message);
                    runOnUiThread(() -> {
                        submitButton.setEnabled(true);
                        setProgress(false, 0, null);
                        Toast.makeText(ReportFormActivity.this,
                                getString(R.string.form_photo_failed, message),
                                Toast.LENGTH_LONG).show();
                    });
                }
            });
        } else {
            saveReport(uid, existingImageUrl);
        }
    }

    private void saveReport(@NonNull String uid, @Nullable String imageUrl) {
        String title = text(titleInput);
        String category = categoryInput.getText().toString().trim();
        String description = text(descriptionInput);
        String location = text(locationInput);
        String alias = AuthManager.get(this).displayName();

        if (editingReportId == null) {
            ReportRepository.create(this, uid, alias, title, category, description,
                    location, reportDateMillis, imageUrl, lost,
                    new ReportRepository.ActionCallback() {
                        @Override
                        public void onSuccess(@NonNull String id) {
                            if (activityRepo != null) {
                                activityRepo.log(uid, "Reports", lost ? "Lost report created" : "Found report created", title, id);
                            }
                            onSaved(true);
                        }

                        @Override
                        public void onFailure(@NonNull String message) {
                            onFailed(message);
                        }
                    });
        } else {
            Map<String, Object> updates = new java.util.HashMap<>();
            updates.put("type", lost ? "LOST" : "FOUND");
            updates.put("title", title.trim());
            updates.put("category", category);
            updates.put("description", description.trim());
            updates.put("location", location.trim());
            updates.put("reportDate", reportDateMillis);
            if (imageUrl != null) {
                updates.put("imageUrl", imageUrl);
            }
            ReportRepository.update(this, editingReportId, updates,
                    new ReportRepository.ActionCallback() {
                        @Override
                        public void onSuccess(@NonNull String id) {
                            if (activityRepo != null) {
                                activityRepo.log(uid, "Reports", "Report updated", title, editingReportId);
                            }
                            onSaved(false);
                        }

                        @Override
                        public void onFailure(@NonNull String message) {
                            onFailed(message);
                        }
                    });
        }
    }

    private void onSaved(boolean created) {
        submitButton.setEnabled(true);
        setProgress(false, 0, null);

        if (successOverlay != null && successIcon != null && successTitle != null) {
            successTitle.setText(created ? R.string.form_success : R.string.form_update_success);
            successOverlay.setVisibility(View.VISIBLE);
            UiAnimations.popIn(successIcon);
            long delay = UiAnimations.animationsEnabled(this) ? 680L : 200L;
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (isFinishing() || isDestroyed()) return;
                Intent result = new Intent();
                result.putExtra(RESULT_CHANGED, true);
                setResult(RESULT_OK, result);
                finish();
            }, delay);
        } else {
            Toast.makeText(this, created ? R.string.form_success : R.string.form_update_success,
                    Toast.LENGTH_SHORT).show();
            Intent result = new Intent();
            result.putExtra(RESULT_CHANGED, true);
            setResult(RESULT_OK, result);
            finish();
        }
    }

    private void onFailed(@NonNull String message) {
        submitButton.setEnabled(true);
        setProgress(false, 0, null);
        Toast.makeText(this, getString(R.string.form_failed, message),
                Toast.LENGTH_LONG).show();
    }

    private void promptSignIn() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.form_signed_out_title)
                .setMessage(R.string.form_signed_out_body)
                .setPositiveButton(R.string.auth_sign_in_action, (d, w) ->
                        startActivityForResult(AuthManager.get(this).isAvailable()
                                ? new Intent(this, com.reclaim.app.auth.LoginActivity.class)
                                : new Intent(), 0))
                .setNegativeButton(R.string.auth_cancel, null)
                .show();
    }

    private void loadExistingReport() {
        ReportRepository.observeSingle(this, editingReportId, new ReportRepository.SingleCallback() {
            @Override
            public void onData(@NonNull ItemReport report) {
                lost = report.isLost();
                updateTypeButtons();
                titleInput.setText(report.getName());
                categoryInput.setText(report.getCategory(), false);
                descriptionInput.setText(report.getDescription());
                locationInput.setText(report.getLocation());
                reportDateMillis = report.getReportDateMillis() > 0
                        ? report.getReportDateMillis()
                        : report.getCreatedAtMillis();
                updateDateLabel();
                showExistingPhoto(report.getImageUrl());
                submitButton.setText(R.string.form_submit_update);
            }

            @Override
            public void onMissing() {
                Toast.makeText(ReportFormActivity.this, R.string.detail_delete_failed,
                        Toast.LENGTH_SHORT).show();
                finish();
            }

            @Override
            public void onError(@NonNull String message) {
                Toast.makeText(ReportFormActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void setProgress(boolean visible, int percent, @Nullable String label) {
        if (progressCard != null) {
            progressCard.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
        progress.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) {
            progress.setProgressCompat(percent, true);
        }
        if (label == null) {
            progressLabel.setVisibility(View.GONE);
        } else {
            progressLabel.setText(label);
            progressLabel.setVisibility(View.VISIBLE);
        }
    }

    @NonNull
    private static String text(@Nullable EditText input) {
        return input == null || input.getText() == null
                ? ""
                : input.getText().toString().trim();
    }

    @Override
    public void setTitle(int titleId) {
        super.setTitle(titleId);
        TextView titleView = findViewById(R.id.form_title_text);
        if (titleView != null) {
            titleView.setText(titleId);
        }
    }
}
