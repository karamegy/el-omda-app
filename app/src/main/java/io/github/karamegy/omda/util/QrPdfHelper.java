package io.github.karamegy.omda.util;

import android.content.ClipData;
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
import android.widget.Toast;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.karamegy.omda.data.Models;

/**
 * Native offline QR Code generator + Official A4/A5 Invoice & Multi-Page Report PNG/PDF exporter.
 */
public class QrPdfHelper {

    private static final int MAX_REPORT_BITMAP_HEIGHT = 12000;

    public static Bitmap generateQrBitmap(String text, int sizePx) {
        if (text == null || text.isEmpty() || sizePx <= 0) return null;
        try {
            Map<EncodeHintType, Object> hints = new HashMap<>();
            hints.put(EncodeHintType.MARGIN, 1);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            BitMatrix matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints);
            int fg = Color.parseColor("#173627");
            int[] pixels = new int[sizePx * sizePx];
            for (int y = 0; y < sizePx; y++) {
                int rowOffset = y * sizePx;
                for (int x = 0; x < sizePx; x++) {
                    pixels[rowOffset + x] = matrix.get(x, y) ? fg : Color.WHITE;
                }
            }
            Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
            bmp.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx);
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    private static final class InvoiceLine {
        final String name;
        final double unitPrice;
        int qty;

        InvoiceLine(String name, double unitPrice, int qty) {
            this.name = name;
            this.unitPrice = unitPrice;
            this.qty = qty;
        }
    }

