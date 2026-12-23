package io.github.karamegy.omda.util;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import androidx.core.content.FileProvider;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.karamegy.omda.data.Models;

/**
 * Native offline QR Code generator + Official A4/A5 Invoice & Report PNG/PDF exporter.
 */
public class QrPdfHelper {

    public static Bitmap generateQrBitmap(String text, int sizePx) {
        try {
            Map<EncodeHintType, Object> hints = new HashMap<>();
            hints.put(EncodeHintType.MARGIN, 1);
            BitMatrix matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints);
            Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
            for (int x = 0; x < sizePx; x++) {
                for (int y = 0; y < sizePx; y++) {
                    bmp.setPixel(x, y, matrix.get(x, y) ? Color.parseColor("#173627") : Color.WHITE);
                }
            }
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    public static Bitmap renderInvoiceBitmap(Models.Order order, boolean isA5) {
        int width = isA5 ? 595 : 842;
        int margin = isA5 ? 24 : 36;
        int lineH = isA5 ? 24 : 30;
        int itemCount = order.items != null ? order.items.size() : 0;
        int height = Math.max(isA5 ? 720 : 960, 460 + (itemCount * lineH));

        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(Color.WHITE);

        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setColor(Color.parseColor("#173627"));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(4f);
        c.drawRect(10, 10, width - 10, height - 10, borderPaint);

        Paint goldBar = new Paint();
        goldBar.setColor(Color.parseColor("#D4AF37"));
        c.drawRect(10, 10, width - 10, 22, goldBar);

        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.parseColor("#173627"));
        titlePaint.setTextSize(isA5 ? 22f : 28f);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        titlePaint.setTextAlign(Paint.Align.CENTER);

        Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subPaint.setColor(Color.parseColor("#4B5563"));
        subPaint.setTextSize(isA5 ? 14f : 17f);
        subPaint.setTextAlign(Paint.Align.CENTER);

        Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setColor(Color.parseColor("#111827"));
        bodyPaint.setTextSize(isA5 ? 14f : 17f);
        bodyPaint.setTextAlign(Paint.Align.RIGHT);

        int y = 64;
        c.drawText("مؤسسة الإخلاص للأعلاف الطبيعية والحبوب", width / 2f, y, titlePaint);
        y += 26;
        c.drawText("فاتورة مبيعات إلكترونية رسمية - منصة العمدة", width / 2f, y, subPaint);
        y += 28;

        Paint linePaint = new Paint();
        linePaint.setColor(Color.parseColor("#D4AF37"));
        linePaint.setStrokeWidth(2f);
        c.drawLine(margin, y, width - margin, y, linePaint);
        y += 30;

        String shortId = order.id != null && order.id.length() > 6 ? order.id.substring(0, 6) : order.id;
        c.drawText("رقم الفاتورة: #" + shortId, width - margin, y, bodyPaint); y += lineH;
        c.drawText("العميل: " + order.userEmail, width - margin, y, bodyPaint); y += lineH;
        c.drawText("الهاتف: " + (order.phone != null ? order.phone : "-"), width - margin, y, bodyPaint); y += lineH;
        c.drawText("التاريخ: " + (order.date != null ? order.date : ""), width - margin, y, bodyPaint); y += lineH;
        c.drawText("الدفع: " + (order.paymentType != null ? order.paymentType : "-") + " | الحالة: " + (order.status != null ? order.status : ""), width - margin, y, bodyPaint);
        y += 18;

        Paint thBg = new Paint();
        thBg.setColor(Color.parseColor("#173627"));
        c.drawRect(margin, y, width - margin, y + lineH + 6, thBg);

        Paint thText = new Paint(Paint.ANTI_ALIAS_FLAG);
        thText.setColor(Color.WHITE);
        thText.setTextSize(isA5 ? 14f : 16f);
        thText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        thText.setTextAlign(Paint.Align.RIGHT);
        c.drawText("الصنف", width - margin - 10, y + lineH - 4, thText);
        thText.setTextAlign(Paint.Align.LEFT);
        c.drawText("السعر (ج.م)", margin + 10, y + lineH - 4, thText);
        y += lineH + 14;

        // Group items
        Map<String, Integer> qtyMap = new HashMap<>();
        Map<String, Double> priceMap = new HashMap<>();
        if (order.items != null) {
            for (Models.OrderItem it : order.items) {
                String k = it.name != null ? it.name : "صنف";
                qtyMap.put(k, (qtyMap.containsKey(k) ? qtyMap.get(k) : 0) + 1);
                priceMap.put(k, it.price);
            }
        }
        Paint leftBody = new Paint(bodyPaint);
        leftBody.setTextAlign(Paint.Align.LEFT);

        for (Map.Entry<String, Integer> entry : qtyMap.entrySet()) {
            String name = entry.getKey();
            int q = entry.getValue();
            double lineSum = q * (priceMap.containsKey(name) ? priceMap.get(name) : 0);
            c.drawText(name + " (×" + q + ")", width - margin - 10, y, bodyPaint);
            c.drawText(String.format(Locale.US, "%,.0f ج.م", lineSum), margin + 10, y, leftBody);
            y += lineH;
        }

        y += 14;
        c.drawLine(margin, y, width - margin, y, linePaint);
        y += 32;

        Paint totalPaint = new Paint(titlePaint);
        totalPaint.setTextAlign(Paint.Align.RIGHT);
        c.drawText(String.format(Locale.US, "الإجمالي النهائي: %,.0f ج.م", order.total), width - margin, y, totalPaint);
        y += 28;

        if (order.weighbridgeNetKg > 0) {
            c.drawText(String.format(Locale.US, "وزن البسكول الصافي: %,.0f كجم", order.weighbridgeNetKg), width - margin, y, bodyPaint);
            y += lineH;
        }

        Bitmap qr = generateQrBitmap("OMDA-INV:" + order.id + "|TOTAL:" + order.total, isA5 ? 110 : 140);
        if (qr != null) {
            c.drawBitmap(qr, margin, height - qr.getHeight() - 36, null);
        }

        subPaint.setTextAlign(Paint.Align.RIGHT);
        c.drawText("منصة العمدة • مؤسسة الإخلاص - شبرامنت، الجيزة", width - margin, height - 30, subPaint);
        return bmp;
    }

