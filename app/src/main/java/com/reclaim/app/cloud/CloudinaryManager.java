package com.reclaim.app.cloud;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.reclaim.app.BuildConfig;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.Buffer;
import okio.BufferedSink;
import okio.Okio;
import okio.Source;

/**
 * Uploads compressed item photos to Cloudinary over HTTPS using an
 * <b>unsigned</b> upload preset.
 *
 * <p>No API key or secret is used or needed: an unsigned preset authorises the
 * upload by itself. That means anyone who extracts the preset from the APK can
 * upload images to the same Cloudinary account, which is why the README asks the
 * owner to monitor the free plan and configure an upload size limit.</p>
 */
public final class CloudinaryManager {

    /** Hard limit applied before anything is uploaded. */
    public static final long MAX_UPLOAD_BYTES = 8L * 1024L * 1024L;

    public interface UploadCallback {
        void onProgress(int percent);

        void onSuccess(@NonNull String secureUrl);

        void onFailure(@NonNull String message);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private CloudinaryManager() {
        // Utility class - not instantiable.
    }

    public static boolean isConfigured() {
        return !BuildConfig.CLOUDINARY_CLOUD_NAME.trim().isEmpty()
                && !BuildConfig.CLOUDINARY_UPLOAD_PRESET.trim().isEmpty();
    }

    @NonNull
    public static String setupState() {
        return "Cloudinary is not configured. Add CLOUDINARY_CLOUD_NAME and "
                + "CLOUDINARY_UPLOAD_PRESET to reclaim-secrets.properties and rebuild.";
    }

    private static String uploadUrl() {
        return "https://api.cloudinary.com/v1_1/"
                + BuildConfig.CLOUDINARY_CLOUD_NAME.trim() + "/image/upload";
    }

    /** Uploads {@code file} off the main thread and reports progress back on it. */
    public static void upload(@NonNull final File file, @NonNull final UploadCallback callback) {
        if (!isConfigured()) {
            callback.onFailure(setupState());
            return;
        }
        if (!file.exists() || file.length() == 0L) {
            callback.onFailure("The selected photo could not be read. Please choose it again.");
            return;
        }
        if (file.length() > MAX_UPLOAD_BYTES) {
            callback.onFailure("That photo is larger than 8 MB. Please choose a smaller image.");
            return;
        }

        EXECUTOR.execute(() -> {
            OkHttpClient client = new OkHttpClient.Builder()
                    .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    .writeTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
                    .build();

            RequestBody photoBody = new ProgressBody(file, "image/jpeg", percent ->
                    MAIN.post(() -> callback.onProgress(percent)));

            RequestBody body = new MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("upload_preset", BuildConfig.CLOUDINARY_UPLOAD_PRESET.trim())
                    .addFormDataPart("file", file.getName(), photoBody)
                    .build();

            Request request = new Request.Builder()
                    .url(uploadUrl())
                    .post(body)
                    .build();

            try (Response response = client.newCall(request).execute()) {
                String raw = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    MAIN.post(() -> callback.onFailure(describeFailure(response.code(), raw)));
                    return;
                }
                JSONObject json = new JSONObject(raw);
                String url = json.optString("secure_url", "");
                if (url.isEmpty()) {
                    MAIN.post(() -> callback.onFailure(
                            "Cloudinary accepted the upload but returned no image URL."));
                    return;
                }
                MAIN.post(() -> callback.onSuccess(url));
            } catch (IOException e) {
                MAIN.post(() -> callback.onFailure(
                        "Upload failed. Check your connection and try again."));
            } catch (Exception e) {
                MAIN.post(() -> callback.onFailure("The upload response could not be read."));
            }
        });
    }

    @NonNull
    private static String describeFailure(int code, @NonNull String raw) {
        String detail = null;
        try {
            JSONObject json = new JSONObject(raw);
            JSONObject error = json.optJSONObject("error");
            if (error != null) {
                detail = error.optString("message", null);
            }
        } catch (Exception ignored) {
            // Fall through to the generic message.
        }
        if (detail != null && !detail.isEmpty()) {
            return "Cloudinary rejected the upload (" + code + "): " + detail;
        }
        return "Cloudinary rejected the upload (HTTP " + code + "). Check the cloud name and "
                + "the unsigned upload preset.";
    }

    /** Reports how many bytes have been written to the socket. */
    private interface ProgressListener {
        void onProgress(int percent);
    }

    private static final class ProgressBody extends RequestBody {

        private final File file;
        private final MediaType mediaType;
        private final ProgressListener listener;

        ProgressBody(@NonNull File file, @NonNull String mime, @NonNull ProgressListener listener) {
            this.file = file;
            this.mediaType = MediaType.parse(mime);
            this.listener = listener;
        }

        @Override
        public MediaType contentType() {
            return mediaType;
        }

        @Override
        public long contentLength() {
            return file.length();
        }

        @Override
        public void writeTo(@NonNull BufferedSink sink) throws IOException {
            long total = file.length();
            long written = 0L;
            int lastPercent = -1;
            try (Source source = Okio.source(file)) {
                Buffer buffer = new Buffer();
                long read;
                while ((read = source.read(buffer, 8192L)) != -1L) {
                    sink.write(buffer, read);
                    written += read;
                    if (total > 0L) {
                        int percent = (int) Math.min(100L, (written * 100L) / total);
                        if (percent != lastPercent) {
                            lastPercent = percent;
                            listener.onProgress(percent);
                        }
                    }
                }
            }
        }
    }
}
