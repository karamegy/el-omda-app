package io.github.karamegy.omda.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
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

import java.net.URLEncoder;

import io.github.karamegy.omda.R;

/**
 * Reusable Luxury Black Room + Royal Emerald & Gold native UI kit.
 */
public class UiKit {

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
        box.post(() -> brightenHeroText(box, ctx, true));
        return box;
    }

    private static void brightenHeroText(android.view.ViewGroup vg, Context ctx, boolean isRoot) {
        if (!isRoot && vg.getBackground() != null) return;
        int cPrimary = ContextCompat.getColor(ctx, R.color.text_primary);
        int cSecondary = ContextCompat.getColor(ctx, R.color.text_secondary);
        int cMuted = ContextCompat.getColor(ctx, R.color.text_muted);
        int cGold = ContextCompat.getColor(ctx, R.color.royal_gold);
        int cBrightGold = ContextCompat.getColor(ctx, R.color.royal_gold_bright);
        int cSoftWhite = android.graphics.Color.parseColor("#E6F0EB");
        int cMutedLight = android.graphics.Color.parseColor("#C8DDD1");
        for (int i = 0; i < vg.getChildCount(); i++) {
            android.view.View child = vg.getChildAt(i);
            if (child instanceof android.view.ViewGroup) {
                brightenHeroText((android.view.ViewGroup) child, ctx, false);
            } else if (child instanceof android.widget.TextView
                    && !(child instanceof android.widget.Button)
                    && !(child instanceof android.widget.EditText)
                    && child.getBackground() == null) {
                android.widget.TextView tv = (android.widget.TextView) child;
                int cur = tv.getCurrentTextColor();
                if (cur == cPrimary) tv.setTextColor(android.graphics.Color.WHITE);
                else if (cur == cSecondary) tv.setTextColor(cSoftWhite);
                else if (cur == cMuted) tv.setTextColor(cMutedLight);
                else if (cur == cGold) tv.setTextColor(cBrightGold);
            }
        }
    }


    public static TextView heading(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(ContextCompat.getColor(ctx, R.color.royal_gold));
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
        gd.setCornerRadius(dp(ctx, 8));
        tv.setBackground(gd);
        tv.setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3));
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
        ArrayAdapter<String> adapter = new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(adapter);
        sp.setPadding(dp(ctx, 8), dp(ctx, 6), dp(ctx, 8), dp(ctx, 6));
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
        btn.setTextColor(Color.BLACK);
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
        btn.setTextColor(ContextCompat.getColor(ctx, R.color.royal_gold_bright));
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
        gd.setCornerRadius(dp(ctx, 10));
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
        if (ctx != null) Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
    }

    public static void copyToClipboard(Context ctx, String label, String text) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            toast(ctx, "تم النسخ: " + text);
        }
    }

    public static void openWhatsApp(Context ctx, String phoneDigits, String message) {
        try {
            String clean = phoneDigits.replaceAll("[^0-9]", "");
            if (clean.startsWith("01")) clean = "2" + clean;
            String url = "https://wa.me/" + clean + "?text=" + URLEncoder.encode(message, "UTF-8");
            ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            toast(ctx, "تعذر فتح واتساب");
        }
    }

    public static void openDialer(Context ctx, String phone) {
        try {
            ctx.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone)));
        } catch (Exception e) {
            toast(ctx, "تعذر فتح الاتصال");
        }
    }

    public static void openGoogleMapsNav(Context ctx, double lat, double lng) {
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

    public static void loadImage(ImageView iv, String mediaUrl) {
        if (iv == null) return;
        if (mediaUrl == null || mediaUrl.trim().isEmpty()) {
            iv.setImageResource(R.drawable.ic_wheat);
            return;
        }
        String trimmed = mediaUrl.trim();
        if (trimmed.startsWith("data:image")) {
            try {
                int comma = trimmed.indexOf(',');
                if (comma > 0 && comma + 1 < trimmed.length()) {
                    byte[] bytes = Base64.decode(trimmed.substring(comma + 1), Base64.DEFAULT);
                    Glide.with(iv.getContext())
                            .load(bytes)
                            .placeholder(R.drawable.ic_wheat)
                            .error(R.drawable.ic_wheat)
                            .transition(DrawableTransitionOptions.withCrossFade(180))
                            .into(iv);
                    return;
                }
            } catch (Exception ignored) {
            }
            iv.setImageResource(R.drawable.ic_wheat);
        } else if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            Glide.with(iv.getContext())
                    .load(trimmed)
                    .placeholder(R.drawable.ic_wheat)
                    .error(R.drawable.ic_wheat)
                    .transition(DrawableTransitionOptions.withCrossFade(200))
                    .into(iv);
        } else {
            iv.setImageResource(R.drawable.ic_wheat);
        }
    }
}