    public static Bitmap renderTableReportBitmap(String title, String subtitle, List<String> rows, boolean isA5) {
        int width = isA5 ? 595 : 842;
        int margin = isA5 ? 22 : 34;
        int rowH = isA5 ? 26 : 30;
        int height = Math.max(isA5 ? 760 : 1020, 260 + (rows.size() * rowH));
        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(Color.WHITE);

        Paint border = new Paint();
        border.setColor(Color.parseColor("#173627"));
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(4f);
        c.drawRect(8, 8, width - 8, height - 8, border);

        Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
        head.setColor(Color.parseColor("#173627"));
        head.setTextSize(isA5 ? 20f : 26f);
        head.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        head.setTextAlign(Paint.Align.CENTER);

        Paint sub = new Paint(Paint.ANTI_ALIAS_FLAG);
        sub.setColor(Color.parseColor("#475569"));
        sub.setTextSize(isA5 ? 13f : 16f);
        sub.setTextAlign(Paint.Align.CENTER);

        int y = 55;
        c.drawText("مؤسسة الإخلاص للأعلاف الطبيعية والحبوب", width / 2f, y, head);
        y += 26;
        c.drawText(title + " — " + subtitle, width / 2f, y, sub);
        y += 22;
        String dateStr = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
        c.drawText("تاريخ التصدير: " + dateStr + " | المقاس: " + (isA5 ? "A5" : "A4"), width / 2f, y, sub);
        y += 28;

        Paint rowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rowPaint.setColor(Color.parseColor("#111827"));
        rowPaint.setTextSize(isA5 ? 12.5f : 15f);
        rowPaint.setTextAlign(Paint.Align.RIGHT);

        Paint zebra = new Paint();
        zebra.setColor(Color.parseColor("#F1F5F9"));

        for (int i = 0; i < rows.size(); i++) {
            if (i % 2 == 1) {
                c.drawRect(margin, y - rowH + 8, width - margin, y + 8, zebra);
            }
            c.drawText(rows.get(i), width - margin - 6, y, rowPaint);
            y += rowH;
        }
        return bmp;
    }

    public static void shareBitmapAsPng(Context ctx, Bitmap bmp, String fileName, String shareTitle) {
        try {
            File file = new File(ctx.getCacheDir(), fileName + ".png");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 95, fos);
            }
            shareFile(ctx, file, "image/png", shareTitle);
        } catch (Exception ignored) {}
    }

    public static void shareBitmapAsPdf(Context ctx, Bitmap bmp, String fileName, String shareTitle, boolean isA5) {
        try {
            int pageW = isA5 ? 420 : 595;
            int pageH = isA5 ? 595 : 842;
            PdfDocument pdf = new PdfDocument();
            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(pageW, pageH, 1).create();
            PdfDocument.Page page = pdf.startPage(info);
            Rect src = new Rect(0, 0, bmp.getWidth(), bmp.getHeight());
            float scale = Math.min((float) (pageW - 20) / bmp.getWidth(), (float) (pageH - 20) / bmp.getHeight());
            int dstW = Math.round(bmp.getWidth() * scale);
            int dstH = Math.round(bmp.getHeight() * scale);
            Rect dst = new Rect(10, 10, 10 + dstW, 10 + dstH);
            page.getCanvas().drawColor(Color.WHITE);
            page.getCanvas().drawBitmap(bmp, src, dst, null);
            pdf.finishPage(page);

            File file = new File(ctx.getCacheDir(), fileName + ".pdf");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                pdf.writeTo(fos);
            }
            pdf.close();
            shareFile(ctx, file, "application/pdf", shareTitle);
        } catch (Exception ignored) {}
    }

    private static void shareFile(Context ctx, File file, String mime, String title) {
        Uri uri = FileProvider.getUriForFile(ctx, "io.github.karamegy.omda.fileprovider", file);
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType(mime);
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.putExtra(Intent.EXTRA_SUBJECT, title);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ctx.startActivity(Intent.createChooser(intent, title));
    }
}