    public static Bitmap renderInvoiceBitmap(Models.Order order, boolean isA5) {
        int width = isA5 ? 595 : 842;
        int margin = isA5 ? 24 : 36;
        int lineH = isA5 ? 24 : 30;
        Map<String, InvoiceLine> grouped = new LinkedHashMap<>();
        if (order != null && order.items != null) {
            for (Models.OrderItem it : order.items) {
                if (it == null) continue;
                String name = (it.name != null && !it.name.isEmpty()) ? it.name : "صنف";
                int itemQty = Math.max(1, it.qty);
                String key = name + "|" + String.format(Locale.US, "%.2f", it.price);
                InvoiceLine existing = grouped.get(key);
                if (existing != null) {
                    existing.qty += itemQty;
                } else {
                    grouped.put(key, new InvoiceLine(name, it.price, itemQty));
                }
            }
        }
        Models.Order safeOrder = order != null ? order : new Models.Order();
        boolean hasDiscount = safeOrder.wholesaleDiscount > 0 || safeOrder.couponDiscount > 0;
        int discountRows = hasDiscount ? 1 + (safeOrder.wholesaleDiscount > 0 ? 1 : 0) + (safeOrder.couponDiscount > 0 ? 1 : 0) : 0;
        int qrSize = isA5 ? 110 : 140;
        int fixedContentHeight = 55 + 26 + 22 + 22 + (5 * lineH) + lineH + 46
                + (lineH + 14) + 14 + 32 + (discountRows * lineH) + 40 + qrSize + 80;
        if (safeOrder.transferRef != null && !safeOrder.transferRef.isEmpty()) fixedContentHeight += lineH;
        if (safeOrder.weighbridgeNetKg > 0) fixedContentHeight += lineH;
        int height = Math.min(MAX_REPORT_BITMAP_HEIGHT, Math.max(isA5 ? 720 : 960, fixedContentHeight + grouped.size() * lineH));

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

        int y = 55;
        c.drawText("مؤسسة الإخلاص للأعلاف الطبيعية والحبوب", width / 2f, y, titlePaint);
        y += 26;
        c.drawText("فاتورة مبيعات إلكترونية رسمية - منصة العمدة", width / 2f, y, subPaint);
        y += 28;

        Paint linePaint = new Paint();
        linePaint.setColor(Color.parseColor("#D4AF37"));
        linePaint.setStrokeWidth(2f);
        c.drawLine(margin, y, width - margin, y, linePaint);
        y += 30;

        String rawId = safeOrder.id != null ? safeOrder.id : "";
        String shortId = rawId.length() > 6 ? rawId.substring(0, 6) : rawId;
        float metadataWidth = width - (2 * margin);
        c.drawText(fitText(bodyPaint, "رقم الفاتورة: #" + shortId, metadataWidth), width - margin, y, bodyPaint); y += lineH;
        c.drawText(fitText(bodyPaint, "العميل: " + (safeOrder.userEmail != null && !safeOrder.userEmail.isEmpty() ? safeOrder.userEmail : "-"), metadataWidth), width - margin, y, bodyPaint); y += lineH;
        c.drawText(fitText(bodyPaint, "الهاتف: " + (safeOrder.phone != null && !safeOrder.phone.isEmpty() ? safeOrder.phone : "-"), metadataWidth), width - margin, y, bodyPaint); y += lineH;
        c.drawText(fitText(bodyPaint, "التاريخ: " + (safeOrder.date != null ? safeOrder.date : ""), metadataWidth), width - margin, y, bodyPaint); y += lineH;
        c.drawText(fitText(bodyPaint, "الدفع: " + (safeOrder.paymentType != null && !safeOrder.paymentType.isEmpty() ? safeOrder.paymentType : "-"), metadataWidth), width - margin, y, bodyPaint);
        y += lineH;

        if (safeOrder.transferRef != null && !safeOrder.transferRef.isEmpty()) {
            c.drawText(fitText(bodyPaint, "مرجع التحويل: " + safeOrder.transferRef, metadataWidth), width - margin, y, bodyPaint);
            y += lineH;
        }

        Paint statusBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        int statusColor = safeOrder.isVerifiedPaid() ? Color.parseColor("#15803D")
                : (safeOrder.isRejectedPayment() ? Color.parseColor("#DC2626")
                : (safeOrder.isPendingReview() ? Color.parseColor("#7C3AED") : Color.parseColor("#B45309")));
        statusBg.setColor(statusColor);
        c.drawRoundRect(margin, y - lineH + 4, width - margin, y + 10, 8, 8, statusBg);
        Paint statusText = new Paint(bodyPaint);
        statusText.setColor(Color.WHITE);
        statusText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        c.drawText(fitText(statusText, "حالة الدفع: " + safeOrder.paymentInvoiceText(), metadataWidth - 16), width - margin - 8, y, statusText);
        y += lineH + 16;

        Paint thBg = new Paint();
        thBg.setColor(Color.parseColor("#173627"));
        c.drawRect(margin, y, width - margin, y + lineH + 8, thBg);

        Paint thText = new Paint(Paint.ANTI_ALIAS_FLAG);
        thText.setColor(Color.WHITE);
        thText.setTextSize(isA5 ? 14f : 16f);
        thText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        thText.setTextAlign(Paint.Align.RIGHT);
        c.drawText("الصنف", width - margin - 10, y + lineH, thText);
        thText.setTextAlign(Paint.Align.LEFT);
        c.drawText("الإجمالي (ج.م)", margin + 10, y + lineH, thText);
        y += lineH + 16;

        Paint leftBody = new Paint(bodyPaint);
        leftBody.setTextAlign(Paint.Align.LEFT);
        float contentWidth = width - 2f * margin - 20;
        float amountColumnWidth = contentWidth * 0.34f;
        float nameColumnWidth = contentWidth - amountColumnWidth - 24;

        for (InvoiceLine line : grouped.values()) {
            double lineSum = line.qty * line.unitPrice;
            c.drawText(fitText(bodyPaint, line.name + " (×" + line.qty + ")", nameColumnWidth), width - margin - 10, y, bodyPaint);
            c.drawText(fitText(leftBody, String.format(Locale.US, "%,.0f ج.م", lineSum), amountColumnWidth), margin + 10, y, leftBody);
            y += lineH;
        }

        y += 14;
        c.drawLine(margin, y, width - margin, y, linePaint);
        y += 24;

        if (hasDiscount) {
            Paint summaryPaint = new Paint(bodyPaint);
            Paint summaryAmount = new Paint(leftBody);
            c.drawText("المجموع الفرعي", width - margin - 10, y, summaryPaint);
            c.drawText(fitText(summaryAmount, String.format(Locale.US, "%,.0f ج.م", safeOrder.subtotal), amountColumnWidth), margin + 10, y, summaryAmount);
            y += lineH;
            if (safeOrder.wholesaleDiscount > 0) {
                c.drawText("خصم الجملة", width - margin - 10, y, summaryPaint);
                c.drawText(fitText(summaryAmount, String.format(Locale.US, "-%,.0f ج.م", safeOrder.wholesaleDiscount), amountColumnWidth), margin + 10, y, summaryAmount);
                y += lineH;
            }
            if (safeOrder.couponDiscount > 0) {
                String couponLabel = safeOrder.couponCode == null || safeOrder.couponCode.isEmpty()
                        ? "خصم الكوبون" : "خصم الكوبون (" + safeOrder.couponCode + ")";
                c.drawText(fitText(summaryPaint, couponLabel, nameColumnWidth), width - margin - 10, y, summaryPaint);
                c.drawText(fitText(summaryAmount, String.format(Locale.US, "-%,.0f ج.م", safeOrder.couponDiscount), amountColumnWidth), margin + 10, y, summaryAmount);
                y += lineH;
            }
            y += 4;
        }

        Paint totalPaint = new Paint(titlePaint);
        totalPaint.setTextAlign(Paint.Align.RIGHT);
        c.drawText(String.format(Locale.US, "الإجمالي النهائي: %,.0f ج.م", safeOrder.total), width - margin, y, totalPaint);
        y += 28;

        if (safeOrder.weighbridgeNetKg > 0) {
            c.drawText(String.format(Locale.US, "وزن البسكول الصافي: %,.0f كجم", safeOrder.weighbridgeNetKg), width - margin, y, bodyPaint);
        }

        String payCode = safeOrder.isVerifiedPaid() ? "VERIFIED"
                : (safeOrder.isRejectedPayment() ? "REJECTED"
                : (safeOrder.isPendingReview() ? "PENDING" : "UNPAID"));
        Bitmap qr = generateQrBitmap("OMDA-INV:" + rawId + "|TOTAL:" + safeOrder.total + "|PAY:" + payCode, qrSize);
        if (qr != null) {
            try {
                c.drawBitmap(qr, margin, height - qr.getHeight() - 36, null);
            } finally {
                if (!qr.isRecycled()) qr.recycle();
            }
        }

        subPaint.setTextAlign(Paint.Align.RIGHT);
        c.drawText("منصة العمدة • مؤسسة الإخلاص - شبرامنت، الجيزة", width - margin, height - 30, subPaint);
        return bmp;
    }

