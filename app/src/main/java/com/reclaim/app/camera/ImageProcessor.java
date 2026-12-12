package com.reclaim.app.camera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.UUID;

/**
 * Decodes a source image into a manageable JPEG that is safe to upload.
 *
 * <p>Large phone photographs are downscaled to roughly 1600 px on the longest
 * side, rotated according to their EXIF orientation and recompressed to a
 * quality that typically lands between 1 and 2 MB. All of this happens on a
 * background thread.</p>
 */
public final class ImageProcessor {

    private static final String TAG = "ImageProcessor";
    private static final int MAX_DIMENSION = 1600;
    private static final int JPEG_QUALITY = 82;

    private ImageProcessor() {
        // Utility class - not instantiable.
    }

    /** Folder used for photographs that have not yet been uploaded. */
    public static File pendingDirectory(@NonNull Context context) {
        File dir = new File(context.getFilesDir(), "pending_photos");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    /**
     * Compresses {@code source} into a JPEG. Returns the resulting file, or
     * {@code null} when the image could not be decoded.
     */
    @Nullable
    public static File compress(@NonNull Context context, @NonNull Uri source) {
        try {
            int[] dimensions = readDimensions(context, source);
            int sampleSize = calculateSampleSize(dimensions[0], dimensions[1]);

            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sampleSize;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;

            Bitmap decoded;
            try (InputStream stream = context.getContentResolver().openInputStream(source)) {
                decoded = android.graphics.BitmapFactory.decodeStream(stream, null, options);
            }
            if (decoded == null) {
                return null;
            }

            int orientation = readOrientation(context, source);
            Matrix matrix = rotationMatrix(orientation);
            if (!matrix.isIdentity()) {
                Bitmap rotated = Bitmap.createBitmap(decoded, 0, 0,
                        decoded.getWidth(), decoded.getHeight(), matrix, true);
                if (rotated != decoded) {
                    decoded.recycle();
                    decoded = rotated;
                }
            }

            // Scale down to the target dimension if needed.
            int longest = Math.max(decoded.getWidth(), decoded.getHeight());
            if (longest > MAX_DIMENSION) {
                float scale = MAX_DIMENSION / (float) longest;
                int width = Math.round(decoded.getWidth() * scale);
                int height = Math.round(decoded.getHeight() * scale);
                Bitmap scaled = Bitmap.createScaledBitmap(decoded, width, height, true);
                if (scaled != decoded) {
                    decoded.recycle();
                    decoded = scaled;
                }
            }

            File output = new File(pendingDirectory(context),
                    "report_" + UUID.randomUUID() + ".jpg");
            try (FileOutputStream stream = new FileOutputStream(output)) {
                decoded.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream);
                stream.flush();
            }
            decoded.recycle();
            return output;
        } catch (Exception e) {
            Log.e(TAG, "Image compression failed", e);
            return null;
        }
    }

    private static int[] readDimensions(@NonNull Context context, @NonNull Uri source) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream stream = context.getContentResolver().openInputStream(source)) {
            android.graphics.BitmapFactory.decodeStream(stream, null, bounds);
        } catch (Exception ignored) {
            // Fall through with 0,0, which disables sampling.
        }
        return new int[]{Math.max(bounds.outWidth, 1), Math.max(bounds.outHeight, 1)};
    }

    private static int calculateSampleSize(int width, int height) {
        int longest = Math.max(width, height);
        int sampleSize = 1;
        while (longest / sampleSize > MAX_DIMENSION * 2) {
            sampleSize *= 2;
        }
        return sampleSize;
    }

    private static int readOrientation(@NonNull Context context, @NonNull Uri source) {
        try (InputStream stream = context.getContentResolver().openInputStream(source)) {
            if (stream == null) {
                return ExifInterface.ORIENTATION_NORMAL;
            }
            ExifInterface exif = new ExifInterface(stream);
            return exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
        } catch (Exception e) {
            return ExifInterface.ORIENTATION_NORMAL;
        }
    }

    @NonNull
    private static Matrix rotationMatrix(int orientation) {
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.postRotate(90f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.postRotate(180f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.postRotate(270f);
                break;
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.postScale(1f, -1f);
                break;
            default:
                // No rotation required.
                break;
        }
        return matrix;
    }
}
