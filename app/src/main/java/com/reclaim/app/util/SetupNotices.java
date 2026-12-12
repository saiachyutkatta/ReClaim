package com.reclaim.app.util;

import android.content.Context;

import androidx.annotation.NonNull;

import com.reclaim.app.R;
import com.reclaim.app.cloud.CloudinaryManager;
import com.reclaim.app.cloud.FirebaseManager;

/**
 * Tiny helpers for the "service not configured yet" experience: every cloud
 * screen calls these instead of pretending that data was saved.
 */
public final class SetupNotices {

    private SetupNotices() {
        // Utility class - not instantiable.
    }

    public static boolean cloudReady(@NonNull Context context) {
        return FirebaseManager.isConfigured(context);
    }

    public static boolean photosReady() {
        return CloudinaryManager.isConfigured();
    }

    /** Human readable summary of every missing service, for the Profile screen. */
    @NonNull
    public static String summary(@NonNull Context context) {
        StringBuilder builder = new StringBuilder();
        if (!FirebaseManager.isConfigured(context)) {
            builder.append("• Firebase: add app/google-services.json\n");
        } else if (!FirebaseManager.hasDatabaseUrl()) {
            builder.append("• Firebase database URL: set FIREBASE_DATABASE_URL\n");
        }
        if (!CloudinaryManager.isConfigured()) {
            builder.append("• Cloudinary: set CLOUDINARY_CLOUD_NAME and CLOUDINARY_UPLOAD_PRESET\n");
        }
        if (builder.length() == 0) {
            return context.getString(R.string.setup_all_ready);
        }
        return context.getString(R.string.setup_missing_intro) + "\n" + builder;
    }
}
