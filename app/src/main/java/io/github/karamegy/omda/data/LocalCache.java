package io.github.karamegy.omda.data;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

public class LocalCache {
    private static final String PREF = "omda_offline_cache_v2";
    private static final Gson gson = new Gson();
    private static final int MAX_INLINE_DATA_URI_CHARS = 2048;
    private static final int MAX_READ_NOTIFS = 200;

    private static SharedPreferences sp(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /**
     * Persists product metadata compactly in SharedPreferences.
     * Strips large inline Base64 data URIs (>2 KB) to prevent SharedPreferences ANRs/OOMs;
     * Firestore's bounded local persistent cache serves full Base64 product images offline.
     */
    public static void saveProducts(Context ctx, List<Models.Product> list) {
        if (ctx == null || list == null) return;
        List<Models.Product> compact = new ArrayList<>(list.size());
        for (Models.Product p : list) {
            if (p == null) continue;
            Models.Product c = new Models.Product();
            c.id = p.id;
            c.name = p.name;
            c.nameEn = p.nameEn;
            c.price = p.price;
            c.wholesalePrice = p.wholesalePrice;
            c.wholesaleMinQty = p.wholesaleMinQty;
            c.category = p.category;
            c.mediaType = p.mediaType;
            c.minQty = p.minQty;
            c.isExport = p.isExport;
            c.mediaUrl = (p.mediaUrl != null && p.mediaUrl.startsWith("data:") && p.mediaUrl.length() > MAX_INLINE_DATA_URI_CHARS)
                    ? "" : (p.mediaUrl != null ? p.mediaUrl : "");
            compact.add(c);
        }
        sp(ctx).edit().putString("products", gson.toJson(compact)).apply();
    }

    public static List<Models.Product> getProducts(Context ctx) {
        if (ctx == null) return new ArrayList<>();
        String raw = sp(ctx).getString("products", null);
        if (raw == null) return new ArrayList<>();
        try {
            Type t = new TypeToken<List<Models.Product>>(){}.getType();
            List<Models.Product> res = gson.fromJson(raw, t);
            return res != null ? res : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public static void saveCategories(Context ctx, List<Models.Category> list) {
        if (ctx == null || list == null) return;
        sp(ctx).edit().putString("categories", gson.toJson(list)).apply();
    }

    public static List<Models.Category> getCategories(Context ctx) {
        if (ctx == null) return new ArrayList<>();
        String raw = sp(ctx).getString("categories", null);
        if (raw == null) return new ArrayList<>();
        try {
            Type t = new TypeToken<List<Models.Category>>(){}.getType();
            List<Models.Category> res = gson.fromJson(raw, t);
            return res != null ? res : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public static void saveMarketPrices(Context ctx, List<Models.MarketPrice> list) {
        if (ctx == null || list == null) return;
        sp(ctx).edit().putString("market_prices", gson.toJson(list)).apply();
    }

    public static List<Models.MarketPrice> getMarketPrices(Context ctx) {
        if (ctx == null) return new ArrayList<>();
        String raw = sp(ctx).getString("market_prices", null);
        if (raw == null) return new ArrayList<>();
        try {
            Type t = new TypeToken<List<Models.MarketPrice>>(){}.getType();
            List<Models.MarketPrice> res = gson.fromJson(raw, t);
            return res != null ? res : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public static void saveQualityCerts(Context ctx, List<Models.QualityCert> list) {
        if (ctx == null || list == null) return;
        sp(ctx).edit().putString("quality_certs", gson.toJson(list)).apply();
    }

    public static List<Models.QualityCert> getQualityCerts(Context ctx) {
        if (ctx == null) return new ArrayList<>();
        String raw = sp(ctx).getString("quality_certs", null);
        if (raw == null) return new ArrayList<>();
        try {
            Type t = new TypeToken<List<Models.QualityCert>>(){}.getType();
            List<Models.QualityCert> res = gson.fromJson(raw, t);
            return res != null ? res : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public static void saveCart(Context ctx, List<Models.CartItem> list) {
        if (ctx == null) return;
        sp(ctx).edit().putString("cart_items", gson.toJson(list != null ? list : new ArrayList<>())).apply();
    }

    public static List<Models.CartItem> getCart(Context ctx) {
        if (ctx == null) return new ArrayList<>();
        String raw = sp(ctx).getString("cart_items", null);
        if (raw == null) return new ArrayList<>();
        try {
            Type t = new TypeToken<List<Models.CartItem>>(){}.getType();
            List<Models.CartItem> res = gson.fromJson(raw, t);
            return res != null ? res : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public static void addToCart(Context ctx, Models.Product p, int addQty) {
        if (ctx == null || p == null || p.price <= 0 || addQty <= 0) return;
        List<Models.CartItem> cart = getCart(ctx);
        String key = (p.id != null && !p.id.isEmpty()) ? p.id : (p.name != null ? p.name : "");
        if (key.isEmpty()) return;
        for (Models.CartItem item : cart) {
            String ikey = (item.id != null && !item.id.isEmpty()) ? item.id : (item.name != null ? item.name : "");
            if (key.equals(ikey)) {
                // Always refresh live product pricing when re-adding
                item.name = p.name != null ? p.name : item.name;
                item.nameEn = p.nameEn != null ? p.nameEn : item.nameEn;
                item.price = p.price;
                item.wholesalePrice = p.wholesalePrice;
                item.wholesaleMinQty = p.wholesaleMinQty > 0 ? p.wholesaleMinQty : 20;
                item.mediaUrl = "";
                item.qty = Math.min(500, item.qty + addQty);
                saveCart(ctx, cart);
                return;
            }
        }
        Models.CartItem ci = new Models.CartItem();
        ci.id = p.id != null ? p.id : "";
        ci.name = p.name != null ? p.name : "";
        ci.nameEn = p.nameEn != null ? p.nameEn : "";
        ci.price = p.price;
        ci.wholesalePrice = p.wholesalePrice;
        ci.wholesaleMinQty = p.wholesaleMinQty > 0 ? p.wholesaleMinQty : 20;
        ci.mediaUrl = ""; // Omit large Base64 blobs from SharedPreferences cart
        ci.qty = Math.min(500, addQty);
        cart.add(ci);
        saveCart(ctx, cart);
    }

    public static int getTotalCartCount(Context ctx) {
        int sum = 0;
        for (Models.CartItem c : getCart(ctx)) sum += Math.max(0, c.qty);
        return sum;
    }

    public static void saveLocation(Context ctx, double lat, double lng) {
        if (ctx == null) return;
        sp(ctx).edit().putString("lat", String.valueOf(lat)).putString("lng", String.valueOf(lng)).apply();
    }

    public static double getSavedLat(Context ctx) {
        if (ctx == null) return 30.0444;
        try { return Double.parseDouble(sp(ctx).getString("lat", "30.0444")); } catch (Exception e) { return 30.0444; }
    }

    public static double getSavedLng(Context ctx) {
        if (ctx == null) return 31.2357;
        try { return Double.parseDouble(sp(ctx).getString("lng", "31.2357")); } catch (Exception e) { return 31.2357; }
    }

    public static void savePriceAlerts(Context ctx, List<Models.PriceAlert> alerts) {
        if (ctx == null) return;
        sp(ctx).edit().putString("price_alerts", gson.toJson(alerts != null ? alerts : new ArrayList<>())).apply();
    }

    public static List<Models.PriceAlert> getPriceAlerts(Context ctx) {
        if (ctx == null) return new ArrayList<>();
        String raw = sp(ctx).getString("price_alerts", null);
        if (raw == null) return new ArrayList<>();
        try {
            Type t = new TypeToken<List<Models.PriceAlert>>(){}.getType();
            List<Models.PriceAlert> res = gson.fromJson(raw, t);
            return res != null ? res : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public static Set<String> getReadNotifs(Context ctx) {
        if (ctx == null) return new HashSet<>();
        Set<String> set = sp(ctx).getStringSet("read_notifs", new HashSet<>());
        return new HashSet<>(set != null ? set : new HashSet<>());
    }

    public static void markNotifsRead(Context ctx, Set<String> ids) {
        if (ctx == null || ids == null) return;
        Set<String> bounded = new HashSet<>();
        Iterator<String> it = ids.iterator();
        while (it.hasNext() && bounded.size() < MAX_READ_NOTIFS) {
            String val = it.next();
            if (val != null && !val.isEmpty()) bounded.add(val);
        }
        sp(ctx).edit().putStringSet("read_notifs", bounded).apply();
    }

    /** Clears all user-specific state on sign-out so sessions never leak across accounts. */
    public static void clearUserSession(Context ctx) {
        if (ctx == null) return;
        sp(ctx).edit()
                .remove("cart_items")
                .remove("lat")
                .remove("lng")
                .remove("price_alerts")
                .remove("read_notifs")
                .apply();
    }
}
