package io.github.karamegy.omda.util;

import android.content.Context;
import android.content.SharedPreferences;

public class I18n {
    private static final String PREF = "omda_prefs";
    private static final String KEY_LANG = "omda_lang";
    private static String currentLang = "ar";

    public static void init(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        currentLang = sp.getString(KEY_LANG, "ar");
    }

    public static boolean isEn() {
        return "en".equals(currentLang);
    }

    public static String getLang() {
        return currentLang;
    }

    public static void toggle(Context ctx) {
        currentLang = isEn() ? "ar" : "en";
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANG, currentLang)
                .apply();
    }

    public static String t(String ar, String en) {
        return isEn() ? en : ar;
    }
}
