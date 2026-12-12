package com.reclaim.app.report;

import android.content.Context;
import android.text.TextUtils;
import android.text.format.DateFormat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.reclaim.app.cloud.FirebaseManager;
import com.reclaim.app.auth.AuthManager;
import com.reclaim.app.R;
import com.reclaim.app.model.ItemReport;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * All access to the {@code reports} node goes through here so screens never
 * touch the Firebase API directly. Every method degrades gracefully when
 * Firebase is not configured.
 */
public final class ReportRepository {

    public interface ListCallback {
        void onData(@NonNull List<ItemReport> reports);

        void onError(@NonNull String message);
    }

    public interface SingleCallback {
        void onData(@NonNull ItemReport report);

        void onMissing();

        void onError(@NonNull String message);
    }

    public interface ActionCallback {
        void onSuccess(@NonNull String id);

        void onFailure(@NonNull String message);
    }

    public static final class Subscription {
        private final Query query;
        private final ValueEventListener listener;

        Subscription(@NonNull Query query, @NonNull ValueEventListener listener) {
            this.query = query;
            this.listener = listener;
        }

        public void cancel() {
            query.removeEventListener(listener);
        }
    }

    private static final String REPORTS = "reports";
    private static final String USER_REPORTS = "userReports";

    private ReportRepository() {
        // Utility class - not instantiable.
    }

    public static boolean isAvailable(@NonNull Context context) {
        return FirebaseManager.isConfigured(context);
    }

    @NonNull
    public static String setupState(@NonNull Context context) {
        return FirebaseManager.setupState(context);
    }

    // ================================================================
    // Read
    // ================================================================

