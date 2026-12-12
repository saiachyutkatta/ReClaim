package com.reclaim.app.camera;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.reclaim.app.R;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A genuine in-app camera powered by CameraX: live preview, capture, retake,
 * confirm, flash and lens switching. The result is a single compressed JPEG
 * file handed back to the caller through {@link #EXTRA_IMAGE_PATH}.
 */
public class CameraActivity extends AppCompatActivity {

    public static final String EXTRA_IMAGE_PATH = "extra_image_path";

    public static Intent newIntent(@NonNull Context context) {
        return new Intent(context, CameraActivity.class);
    }

    private static final int REQUEST_CODE_PERMISSION = 42;

    private androidx.camera.view.PreviewView previewView;
    private ImageView capturedPreview;
    private View previewContainer;
    private View capturedContainer;
    private MaterialButton shutter;
    private ImageView flashButton;
    private ImageView switchButton;
    private ImageView galleryButton;
    private MaterialButton retakeButton;
    private MaterialButton useButton;

    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
    private Camera camera;
    private boolean frontCamera = false;
    private boolean flashEnabled = false;
    private File capturedFile;

    private final ExecutorService cameraExecutor = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<String> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startCamera();
                } else {
                    onPermissionDenied();
                }
            });

    private final ActivityResultLauncher<String> galleryLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    processCapturedUri(uri);
                }
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_camera);
        applyEdgeToEdgeInsets();

        previewView = findViewById(R.id.camera_preview);
        // TextureView-backed preview is required on many emulators (API 34+),
        // where the default SurfaceView PERFORMANCE mode stays black.
        previewView.setImplementationMode(
                androidx.camera.view.PreviewView.ImplementationMode.COMPATIBLE);
        capturedPreview = findViewById(R.id.camera_captured_preview);
        previewContainer = findViewById(R.id.camera_preview_container);
        capturedContainer = findViewById(R.id.camera_captured_container);
        shutter = findViewById(R.id.camera_shutter);
        flashButton = findViewById(R.id.camera_flash);
        switchButton = findViewById(R.id.camera_switch);
        galleryButton = findViewById(R.id.camera_gallery);
        retakeButton = findViewById(R.id.camera_retake);
        useButton = findViewById(R.id.camera_use);

        findViewById(R.id.camera_close).setOnClickListener(v -> finish());
        shutter.setOnClickListener(v -> takePhoto());
        flashButton.setOnClickListener(v -> toggleFlash());
        switchButton.setOnClickListener(v -> switchLens());
        galleryButton.setOnClickListener(v -> galleryLauncher.launch("image/*"));
        retakeButton.setOnClickListener(v -> showPreview());
        useButton.setOnClickListener(v -> confirmPhoto());

        // Explain first, then request.
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            showPermissionRationale();
        }
    }

    private void applyEdgeToEdgeInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);
    }

    private void showPermissionRationale() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.camera_permission_title)
                .setMessage(R.string.camera_permission_body)
                .setPositiveButton(R.string.camera_permission_allow, (d, w) ->
                        permissionLauncher.launch(Manifest.permission.CAMERA))
                .setNegativeButton(R.string.auth_cancel, (d, w) -> {
                    onPermissionDenied();
                })
                .setCancelable(false)
                .show();
    }

    private void onPermissionDenied() {
        boolean permanentlyDenied = !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
        if (permanentlyDenied) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.camera_permission_blocked)
                    .setMessage(R.string.camera_permission_blocked)
                    .setPositiveButton(R.string.camera_open_settings, (d, w) -> {
                        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                        intent.setData(Uri.fromParts("package", getPackageName(), null));
                        startActivity(intent);
                        finish();
                    })
                    .setNegativeButton(R.string.auth_close, (d, w) -> finish())
                    .show();
        } else {
            Toast.makeText(this, R.string.camera_permission_denied, Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future =
                ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                if (cameraProvider == null || cameraProvider.getAvailableCameraInfos().isEmpty()) {
                    runOnUiThread(this::showNoCamera);
                    return;
                }
                runOnUiThread(this::bindCamera);
            } catch (Exception e) {
                runOnUiThread(this::showNoCamera);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindCamera() {
        if (cameraProvider == null) {
            return;
        }
        cameraProvider.unbindAll();

        CameraSelector selector = frontCamera
                ? CameraSelector.DEFAULT_FRONT_CAMERA
                : CameraSelector.DEFAULT_BACK_CAMERA;

        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        imageCapture = new ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build();

        try {
            if (!cameraProvider.hasCamera(selector)) {
                CameraSelector fallback = frontCamera
                        ? CameraSelector.DEFAULT_BACK_CAMERA
                        : CameraSelector.DEFAULT_FRONT_CAMERA;
                if (!cameraProvider.hasCamera(fallback)) {
                    showNoCamera();
                    return;
                }
                frontCamera = !frontCamera;
                selector = fallback;
            }
            camera = cameraProvider.bindToLifecycle(this, selector, preview, imageCapture);
            flashButton.setVisibility(camera.getCameraInfo().hasFlashUnit() ? View.VISIBLE : View.GONE);
            updateFlashIcon();
            showPreview();
        } catch (Exception e) {
            // Front camera may be missing on some devices.
            if (frontCamera) {
                frontCamera = false;
                bindCamera();
            } else {
                showNoCamera();
            }
        }
    }

    private void showNoCamera() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.camera_unavailable)
                .setMessage(R.string.camera_unavailable)
                .setPositiveButton(R.string.auth_close, (d, w) -> finish())
                .show();
    }

    private void takePhoto() {
        if (imageCapture == null) {
            return;
        }
        File target = new File(getCacheDir(), "capture_" + System.currentTimeMillis() + ".jpg");
        ImageCapture.OutputFileOptions options =
                new ImageCapture.OutputFileOptions.Builder(target).build();

        shutter.setEnabled(false);
        imageCapture.takePicture(options, cameraExecutor, new ImageCapture.OnImageSavedCallback() {
            @Override
            public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                runOnUiThread(() -> {
                    Toast.makeText(CameraActivity.this, R.string.camera_processing,
                            Toast.LENGTH_SHORT).show();
                });
                cameraExecutor.execute(() -> {
                    File compressed = ImageProcessor.compress(CameraActivity.this, Uri.fromFile(target));
                    if (compressed == null) {
                        compressed = target;
                    }
                    final File result = compressed;
                    runOnUiThread(() -> {
                        capturedFile = result;
                        capturedPreview.setImageURI(Uri.fromFile(result));
                        showCaptured();
                        shutter.setEnabled(true);
                    });
                });
            }

            @Override
            public void onError(@NonNull ImageCaptureException exception) {
                runOnUiThread(() -> {
                    shutter.setEnabled(true);
                    Toast.makeText(CameraActivity.this, R.string.camera_capture_failed,
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void processCapturedUri(@NonNull Uri uri) {
        runOnUiThread(() -> Toast.makeText(this, R.string.camera_processing,
                Toast.LENGTH_SHORT).show());
        cameraExecutor.execute(() -> {
            File compressed = ImageProcessor.compress(this, uri);
            if (compressed == null) {
                runOnUiThread(() -> Toast.makeText(this, R.string.camera_capture_failed,
                        Toast.LENGTH_LONG).show());
                return;
            }
            runOnUiThread(() -> {
                capturedFile = compressed;
                capturedPreview.setImageURI(Uri.fromFile(compressed));
                showCaptured();
            });
        });
    }

    private void toggleFlash() {
        if (camera == null || !camera.getCameraInfo().hasFlashUnit()) {
            return;
        }
        flashEnabled = !flashEnabled;
        camera.getCameraControl().enableTorch(flashEnabled);
        updateFlashIcon();
    }

    private void updateFlashIcon() {
        flashButton.setImageResource(flashEnabled ? R.drawable.ic_flash_on : R.drawable.ic_flash_off);
    }

    private void switchLens() {
        frontCamera = !frontCamera;
        bindCamera();
    }

    private void showPreview() {
        previewContainer.setVisibility(View.VISIBLE);
        capturedContainer.setVisibility(View.GONE);
        if (capturedFile != null && capturedFile.exists()) {
            // Leave the file in place; retake simply discards the reference.
        }
    }

    private void showCaptured() {
        previewContainer.setVisibility(View.GONE);
        capturedContainer.setVisibility(View.VISIBLE);
    }

    private void confirmPhoto() {
        if (capturedFile == null || !capturedFile.exists()) {
            return;
        }
        Intent data = new Intent();
        data.putExtra(EXTRA_IMAGE_PATH, capturedFile.getAbsolutePath());
        setResult(RESULT_OK, data);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cameraExecutor.shutdown();
    }
}
