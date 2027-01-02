package io.github.karamegy.omda.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Spark Free-Tier Image Compressor & Firestore Base64 Encoder.
 * Compresses images on-device (max 640px for products / 780px for receipts, <= 95 KB)
 * using a shared bounded thread pool, EXIF orientation normalization, white background
 * compositing for transparent PNGs, and safe OOM/Throwable handling.
 */
public class FirebaseStorageHelper {

    public interface UploadCallback {
        void onProgress(int percent);
        void onSuccess(String downloadUrl);
        void onError(String message);
    }

    private static final int MAX_BYTES_TARGET = 95 * 1024; // ~95 KB raw (~127 KB Base64)
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);

    public static void uploadCompressedImage(Context context, Uri imageUri, String folder, UploadCallback callback) {
        if (context == null || imageUri == null || callback == null) return;
        final Context appCtx = context.getApplicationContext();
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        EXECUTOR.execute(() -> {
            try {
                mainHandler.post(() -> callback.onProgress(20));
                int maxDim = "receipts".equals(folder) ? 780 : 640;
                byte[] compressedBytes = compressUriToTargetBytes(appCtx, imageUri, maxDim, MAX_BYTES_TARGET);
                if (compressedBytes == null || compressedBytes.length == 0) {
                    mainHandler.post(() -> callback.onError("تعذر قراءة أو ضغط الصورة المختارة."));
                    return;
                }
                mainHandler.post(() -> callback.onProgress(75));
                String base64 = Base64.encodeToString(compressedBytes, Base64.NO_WRAP);
                String dataUri = "data:image/jpeg;base64," + base64;
                mainHandler.post(() -> {
                    callback.onProgress(100);
                    callback.onSuccess(dataUri);
                });
            } catch (Throwable t) {
                String msg = (t instanceof OutOfMemoryError)
                        ? "حجم الصورة كبير جداً على ذاكرة الجهاز، يرجى اختيار صورة أصغر."
                        : ("خطأ في ضغط الصورة: " + (t.getMessage() != null ? t.getMessage() : "خطأ غير متوقع"));
                mainHandler.post(() -> callback.onError(msg));
            }
        });
    }

    private static int readExifRotation(Context ctx, Uri uri) {
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) return 0;
            ExifInterface exif = new ExifInterface(is);
            int orient = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            if (orient == ExifInterface.ORIENTATION_ROTATE_90) return 90;
            if (orient == ExifInterface.ORIENTATION_ROTATE_180) return 180;
            if (orient == ExifInterface.ORIENTATION_ROTATE_270) return 270;
        } catch (Throwable ignored) {}
        return 0;
    }

    private static byte[] compressUriToTargetBytes(Context ctx, Uri uri, int maxDim, int maxBytes) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) return null;
            BitmapFactory.decodeStream(is, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

        int inSampleSize = 1;
        int w = bounds.outWidth;
        int h = bounds.outHeight;
        while ((w / inSampleSize) > maxDim * 2 || (h / inSampleSize) > maxDim * 2) {
            inSampleSize *= 2;
        }

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = inSampleSize;
        Bitmap decoded = null;
        Bitmap current = null;
        try {
            try (InputStream is2 = ctx.getContentResolver().openInputStream(uri)) {
                if (is2 == null) return null;
                decoded = BitmapFactory.decodeStream(is2, null, opts);
            }
            if (decoded == null) return null;

            int rotation = readExifRotation(ctx, uri);
            if (rotation != 0) {
                Matrix m = new Matrix();
                m.postRotate(rotation);
                Bitmap rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), m, true);
                if (rotated != decoded) {
                    decoded.recycle();
                    decoded = rotated;
                }
            }

            current = scaleDown(decoded, maxDim);
            if (current != decoded) {
                decoded.recycle();
                decoded = null;
            }

            // Composite onto white background so transparent PNG/WebP never turns black in JPEG
            if (current.hasAlpha()) {
                Bitmap flat = Bitmap.createBitmap(current.getWidth(), current.getHeight(), Bitmap.Config.RGB_565);
                Canvas canvas = new Canvas(flat);
                canvas.drawColor(Color.WHITE);
                canvas.drawBitmap(current, 0f, 0f, null);
                current.recycle();
                current = flat;
            }

            int quality = 75;
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            current.compress(Bitmap.CompressFormat.JPEG, quality, baos);

            while (baos.size() > maxBytes && quality > 30) {
                quality -= 10;
                baos.reset();
                current.compress(Bitmap.CompressFormat.JPEG, quality, baos);
            }

            if (baos.size() > maxBytes) {
                Bitmap smaller = scaleDown(current, 480);
                if (smaller != current) {
                    current.recycle();
                    current = smaller;
                }
                baos.reset();
                current.compress(Bitmap.CompressFormat.JPEG, 45, baos);
            }

            return baos.toByteArray();
        } finally {
            if (decoded != null && decoded != current && !decoded.isRecycled()) {
                decoded.recycle();
            }
            if (current != null && !current.isRecycled()) {
                current.recycle();
            }
        }
    }

    private static Bitmap scaleDown(Bitmap src, int maxDim) {
        int bw = src.getWidth();
        int bh = src.getHeight();
        if (bw <= maxDim && bh <= maxDim) return src;
        float ratio = Math.min((float) maxDim / bw, (float) maxDim / bh);
        int nw = Math.max(1, Math.round(bw * ratio));
        int nh = Math.max(1, Math.round(bh * ratio));
        return Bitmap.createScaledBitmap(src, nw, nh, true);
    }
}