    @Nullable
    public static Subscription observeCommunity(@NonNull Context context, @NonNull ListCallback callback) {
        DatabaseReference reference = FirebaseManager.ref(context, REPORTS);
        if (reference == null) {
            callback.onError(FirebaseManager.setupState(context));
            return null;
        }
        Query query = reference.orderByChild("createdAt");
        ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<ItemReport> reports = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    ItemReport report = parse(child);
                    if (report != null) {
                        reports.add(report);
                    }
                }
                Collections.reverse(reports);
                callback.onData(reports);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                android.util.Log.e("ReClaimReports", "read error path=" + reference.toString() + " code=" + error.getCode() + " msg=" + error.getMessage());
                callback.onError(friendlyError(error));
            }
        };
        query.addValueEventListener(listener);
        return new Subscription(query, listener);
    }

    @Nullable
    public static Subscription observeMine(@NonNull Context context,
                                           @NonNull String uid,
                                           @NonNull ListCallback callback) {
        DatabaseReference reference = FirebaseManager.ref(context, REPORTS);
        if (reference == null) {
            callback.onError(FirebaseManager.setupState(context));
            return null;
        }
        Query query = reference.orderByChild("ownerUid").equalTo(uid);
        ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<ItemReport> reports = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    ItemReport report = parse(child);
                    if (report != null) {
                        reports.add(report);
                    }
                }
                reports.sort((a, b) -> Long.compare(b.getCreatedAtMillis(), a.getCreatedAtMillis()));
                callback.onData(reports);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                android.util.Log.e("ReClaimReports", "read error path=" + reference.toString() + " code=" + error.getCode() + " msg=" + error.getMessage());
                callback.onError(friendlyError(error));
            }
        };
        query.addValueEventListener(listener);
        return new Subscription(query, listener);
    }

    @Nullable
    public static Subscription observeSingle(@NonNull Context context,
                                             @NonNull String reportId,
                                             @NonNull SingleCallback callback) {
        DatabaseReference reference = FirebaseManager.ref(context, REPORTS + "/" + reportId);
        if (reference == null) {
            callback.onError(FirebaseManager.setupState(context));
            return null;
        }
        ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    callback.onMissing();
                    return;
                }
                ItemReport report = parse(snapshot);
                if (report == null) {
                    callback.onMissing();
                } else {
                    callback.onData(report);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                android.util.Log.e("ReClaimReports", "read error path=" + reference.toString() + " code=" + error.getCode() + " msg=" + error.getMessage());
                callback.onError(friendlyError(error));
            }
        };
        reference.addValueEventListener(listener);
        return new Subscription(reference, listener);
    }

    // ================================================================
    // Write
    // ================================================================

    public static void create(@NonNull Context context,
                              @NonNull String ownerUid,
                              @NonNull String ownerAlias,
                              @NonNull String title,
                              @NonNull String category,
                              @NonNull String description,
                              @NonNull String location,
                              long reportDateMillis,
                              @Nullable String imageUrl,
                              boolean lost,
                              @NonNull ActionCallback callback) {
        DatabaseReference reference = FirebaseManager.ref(context, REPORTS);
        if (reference == null) {
            callback.onFailure(FirebaseManager.setupState(context));
            return;
        }
        android.util.Log.e("ReClaimReport", "Firebase create start path=" + REPORTS);
        String key = reference.push().getKey();
        android.util.Log.e("ReClaimReport", "allocated key=" + key);
        if (key == null) {
            callback.onFailure("Could not allocate a report id. Try again.");
            return;
        }
        Map<String, Object> values = new HashMap<>();
        values.put("reportId", key);
        values.put("ownerUid", ownerUid);
        values.put("ownerAlias", ownerAlias);
        values.put("type", lost ? "LOST" : "FOUND");
        values.put("title", title.trim());
        values.put("category", category);
        values.put("description", description.trim());
        values.put("location", location.trim());
        values.put("reportDate", reportDateMillis);
        values.put("createdAt", ServerValue.TIMESTAMP);
        values.put("imageUrl", imageUrl);
        values.put("status", "OPEN");

        reference.child(key).setValue(values).addOnCompleteListener(task -> {
            android.util.Log.e("ReClaimReport", "Firebase setValue complete success=" + task.isSuccessful());
            if (!task.isSuccessful()) {
                android.util.Log.e("ReClaimReport", "Firebase setValue failed: " + describe(task.getException()));
                callback.onFailure(describe(task.getException()));
                return;
            }
            DatabaseReference index = FirebaseManager.ref(context, USER_REPORTS + "/" + ownerUid + "/" + key);
            if (index != null) {
                index.setValue(true).addOnCompleteListener(t -> android.util.Log.e("ReClaimReport", "userReports index write success=" + t.isSuccessful()));
            }
            callback.onSuccess(key);
        });
    }

    public static void update(@NonNull Context context,
                              @NonNull String reportId,
                              @NonNull Map<String, Object> updates,
                              @NonNull ActionCallback callback) {
        String uid = AuthManager.get(context).currentUid();
        if (uid == null) { callback.onFailure("Not signed in."); return; }
        DatabaseReference reference = FirebaseManager.ref(context, REPORTS + "/" + reportId);
        if (reference == null) { callback.onFailure(FirebaseManager.setupState(context)); return; }
        reference.get().addOnCompleteListener(t -> {
            if (!t.isSuccessful() || t.getResult() == null || !t.getResult().exists()) { callback.onFailure("Report not found."); return; }
            String owner = t.getResult().child("ownerUid").getValue(String.class);
            if (!uid.equals(owner)) { callback.onFailure("Not allowed."); return; }
            reference.updateChildren(updates).addOnCompleteListener(task -> {
                if (task.isSuccessful()) callback.onSuccess(reportId);
                else callback.onFailure(describe(task.getException()));
            });
        });
    }

    public static void delete(@NonNull Context context,
                              @NonNull String reportId,
                              @Nullable String ownerUid,
                              @NonNull ActionCallback callback) {
        String uid = AuthManager.get(context).currentUid();
        if (uid == null) { callback.onFailure("Not signed in."); return; }
        if (ownerUid != null && !uid.equals(ownerUid)) { callback.onFailure("Not allowed."); return; }
        DatabaseReference reference = FirebaseManager.ref(context, REPORTS + "/" + reportId);
        if (reference == null) {
            callback.onFailure(FirebaseManager.setupState(context));
            return;
        }
        reference.removeValue().addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                android.util.Log.e("ReClaimReport", "Firebase setValue failed: " + describe(task.getException()));
                callback.onFailure(describe(task.getException()));
                return;
            }
            if (ownerUid != null) {
                DatabaseReference index = FirebaseManager.ref(context,
                        USER_REPORTS + "/" + ownerUid + "/" + reportId);
                if (index != null) {
                    index.removeValue();
                }
            }
            callback.onSuccess(reportId);
        });
    }

    // ================================================================
    // Parsing
    // ================================================================

    @Nullable
    private static ItemReport parse(@NonNull DataSnapshot snapshot) {
        String id = snapshot.getKey();
        if (id == null) {
            return null;
        }
        String ownerUid = snapshot.child("ownerUid").getValue(String.class);
        String ownerAlias = snapshot.child("ownerAlias").getValue(String.class);
        String title = snapshot.child("title").getValue(String.class);
        String category = snapshot.child("category").getValue(String.class);
        String description = snapshot.child("description").getValue(String.class);
        String location = snapshot.child("location").getValue(String.class);
        String type = snapshot.child("type").getValue(String.class);
        String imageUrl = snapshot.child("imageUrl").getValue(String.class);

        Long createdAt = snapshot.child("createdAt").getValue(Long.class);
        Long reportDate = snapshot.child("reportDate").getValue(Long.class);
        long created = createdAt == null ? 0L : createdAt;
        long rd = reportDate == null ? 0L : reportDate;

        if (TextUtils.isEmpty(title)) {
            return null;
        }
        ItemReport.Status status = "FOUND".equalsIgnoreCase(type)
                ? ItemReport.Status.FOUND
                : ItemReport.Status.LOST;

        String safeCategory = com.reclaim.app.util.Categories.sanitize(category);
        String dateLabel = rd > 0L
                ? DateFormat.format("d MMM yyyy", rd).toString()
                : (created > 0L ? DateFormat.format("d MMM yyyy", created).toString() : "Recently");

        int illustration = R.drawable.ic_item_placeholder;
        int tileColor = status == ItemReport.Status.LOST
                ? R.color.tile_warm : R.color.tile_sage;

        return new ItemReport(id, title,
                description == null ? "" : description,
                location == null ? "" : location,
                dateLabel, safeCategory, status,
                illustration, tileColor, false,
                ownerUid, ownerAlias, imageUrl, created, rd);
    }

    @NonNull
    private static String friendlyError(@NonNull DatabaseError error) {
        String message = error.getMessage();
        return message == null || message.isEmpty()
                ? "The database request was rejected."
                : message;
    }

    @NonNull
    private static String describe(@Nullable Exception exception) {
        if (exception == null) {
            return "Something went wrong. Please try again.";
        }
        String message = exception.getLocalizedMessage();
        return message == null || message.isEmpty()
                ? "The request failed. Please try again."
                : message;
    }
}
