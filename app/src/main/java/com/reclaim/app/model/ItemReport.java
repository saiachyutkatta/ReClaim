package com.reclaim.app.model;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * A single lost or found report.
 *
 * <p>Phase 1 built this model around in-memory demo content. Phase 2 extends it
 * with the cloud fields (owner, hosted photo, timestamps) while keeping the
 * original constructor so the demo data and every Phase 1 screen keep working
 * unchanged.</p>
 */
public class ItemReport {

    /** Whether the item was reported as lost or as found. */
    public enum Status {
        LOST,
        FOUND
    }

    private final String id;
    private final String name;
    private final String description;
    private final String location;
    private final String dateLabel;
    private final String category;
    private final Status status;

    @DrawableRes
    private final int illustrationRes;

    @ColorRes
    private final int tileColorRes;

    /** Sample rows are used to preview layouts and are clearly labelled as such. */
    private final boolean sample;

    /** Firebase UID of the creator, {@code null} for demo rows. */
    @Nullable
    private final String ownerUid;

    /** Public display alias of the creator, never an email address. */
    @Nullable
    private final String ownerAlias;

    /** HTTPS Cloudinary URL of the uploaded photo, {@code null} when there is none. */
    @Nullable
    private final String imageUrl;

    /** Server timestamp of when the report was written. */
    private final long createdAtMillis;

    /** When the item was lost/found, as chosen by the reporter. */
    private final long reportDateMillis;

    /** Phase 1 / demo constructor. */
    public ItemReport(@NonNull String id,
                      @NonNull String name,
                      @NonNull String description,
                      @NonNull String location,
                      @NonNull String dateLabel,
                      @NonNull String category,
                      @NonNull Status status,
                      @DrawableRes int illustrationRes,
                      @ColorRes int tileColorRes,
                      boolean sample) {
        this(id, name, description, location, dateLabel, category, status,
                illustrationRes, tileColorRes, sample,
                null, null, null, 0L, 0L);
    }

    /** Full constructor used for cloud reports. */
    public ItemReport(@NonNull String id,
                      @NonNull String name,
                      @NonNull String description,
                      @NonNull String location,
                      @NonNull String dateLabel,
                      @NonNull String category,
                      @NonNull Status status,
                      @DrawableRes int illustrationRes,
                      @ColorRes int tileColorRes,
                      boolean sample,
                      @Nullable String ownerUid,
                      @Nullable String ownerAlias,
                      @Nullable String imageUrl,
                      long createdAtMillis,
                      long reportDateMillis) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.location = location;
        this.dateLabel = dateLabel;
        this.category = category;
        this.status = status;
        this.illustrationRes = illustrationRes;
        this.tileColorRes = tileColorRes;
        this.sample = sample;
        this.ownerUid = ownerUid;
        this.ownerAlias = ownerAlias;
        this.imageUrl = imageUrl;
        this.createdAtMillis = createdAtMillis;
        this.reportDateMillis = reportDateMillis;
    }

    @NonNull
    public String getId() {
        return id;
    }

    @NonNull
    public String getName() {
        return name;
    }

    @NonNull
    public String getDescription() {
        return description;
    }

    @NonNull
    public String getLocation() {
        return location;
    }

    @NonNull
    public String getDateLabel() {
        return dateLabel;
    }

    @NonNull
    public String getCategory() {
        return category;
    }

    @NonNull
    public Status getStatus() {
        return status;
    }

    @DrawableRes
    public int getIllustrationRes() {
        return illustrationRes;
    }

    @ColorRes
    public int getTileColorRes() {
        return tileColorRes;
    }

    public boolean isSample() {
        return sample;
    }

    public boolean isLost() {
        return status == Status.LOST;
    }

    /** True for reports that were created by a signed-in user and stored in Firebase. */
    public boolean isCloudReport() {
        return !sample && ownerUid != null && !ownerUid.isEmpty();
    }

    @Nullable
    public String getOwnerUid() {
        return ownerUid;
    }

    @Nullable
    public String getOwnerAlias() {
        return ownerAlias;
    }

    @Nullable
    public String getImageUrl() {
        return imageUrl;
    }

    public long getCreatedAtMillis() {
        return createdAtMillis;
    }

    public long getReportDateMillis() {
        return reportDateMillis;
    }

    /** True when {@code uid} is the creator of this report. */
    public boolean isOwnedBy(@Nullable String uid) {
        return uid != null && !uid.isEmpty() && uid.equals(ownerUid);
    }

    /**
     * Free-text match used by the Home and Explore search fields.
     * Matches the item name, location, category and status word.
     */
    public boolean matchesQuery(String rawQuery) {
        if (rawQuery == null) {
            return true;
        }
        String query = rawQuery.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            return true;
        }
        return contains(name, query)
                || contains(location, query)
                || contains(category, query)
                || contains(status.name(), query);
    }

    private static boolean contains(String value, String lowerCaseQuery) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerCaseQuery);
    }
}
