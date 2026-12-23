package io.github.karamegy.omda.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.concurrent.Executors;

/**
 * Spark Free-Tier Image Compressor & Firestore Base64 Encoder.
 * Compresses images on-device (max 640px for products / 780px for receipts, <= 95 KB)
 * and outputs a compact "data:image/jpeg;base64,..." URI stored directly inside Firestore.
 * When Blaze billing is enabled later, only this single class needs switching to Firebase Storage.
 */
public class FirebaseStorageHelper {

    public interface UploadCallback {
        void onProgress(int percent);
        void onSuccess(String downloadUrl);
        void onError(String message);
    }

    private static final int MAX_BYTES_TARGET = 95 * 1024; // ~95 KB raw (~127 KB Base64) - safe & fast for Firestore

    public static void uploadCompressedImage(Context context, Uri imageUri, String folder, UploadCallback callback) {
        Handler mainHandler = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                mainHandler.post(() -> callback.onProgress(20));
                int maxDim = "receipts".equals(folder) ? 780 : 640;
                byte[] compressedBytes = compressUriToTargetBytes(context, imageUri, maxDim, MAX_BYTES_TARGET);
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
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError("خطأ في ضغط الصورة: " + e.getMessage()));
            }
        });
    }

    private static byte[] compressUriToTargetBytes(Context ctx, Uri uri, int maxDim, int maxBytes) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(is, null, bounds);
        }

        int inSampleSize = 1;
        int w = bounds.outWidth;
        int h = bounds.outHeight;
        while ((w / inSampleSize) > maxDim * 2 || (h / inSampleSize) > maxDim * 2) {
            inSampleSize *= 2;
        }

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = inSampleSize;
        Bitmap decoded;
        try (InputStream is2 = ctx.getContentResolver().openInputStream(uri)) {
            decoded = BitmapFactory.decodeStream(is2, null, opts);
        }
        if (decoded == null) return null;

        Bitmap current = scaleDown(decoded, maxDim);
        if (current != decoded) decoded.recycle();

        int quality = 75;
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        current.compress(Bitmap.CompressFormat.JPEG, quality, baos);

        // Adaptive quality reduction to guarantee compact Firestore size
        while (baos.size() > maxBytes && quality > 30) {
            quality -= 10;
            baos.reset();
            current.compress(Bitmap.CompressFormat.JPEG, quality, baos);
        }

        // If still larger than target, scale down once more
        if (baos.size() > maxBytes) {
            Bitmap smaller = scaleDown(current, 480);
            if (smaller != current) {
                current.recycle();
                current = smaller;
            }
            baos.reset();
            current.compress(Bitmap.CompressFormat.JPEG, 45, baos);
        }

        current.recycle();
        return baos.toByteArray();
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
