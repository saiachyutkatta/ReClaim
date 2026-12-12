package com.reclaim.app.util;

import android.content.Context;
import android.widget.ImageView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.RequestOptions;
import com.reclaim.app.R;

/**
 * Loads hosted report photos.
 *
 * <p>Cloudinary URLs are public HTTPS links, so they are cached normally by
 * Glide. When a report has no photo (or the photo fails to load) the Phase 1
 * illustrated placeholder is used instead, which keeps every list visually
 * consistent.</p>
 */
public final class ItemImageLoader {

    private ItemImageLoader() {
        // Utility class - not instantiable.
    }

    /** Fills a list thumbnail. */
    public static void loadThumbnail(@NonNull Context context,
                                     @NonNull ImageView target,
                                     @Nullable String url,
                                     @DrawableRes int fallback) {
        if (isBlank(url)) {
            showFallback(context, target, fallback);
            return;
        }
        target.setPadding(0, 0, 0, 0);
        target.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Glide.with(target)
                .load(url)
                .apply(new RequestOptions()
                        .placeholder(R.drawable.ic_image_placeholder)
                        .error(fallback)
                        .centerCrop()
                        .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC))
                .into(target);
    }

    /** Fills the large detail header. */
    public static void loadHero(@NonNull Context context,
                                @NonNull ImageView target,
                                @Nullable String url) {
        if (isBlank(url)) {
            target.setPadding(0, 0, 0, 0);
            target.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            Glide.with(target).clear(target);
            target.setImageResource(R.drawable.ic_item_placeholder);
            return;
        }
        target.setPadding(0, 0, 0, 0);
        target.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Glide.with(target)
                .load(url)
                .apply(new RequestOptions()
                        .placeholder(R.drawable.ic_image_placeholder)
                        .error(R.drawable.ic_item_placeholder)
                        .centerCrop()
                        .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC))
                .into(target);
    }

    private static void showFallback(@NonNull Context context,
                                     @NonNull ImageView target,
                                     @DrawableRes int fallback) {
        Glide.with(target).clear(target);
        int pad = Math.round(8 * context.getResources().getDisplayMetrics().density);
        target.setPadding(pad, pad, pad, pad);
        target.setScaleType(ImageView.ScaleType.FIT_CENTER);
        target.setImageResource(fallback);
    }

    public static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }
}
