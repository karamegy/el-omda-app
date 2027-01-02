package io.github.karamegy.omda.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.InputType;
import android.util.Base64;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions;
import com.bumptech.glide.signature.ObjectKey;

import java.net.URLEncoder;

import io.github.karamegy.omda.R;

/**
 * Reusable Luxury Royal Emerald & Gold native UI kit.
 */
public class UiKit {

    private static final LruCache<String, byte[]> BASE64_MEM_CACHE = new LruCache<String, byte[]>(4 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, byte[] value) {
            return value != null ? value.length : 0;
        }
    };

    public static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    public static LinearLayout card(Context ctx) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_card_luxury);
        int p = dp(ctx, 14);
        box.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 12);
        box.setLayoutParams(lp);
        return box;
    }

    public static LinearLayout heroCard(Context ctx) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_hero_card);
        int p = dp(ctx, 16);
        box.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 14);
        box.setLayoutParams(lp);
        box.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override
            public void onChildViewAdded(View parent, View child) {
                brightenHeroChild(child, ctx);
                if (child instanceof ViewGroup && child.getBackground() == null) {
                    attachHeroCascade((ViewGroup) child, ctx);
                }
            }
            @Override
            public void onChildViewRemoved(View parent, View child) {}
        });
        box.post(() -> brightenHeroText(box, ctx, true));
        return box;
    }

    private static void attachHeroCascade(ViewGroup vg, Context ctx) {
        vg.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override
            public void onChildViewAdded(View parent, View child) {
                brightenHeroChild(child, ctx);
                if (child instanceof ViewGroup && child.getBackground() == null) {
                    attachHeroCascade((ViewGroup) child, ctx);
                }
            }
            @Override
            public void onChildViewRemoved(View parent, View child) {}
        });
    }

    public static void brightenHeroText(ViewGroup vg, Context ctx, boolean isRoot) {
        if (vg == null || ctx == null) return;
        if (!isRoot && vg.getBackground() != null) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            brightenHeroChild(child, ctx);
        }
    }

    private static void brightenHeroChild(View child, Context ctx) {
        if (child == null || ctx == null) return;
        if (child instanceof ViewGroup) {
            brightenHeroText((ViewGroup) child, ctx, false);
        } else if (child instanceof TextView
                && !(child instanceof Button)
                && !(child instanceof EditText)
                && child.getBackground() == null) {
            TextView tv = (TextView) child;
            int cPrimary = ContextCompat.getColor(ctx, R.color.text_primary);
            int cSecondary = ContextCompat.getColor(ctx, R.color.text_secondary);
            int cMuted = ContextCompat.getColor(ctx, R.color.text_muted);
            int cGold = ContextCompat.getColor(ctx, R.color.royal_gold);
            int cGoldText = ContextCompat.getColor(ctx, R.color.royal_gold_text);
            int cBrightGold = ContextCompat.getColor(ctx, R.color.royal_gold_bright);
            int cur = tv.getCurrentTextColor();
            if (cur == cPrimary) tv.setTextColor(Color.parseColor("#F4F1EA"));
            else if (cur == cSecondary) tv.setTextColor(Color.parseColor("#A39E95"));
            else if (cur == cMuted) tv.setTextColor(Color.parseColor("#8A857C"));
            else if (cur == cGold || cur == cGoldText) tv.setTextColor(cBrightGold);
        }
    }

    public static LinearLayout bentoCard(Context ctx, boolean emeraldAccent) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(emeraldAccent ? R.drawable.bg_bento_emerald : R.drawable.bg_bento_gold);
        int p = dp(ctx, 14);
        box.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 12);
        box.setLayoutParams(lp);
        return box;
    }

    public static LinearLayout metricCell(Context ctx, String labelText, String valueText, int valueColorHex) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView tvL = new TextView(ctx);
        tvL.setText(labelText);
        tvL.setTextColor(ContextCompat.getColor(ctx, R.color.text_muted));
        tvL.setTextSize(10.5f);
        TextView tvV = new TextView(ctx);
        tvV.setText(valueText);
        tvV.setTextColor(valueColorHex);
        tvV.setTextSize(14.5f);
        tvV.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(tvL);
        col.addView(tvV);
        return col;
    }

    public static TextView heading(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(ContextCompat.getColor(ctx, R.color.royal_gold_text));
        tv.setTextSize(16f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 6);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static TextView subtext(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
        tv.setTextSize(12.5f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 8);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static TextView label(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
        tv.setTextSize(12.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 6);
        lp.bottomMargin = dp(ctx, 4);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static TextView badge(Context ctx, String text, int bgColorHex, int textColorHex) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(textColorHex);
        tv.setTextSize(11f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColorHex);
        gd.setCornerRadius(dp(ctx, 18));
        tv.setBackground(gd);
        tv.setPadding(dp(ctx, 10), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4));
        return tv;
    }

    public static EditText input(Context ctx, String hint, int inputType) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setInputType(inputType);
        et.setBackgroundResource(R.drawable.bg_input_dark);
        et.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
        et.setHintTextColor(ContextCompat.getColor(ctx, R.color.text_muted));
        et.setTextSize(13.5f);
        int ph = dp(ctx, 12);
        int pv = dp(ctx, 10);
        et.setPadding(ph, pv, ph, pv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 8);
        et.setLayoutParams(lp);
        return et;
    }

    public static EditText textInput(Context ctx, String hint) {
        return input(ctx, hint, InputType.TYPE_CLASS_TEXT);
    }

    public static EditText numberInput(Context ctx, String hint) {
        return input(ctx, hint, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
    }

    public static Spinner spinner(Context ctx, String[] items) {
        Spinner sp = new Spinner(ctx, Spinner.MODE_DIALOG);
        sp.setBackgroundResource(R.drawable.bg_input_dark);
        final int textPrimary = ContextCompat.getColor(ctx, R.color.text_primary);
        final int surfaceBg = ContextCompat.getColor(ctx, R.color.black_room_card);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(ctx, android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(textPrimary);
                    ((TextView) v).setTextSize(13.5f);
                }
                return v;
            }
            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                View v = super.getDropDownView(position, convertView, parent);
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(textPrimary);
                    v.setBackgroundColor(surfaceBg);
                    int pad = dp(ctx, 14);
                    v.setPadding(pad, pad, pad, pad);
                }
                return v;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(adapter);
        sp.setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 44));
        lp.bottomMargin = dp(ctx, 8);
        sp.setLayoutParams(lp);
        return sp;
    }

    public static Button goldButton(Context ctx, String text) {
        Button btn = new Button(ctx);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setBackgroundTintList(null);
        btn.setBackgroundResource(R.drawable.bg_gold_gradient_btn);
        btn.setTextColor(ContextCompat.getColor(ctx, R.color.on_gold));
        btn.setTextSize(13.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 44));
        lp.topMargin = dp(ctx, 6);
        btn.setLayoutParams(lp);
        return btn;
    }

    public static Button emeraldButton(Context ctx, String text) {
        Button btn = new Button(ctx);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setBackgroundTintList(null);
        btn.setBackgroundResource(R.drawable.bg_badge_emerald);
        btn.setTextColor(ContextCompat.getColor(ctx, R.color.royal_emerald_light));
        btn.setTextSize(13f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 42));
        lp.topMargin = dp(ctx, 6);
        btn.setLayoutParams(lp);
        return btn;
    }

    public static Button coloredButton(Context ctx, String text, int bgHex, int textHex) {
        Button btn = new Button(ctx);
        btn.setText(text);
        btn.setAllCaps(false);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgHex);
        gd.setCornerRadius(dp(ctx, 12));
        btn.setBackgroundTintList(null);
        btn.setBackground(gd);
        btn.setTextColor(textHex);
        btn.setTextSize(12.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setPadding(dp(ctx, 12), dp(ctx, 6), dp(ctx, 12), dp(ctx, 6));
        return btn;
    }

    public static LinearLayout row(Context ctx) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 6);
        r.setLayoutParams(lp);
        return r;
    }

    public static View divider(Context ctx) {
        View v = new View(ctx);
        v.setBackgroundColor(ContextCompat.getColor(ctx, R.color.black_room_stroke));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 1));
        lp.topMargin = dp(ctx, 8);
        lp.bottomMargin = dp(ctx, 8);
        v.setLayoutParams(lp);
        return v;
    }

    public static void toast(Context ctx, String msg) {
        if (ctx != null && msg != null && !msg.isEmpty()) {
            Toast.makeText(ctx.getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
        }
    }

    public static void copyToClipboard(Context ctx, String label, String text) {
        if (ctx == null) return;
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            toast(ctx, "تم النسخ: " + text);
        }
    }

    public static void openWhatsApp(Context ctx, String phoneDigits, String message) {
        if (ctx == null) return;
        try {
            String clean = (phoneDigits != null ? phoneDigits : "").replaceAll("[^0-9]", "");
            if (clean.startsWith("00")) clean = clean.substring(2);
            if (clean.startsWith("01")) clean = "2" + clean;
            String url = "https://wa.me/" + clean + "?text=" + URLEncoder.encode(message != null ? message : "", "UTF-8");
            ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            toast(ctx, "تعذر فتح واتساب");
        }
    }

    public static void openDialer(Context ctx, String phone) {
        if (ctx == null) return;
        try {
            ctx.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + (phone != null ? phone : ""))));
        } catch (Exception e) {
            toast(ctx, "تعذر فتح الاتصال");
        }
    }

    public static void openGoogleMapsNav(Context ctx, double lat, double lng) {
        if (ctx == null) return;
        try {
            String uri = "https://www.google.com/maps/dir/?api=1&destination=" + lat + "," + lng;
            ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(uri)));
        } catch (Exception e) {
            toast(ctx, "تعذر فتح الخريطة");
        }
    }

    public static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double R = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return R * (2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a)));
    }

    private static boolean isContextValidForGlide(Context ctx) {
        if (ctx == null) return false;
        Context cur = ctx;
        while (cur instanceof ContextWrapper) {
            if (cur instanceof Activity) {
                Activity act = (Activity) cur;
                return !act.isFinishing() && !act.isDestroyed();
            }
            cur = ((ContextWrapper) cur).getBaseContext();
        }
        return true;
    }

    public static void loadImage(ImageView iv, String mediaUrl) {
        if (iv == null) return;
        Context ctx = iv.getContext();
        if (!isContextValidForGlide(ctx)) return;
        if (mediaUrl == null || mediaUrl.trim().isEmpty()) {
            iv.setImageResource(R.drawable.ic_wheat);
            return;
        }
        String trimmed = mediaUrl.trim();
        if (trimmed.startsWith("data:image")) {
            try {
                int comma = trimmed.indexOf(',');
                if (comma > 0 && comma + 1 < trimmed.length()) {
                    String cacheKey = trimmed.length() + "_" + trimmed.hashCode();
                    byte[] bytes = BASE64_MEM_CACHE.get(cacheKey);
                    if (bytes == null) {
                        bytes = Base64.decode(trimmed.substring(comma + 1), Base64.DEFAULT);
                        if (bytes != null && bytes.length > 0 && bytes.length <= 512 * 1024) {
                            BASE64_MEM_CACHE.put(cacheKey, bytes);
                        }
                    }
                    if (bytes != null && bytes.length > 0) {
                        Glide.with(ctx)
                                .load(bytes)
                                .signature(new ObjectKey(cacheKey))
                                .placeholder(R.drawable.ic_wheat)
                                .error(R.drawable.ic_wheat)
                                .transition(DrawableTransitionOptions.withCrossFade(150))
                                .into(iv);
                        return;
                    }
                }
            } catch (Throwable ignored) {}
            iv.setImageResource(R.drawable.ic_wheat);
        } else if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            Glide.with(ctx)
                    .load(trimmed)
                    .placeholder(R.drawable.ic_wheat)
                    .error(R.drawable.ic_wheat)
                    .transition(DrawableTransitionOptions.withCrossFade(180))
                    .into(iv);
        } else {
            iv.setImageResource(R.drawable.ic_wheat);
        }
    }
}