    private static String fitText(Paint paint, String value, float maxWidth) {
        if (value == null) return "";
        if (maxWidth <= 0 || paint.measureText(value) <= maxWidth) return value;
        String suffix = "…";
        int end = value.length();
        while (end > 0 && paint.measureText(value.substring(0, end) + suffix) > maxWidth) {
            end -= Character.charCount(value.codePointBefore(end));
        }
        return (end > 0 ? value.substring(0, end) : "") + suffix;
    }

    public static Bitmap renderTableReportBitmap(String title, String subtitle, List<String> rows, boolean isA5) {
        int width = isA5 ? 595 : 842;
        int margin = isA5 ? 22 : 34;
        int rowH = isA5 ? 26 : 30;
        int safeCount = rows != null ? rows.size() : 0;
        int maxRows = Math.min(safeCount, (MAX_REPORT_BITMAP_HEIGHT - 260) / rowH);
        int height = Math.max(isA5 ? 760 : 1020, 260 + (maxRows * rowH));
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

        float usableWidth = width - (2f * margin) - 12f;
        int y = 55;
        c.drawText("مؤسسة الإخلاص للأعلاف الطبيعية والحبوب", width / 2f, y, head);
        y += 26;
        String safeTitle = (title != null ? title : "") + " — " + (subtitle != null ? subtitle : "");
        c.drawText(fitText(sub, safeTitle, usableWidth), width / 2f, y, sub);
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

        for (int i = 0; i < maxRows; i++) {
            if (i % 2 == 1) {
                c.drawRect(margin, y - rowH + 8, width - margin, y + 8, zebra);
            }
            c.drawText(fitText(rowPaint, rows.get(i), usableWidth), width - margin - 6, y, rowPaint);
            y += rowH;
        }
        return bmp;
    }

