package io.github.karamegy.omda.data;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class LocalCache {
    private static final String PREF = "omda_offline_cache_v2";
    private static final Gson gson = new Gson();

    private static SharedPreferences sp(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static void saveProducts(Context ctx, List<Models.Product> list) {
        sp(ctx).edit().putString("products", gson.toJson(list)).apply();
    }

    public static List<Models.Product> getProducts(Context ctx) {
        String raw = sp(ctx).getString("products", null);
        if (raw == null) return new ArrayList<>();
        try {
            Type t = new TypeToken<List<Models.Product>>(){}.getType();
            List<Models.Product> res = gson.fromJson(raw, t);
            return res != null ? res : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public static void saveCategories(Context ctx, List<Models.Category> list) {
        sp(ctx).edit().putString("categories", gson.toJson(list)).apply();
    }

    public static List<Models.Category> getCategories(Context ctx) {
        String raw = sp(ctx).getString("categories", null);
        if (raw == null) return new ArrayList<>();
        try {
            Type t = new TypeToken<List<Models.Category>>(){}.getType();
            List<Models.Category> res = gson.fromJson(raw, t);
            return res != null ? res : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public static void saveMarketPrices(Context ctx, List<Models.MarketPrice> list) {
        sp(ctx).edit().putString("market_prices", gson.toJson(list)).apply();
    }

    public static List<Models.MarketPrice> getMarketPrices(Context ctx) {
        String raw = sp(ctx).getString("market_prices", null);
        if (raw == null) return new ArrayList<>();
        try {
            Type t = new TypeToken<List<Models.MarketPrice>>(){}.getType();
            List<Models.MarketPrice> res = gson.fromJson(raw, t);
            return res != null ? res : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public static void saveQualityCerts(Context ctx, List<Models.QualityCert> list) {
        sp(ctx).edit().putString("quality_certs", gson.toJson(list)).apply();
    }

    public static List<Models.QualityCert> getQualityCerts(Context ctx) {
        String raw = sp(ctx).getString("quality_certs", null);
        if (raw == null) return new ArrayList<>();
        try {
            Type t = new TypeToken<List<Models.QualityCert>>(){}.getType();
            List<Models.QualityCert> res = gson.fromJson(raw, t);
            return res != null ? res : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public static void saveCart(Context ctx, List<Models.CartItem> list) {
        sp(ctx).edit().putString("cart_items", gson.toJson(list)).apply();
    }

    public static List<Models.CartItem> getCart(Context ctx) {
        String raw = sp(ctx).getString("cart_items", null);
        if (raw == null) return new ArrayList<>();
        try {
            Type t = new TypeToken<List<Models.CartItem>>(){}.getType();
            List<Models.CartItem> res = gson.fromJson(raw, t);
            return res != null ? res : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public static void addToCart(Context ctx, Models.Product p, int addQty) {
        if (p == null || p.price <= 0 || addQty <= 0) return;
        List<Models.CartItem> cart = getCart(ctx);
        String key = (p.id != null && !p.id.isEmpty()) ? p.id : p.name;
        for (Models.CartItem item : cart) {
            String ikey = (item.id != null && !item.id.isEmpty()) ? item.id : item.name;
            if (key.equals(ikey)) {
                item.qty = Math.min(500, item.qty + addQty);
                saveCart(ctx, cart);
                return;
            }
        }
        Models.CartItem ci = new Models.CartItem();
        ci.id = p.id;
        ci.name = p.name;
        ci.nameEn = p.nameEn;
        ci.price = p.price;
        ci.wholesalePrice = p.wholesalePrice;
        ci.wholesaleMinQty = p.wholesaleMinQty > 0 ? p.wholesaleMinQty : 20;
        ci.mediaUrl = p.mediaUrl;
        ci.qty = Math.min(500, addQty);
        cart.add(ci);
        saveCart(ctx, cart);
    }

    public static int getTotalCartCount(Context ctx) {
        int sum = 0;
        for (Models.CartItem c : getCart(ctx)) sum += c.qty;
        return sum;
    }

    public static void saveLocation(Context ctx, double lat, double lng) {
        sp(ctx).edit().putString("lat", String.valueOf(lat)).putString("lng", String.valueOf(lng)).apply();
    }

    public static double getSavedLat(Context ctx) {
        try { return Double.parseDouble(sp(ctx).getString("lat", "30.0444")); } catch (Exception e) { return 30.0444; }
    }

    public static double getSavedLng(Context ctx) {
        try { return Double.parseDouble(sp(ctx).getString("lng", "31.2357")); } catch (Exception e) { return 31.2357; }
    }

    public static void savePriceAlerts(Context ctx, List<Models.PriceAlert> alerts) {
        sp(ctx).edit().putString("price_alerts", gson.toJson(alerts)).apply();
    }

    public static List<Models.PriceAlert> getPriceAlerts(Context ctx) {
        String raw = sp(ctx).getString("price_alerts", null);
        if (raw == null) return new ArrayList<>();
        try {
            Type t = new TypeToken<List<Models.PriceAlert>>(){}.getType();
            List<Models.PriceAlert> res = gson.fromJson(raw, t);
            return res != null ? res : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public static Set<String> getReadNotifs(Context ctx) {
        Set<String> set = sp(ctx).getStringSet("read_notifs", new HashSet<>());
        return new HashSet<>(set != null ? set : new HashSet<>());
    }

    public static void markNotifsRead(Context ctx, Set<String> ids) {
        sp(ctx).edit().putStringSet("read_notifs", ids).apply();
    }
}
