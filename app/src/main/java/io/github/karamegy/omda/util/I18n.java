package io.github.karamegy.omda.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

public class I18n {
    private static final String PREF = "omda_prefs";
    private static final String KEY_LANG = "omda_lang";
    private static volatile String currentLang = "ar";

    public static void init(Context ctx) {
        if (ctx == null) return;
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
        currentLang = sp.getString(KEY_LANG, "ar");
        applySystemLocale(currentLang);
    }

    public static boolean isEn() {
        return "en".equals(currentLang);
    }

    public static String getLang() {
        return currentLang;
    }

    public static void toggle(Context ctx) {
        currentLang = isEn() ? "ar" : "en";
        if (ctx != null) {
            ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LANG, currentLang)
                    .apply();
        }
        applySystemLocale(currentLang);
    }

    private static void applySystemLocale(String langTag) {
        try {
            LocaleListCompat desired = LocaleListCompat.forLanguageTags(langTag);
            LocaleListCompat current = AppCompatDelegate.getApplicationLocales();
            if (!desired.equals(current)) {
                AppCompatDelegate.setApplicationLocales(desired);
            }
        } catch (Throwable ignored) {}
    }

    public static String t(String ar, String en) {
        return isEn() ? en : ar;
    }
}