    private static File prepareShareFile(Context ctx, String rawName, String ext) {
        File dir = new File(ctx.getCacheDir(), "share");
        if (!dir.exists()) dir.mkdirs();
        // Prune temporary share exports older than 24 hours
        File[] existing = dir.listFiles();
        if (existing != null) {
            long cutoff = System.currentTimeMillis() - (24L * 60L * 60L * 1000L);
            for (File f : existing) {
                if (f.isFile() && f.lastModified() < cutoff) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        }
        String cleanName = (rawName != null ? rawName : "omda_export").replaceAll("[^a-zA-Z0-9._-]", "_");
        if (cleanName.isEmpty()) cleanName = "omda_export";
        return new File(dir, cleanName + "." + ext);
    }

    public static void shareBitmapAsPng(Context ctx, Bitmap bmp, String fileName, String shareTitle) {
        if (ctx == null || bmp == null) return;
        try {
            File file = prepareShareFile(ctx, fileName, "png");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 95, fos);
            }
            shareFile(ctx, file, "image/png", shareTitle);
        } catch (Exception e) {
            Toast.makeText(ctx, "تعذر تصدير الصورة: " + (e.getMessage() != null ? e.getMessage() : ""), Toast.LENGTH_SHORT).show();
        }
    }

    public static void shareBitmapAsPdf(Context ctx, Bitmap bmp, String fileName, String shareTitle, boolean isA5) {
        if (ctx == null || bmp == null) return;
        PdfDocument pdf = new PdfDocument();
        try {
            int pageW = isA5 ? 420 : 595;
            int pageH = isA5 ? 595 : 842;
            int margin = 10;
            int contentW = pageW - (2 * margin);
            int contentH = pageH - (2 * margin);

            // Fit width cleanly and paginate tall reports across multiple crisp pages
            float scale = (float) contentW / bmp.getWidth();
            int scaledTotalH = Math.round(bmp.getHeight() * scale);

            if (scaledTotalH <= contentH) {
                PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(pageW, pageH, 1).create();
                PdfDocument.Page page = pdf.startPage(info);
                page.getCanvas().drawColor(Color.WHITE);
                Rect src = new Rect(0, 0, bmp.getWidth(), bmp.getHeight());
                Rect dst = new Rect(margin, margin, margin + contentW, margin + scaledTotalH);
                page.getCanvas().drawBitmap(bmp, src, dst, null);
                pdf.finishPage(page);
            } else {
                int srcSliceH = Math.max(1, Math.round(contentH / scale));
                int pageNum = 1;
                for (int top = 0; top < bmp.getHeight(); top += srcSliceH) {
                    int bottom = Math.min(bmp.getHeight(), top + srcSliceH);
                    int dstH = Math.round((bottom - top) * scale);
                    PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(pageW, pageH, pageNum++).create();
                    PdfDocument.Page page = pdf.startPage(info);
                    page.getCanvas().drawColor(Color.WHITE);
                    Rect src = new Rect(0, top, bmp.getWidth(), bottom);
                    Rect dst = new Rect(margin, margin, margin + contentW, margin + dstH);
                    page.getCanvas().drawBitmap(bmp, src, dst, null);
                    pdf.finishPage(page);
                }
            }

            File file = prepareShareFile(ctx, fileName, "pdf");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                pdf.writeTo(fos);
            }
            shareFile(ctx, file, "application/pdf", shareTitle);
        } catch (Exception e) {
            Toast.makeText(ctx, "تعذر تصدير ملف PDF: " + (e.getMessage() != null ? e.getMessage() : ""), Toast.LENGTH_SHORT).show();
        } finally {
            pdf.close();
        }
    }

    private static void shareFile(Context ctx, File file, String mime, String title) {
        Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", file);
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType(mime);
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.putExtra(Intent.EXTRA_SUBJECT, title);
        intent.setClipData(ClipData.newRawUri(title, uri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        Intent chooser = Intent.createChooser(intent, title);
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ctx.startActivity(chooser);
    }
}
