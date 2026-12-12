package com.reclaim.app.cloud;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.reclaim.app.BuildConfig;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

/**
 * Single place that decides whether Firebase is actually usable.
 *
 * <p>Firebase is configured by {@code app/google-services.json} (processed by the
 * Google Services Gradle plugin). That file is deliberately git-ignored, so a
 * fresh checkout has no Firebase project attached. Every call in this class
 * degrades to {@code null} / {@code false} instead of throwing, which lets the
 * UI show a clear "setup required" state rather than crashing.</p>
 */
public final class FirebaseManager {

    private static boolean persistenceTouched;

    private FirebaseManager() {
        // Utility class - not instantiable.
    }

    /** True once a Firebase app configuration has been loaded from google-services.json. */
    public static boolean isConfigured(@NonNull Context context) {
        try {
            return !FirebaseApp.getApps(context.getApplicationContext()).isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** True when the Realtime Database URL was supplied in reclaim-secrets.properties. */
    public static boolean hasDatabaseUrl() {
        return !BuildConfig.FIREBASE_DATABASE_URL.trim().isEmpty();
    }

    @Nullable
    public static FirebaseAuth auth(@NonNull Context context) {
        if (!isConfigured(context)) {
            return null;
        }
        try {
            return FirebaseAuth.getInstance();
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Nullable
    public static FirebaseDatabase database(@NonNull Context context) {
        if (!isConfigured(context)) {
            return null;
        }
        String databaseUrl = BuildConfig.FIREBASE_DATABASE_URL.trim();
        if (databaseUrl.isEmpty()) {
            return null;
        }
        try {
            FirebaseDatabase database = FirebaseDatabase.getInstance(databaseUrl);
            if (!persistenceTouched) {
                persistenceTouched = true;
                try {
                    // Keeps recently loaded reports readable while offline.
                    database.setPersistenceEnabled(true);
                } catch (RuntimeException ignored) {
                    // Already enabled elsewhere - harmless.
                }
            }
            return database;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Database reference for a path, or {@code null} when Firebase is not configured. */
    @Nullable
    public static DatabaseReference ref(@NonNull Context context, @NonNull String path) {
        FirebaseDatabase database = database(context);
        return database == null ? null : database.getReference(path);
    }

    /** Short, user facing explanation of what is missing. */
    @NonNull
    public static String setupState(@NonNull Context context) {
        if (!isConfigured(context)) {
            return "Firebase is not connected yet. Add app/google-services.json from your "
                    + "Firebase project and rebuild.";
        }
        if (!hasDatabaseUrl()) {
            return "Firebase is connected but FIREBASE_DATABASE_URL is empty in "
                    + "reclaim-secrets.properties. Add it and rebuild.";
        }
        return "Cloud services are connected.";
    }
}
