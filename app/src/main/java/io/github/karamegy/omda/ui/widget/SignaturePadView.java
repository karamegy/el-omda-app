package io.github.karamegy.omda.ui.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.util.Base64;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

import java.io.ByteArrayOutputStream;

public class SignaturePadView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private boolean hasSigned = false;
    private float lastX = 0f;
    private float lastY = 0f;
    private float totalStrokeDist = 0f;

    public SignaturePadView(Context context) {
        super(context);
        init();
    }

    public SignaturePadView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paint.setColor(Color.parseColor("#173627"));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(6f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        setBackgroundColor(Color.WHITE);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawPath(path, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        ViewParent parent = getParent();
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                path.moveTo(x, y);
                lastX = x;
                lastY = y;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                path.lineTo(x, y);
                totalStrokeDist += (float) Math.hypot(x - lastX, y - lastY);
                lastX = x;
                lastY = y;
                if (totalStrokeDist >= 18f) {
                    hasSigned = true;
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    public boolean hasSigned() {
        return hasSigned;
    }

    public void clear() {
        path.reset();
        hasSigned = false;
        totalStrokeDist = 0f;
        invalidate();
    }

    public String toDataUrlPng() {
        int rawW = Math.max(1, getWidth());
        int rawH = Math.max(1, getHeight());
        Bitmap full = Bitmap.createBitmap(rawW, rawH, Bitmap.Config.ARGB_8888);
        Bitmap exportBmp = full;
        try {
            Canvas c = new Canvas(full);
            draw(c);
            int maxW = 480;
            if (rawW > maxW) {
                int targetH = Math.max(1, Math.round(rawH * ((float) maxW / rawW)));
                exportBmp = Bitmap.createScaledBitmap(full, maxW, targetH, true);
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            exportBmp.compress(Bitmap.CompressFormat.PNG, 90, baos);
            return "data:image/png;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
        } finally {
            if (exportBmp != full && !exportBmp.isRecycled()) exportBmp.recycle();
            if (!full.isRecycled()) full.recycle();
        }
    }
}
