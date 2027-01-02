package io.github.karamegy.omda.data;

import android.util.Log;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Unified Firestore repository using on-demand get() synchronization (Offline-First).
 * Preserves 100% schema compatibility with existing El-Omda Firestore collections.
 */
public class FirebaseRepo {
    private static final String TAG = "FirebaseRepo";

    public static final String EXPORT_WHATSAPP = "201114099799";
    public static final String EXPORT_PHONE = "+201114099799";
    public static final String SUPER_ADMIN_EMAIL = "haretg@gmail.com";
    public static final String SUPER_ADMIN_EMAIL_2 = "karamegy@gmail.com";

    public static boolean isSuperAdminEmail(String email) {
        return email != null && (SUPER_ADMIN_EMAIL.equalsIgnoreCase(email.trim()) || SUPER_ADMIN_EMAIL_2.equalsIgnoreCase(email.trim()));
    }

    public static volatile String currentRole = "customer";
    public static volatile String currentPhone = "";
    public static volatile double currentCreditLimit = 50000;
    public static volatile Models.PaymentConfig paymentConfig = new Models.PaymentConfig();
    public static volatile Models.ExportSettings exportSettings = new Models.ExportSettings();

    public interface DataCallback<T> {
        void onSuccess(T data);
        void onError(String error);
    }

    public static FirebaseFirestore db() {
        return FirebaseFirestore.getInstance();
    }

    public static FirebaseUser currentUser() {
        return FirebaseAuth.getInstance().getCurrentUser();
    }

    public static String currentEmail() {
        FirebaseUser u = currentUser();
        return (u != null && u.getEmail() != null) ? u.getEmail().trim() : "";
    }

    public static String normalizedEmail(String email) {
        return email != null ? email.trim().toLowerCase(Locale.US) : "";
    }

    public static void resetSession() {
        currentRole = "customer";
        currentPhone = "";
        currentCreditLimit = 50000;
    }

    public static boolean isAdmin() {
        return currentUser() != null
                && ("admin".equals(currentRole) || isSuperAdminEmail(currentEmail()));
    }

    /** Admin, Assistant Manager, or Accountant (financial/transfer approval privileges). */
    public static boolean isManagerOrAccountant() {
        return currentUser() != null
                && (Arrays.asList("admin", "assistant_manager", "accountant").contains(currentRole)
                    || isSuperAdminEmail(currentEmail()));
    }

    public static boolean isStaff() {
        return currentUser() != null
                && (Arrays.asList("admin", "assistant_manager", "accountant", "employee").contains(currentRole)
                    || isSuperAdminEmail(currentEmail()));
    }

    public static boolean isDriver() {
        return currentUser() != null
                && (Arrays.asList("driver", "admin", "assistant_manager").contains(currentRole)
                    || isSuperAdminEmail(currentEmail()));
    }

    public static String nowIso() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
        return sdf.format(new Date());
    }

    public static String todayDate() {
        return new SimpleDateFormat("yyyy/MM/dd", Locale.US).format(new Date());
    }

    public static String nowTime() {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
    }

    public static String errMsg(Exception e) {
        return (e != null && e.getMessage() != null && !e.getMessage().isEmpty())
                ? e.getMessage() : "تعذر الاتصال بالخادم، حاول مرة أخرى.";
    }

    public static double num(Object o, double fallback) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        if (o instanceof String) {
            try { return Double.parseDouble(((String) o).trim()); } catch (Exception ignored) {}
        }
        return fallback;
    }

    public static String str(Object o, String fallback) {
        return o != null ? String.valueOf(o) : fallback;
    }

    public static String timestampStr(Object o) {
        if (o == null) return "";
        if (o instanceof Timestamp) {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
            return sdf.format(((Timestamp) o).toDate());
        }
        if (o instanceof Date) {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
            return sdf.format((Date) o);
        }
        return String.valueOf(o);
    }

    public static void fetchCurrentUserProfile(DataCallback<Models.UserAccount> cb) {
        FirebaseUser u = currentUser();
        if (u == null || u.getEmail() == null || u.getEmail().trim().isEmpty()) {
            resetSession();
            cb.onSuccess(null);
            return;
        }
        String email = u.getEmail().trim();
        String lower = email.toLowerCase(Locale.US);
        db().collection("users").document(email).get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists() && !lower.equals(email)) {
                        db().collection("users").document(lower).get()
                                .addOnSuccessListener(doc2 -> applyUserDoc(u, lower, doc2, cb))
                                .addOnFailureListener(e -> {
                                    resetSession();
                                    if (isSuperAdminEmail(email)) currentRole = "admin";
                                    cb.onError(errMsg(e));
                                });
                    } else {
                        applyUserDoc(u, doc.exists() ? email : lower, doc, cb);
                    }
                })
                .addOnFailureListener(e -> {
                    resetSession();
                    if (isSuperAdminEmail(email)) currentRole = "admin";
                    cb.onError(errMsg(e));
                });
    }

    private static void applyUserDoc(FirebaseUser u, String docId, DocumentSnapshot doc, DataCallback<Models.UserAccount> cb) {
        Models.UserAccount acc = new Models.UserAccount();
        acc.email = docId;
        if (doc.exists()) {
            acc.name = str(doc.get("name"), u.getDisplayName() != null ? u.getDisplayName() : "عميل");
            String r = str(doc.get("role"), "");
            if (r.isEmpty()) r = str(doc.get("rol"), "");
            if (r.isEmpty()) r = str(doc.get("col"), "customer");
            acc.role = isSuperAdminEmail(docId) ? "admin" : r;
            acc.phone = str(doc.get("phone"), "");
            acc.lat = num(doc.get("lat"), 30.0444);
            acc.lng = num(doc.get("lng"), 31.2357);
            acc.creditLimit = num(doc.get("creditLimit"), 50000);
        } else {
            acc.name = u.getDisplayName() != null ? u.getDisplayName() : "عميل";
            acc.role = isSuperAdminEmail(docId) ? "admin" : "customer";
            Map<String, Object> init = new HashMap<>();
            init.put("email", docId);
            init.put("name", acc.name);
            init.put("role", "customer");
            init.put("phone", "");
            init.put("createdAt", nowIso());
            db().collection("users").document(docId).set(init, SetOptions.merge())
                    .addOnFailureListener(e -> Log.w(TAG, "User profile init write failed: " + errMsg(e)));
        }
        currentRole = acc.role;
        currentPhone = acc.phone;
        currentCreditLimit = acc.creditLimit > 0 ? acc.creditLimit : 50000;
        cb.onSuccess(acc);
    }

    public static void fetchCategories(DataCallback<List<Models.Category>> cb) {
        db().collection("categories").limit(60).get()
                .addOnSuccessListener(snap -> {
                    List<Models.Category> list = new ArrayList<>();
                    boolean hasExport = false;
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        Models.Category c = new Models.Category();
                        c.id = d.getId();
                        c.name = str(d.get("name"), d.getId());
                        c.nameEn = str(d.get("nameEn"), "");
                        c.icon = str(d.get("icon"), "");
                        if ("export_feed".equals(c.id)) hasExport = true;
                        list.add(c);
                    }
                    if (!hasExport) {
                        list.add(new Models.Category("export_feed", "التصدير والجملة B2B", "Export & Wholesale B2B"));
                    }
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(errMsg(e)));
    }

    public static void fetchProducts(DataCallback<List<Models.Product>> cb) {
        db().collection("products").limit(200).get()
                .addOnSuccessListener(snap -> {
                    List<Models.Product> list = new ArrayList<>();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        Models.Product p = new Models.Product();
                        p.id = d.getId();
                        p.name = str(d.get("name"), "");
                        p.nameEn = str(d.get("nameEn"), "");
                        p.price = num(d.get("price"), 0);
                        p.wholesalePrice = num(d.get("wholesalePrice"), 0);
                        p.wholesaleMinQty = (int) num(d.get("wholesaleMinQty"), 20);
                        p.category = str(d.get("category"), "");
                        p.mediaUrl = str(d.get("mediaUrl"), "");
                        p.mediaType = str(d.get("mediaType"), "image");
                        p.minQty = str(d.get("minQty"), "20 طن (حاوية)");
                        Object expObj = d.get("isExport");
                        p.isExport = expObj instanceof Boolean && (Boolean) expObj;
                        list.add(p);
                    }
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(errMsg(e)));
    }

    public static List<Models.MarketPrice> defaultMarketPrices() {
        List<Models.MarketPrice> list = new ArrayList<>();
        list.add(new Models.MarketPrice("def_corn", "ذرة صفراء أرجنتيني / برازيلي", "Argentine / Brazilian Yellow Corn", 14200, "طن صب أرض الميناء", "stable", "ثبات"));
        list.add(new Models.MarketPrice("def_soya", "كسب فول صويا 46% محلي ومستورد", "Soybean Meal 46% Local & Imported", 22800, "طن معبأ أرض المصنع", "down", "-150 ج.م"));
        list.add(new Models.MarketPrice("def_bran", "ردة خشنة نخالة قمح ممتازة", "Coarse Wheat Bran Grade A", 11500, "طن معبأ", "up", "+100 ج.م"));
        list.add(new Models.MarketPrice("def_broiler", "علف بادي تسمين سوبر 23%", "Super Broiler Starter Feed 23%", 21400, "طن معبأ (شكارة 50 كجم)", "stable", "ثبات"));
        return list;
    }

    public static void fetchMarketPrices(DataCallback<List<Models.MarketPrice>> cb) {
        db().collection("market_prices").limit(80).get()
                .addOnSuccessListener(snap -> {
                    List<Models.MarketPrice> list = new ArrayList<>();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        Models.MarketPrice m = new Models.MarketPrice();
                        m.id = d.getId();
                        m.nameAr = str(d.get("nameAr"), "");
                        m.nameEn = str(d.get("nameEn"), "");
                        m.price = num(d.get("price"), 0);
                        m.unit = str(d.get("unit"), "طن");
                        m.trend = str(d.get("trend"), "stable");
                        m.change = str(d.get("change"), "ثبات");
                        m.updatedAtLabel = str(d.get("updatedAtLabel"), "");
                        list.add(m);
                    }
                    cb.onSuccess(list.isEmpty() ? defaultMarketPrices() : list);
                })
                .addOnFailureListener(e -> cb.onError(errMsg(e)));
    }

    public static List<Models.QualityCert> defaultQualityCerts() {
        List<Models.QualityCert> list = new ArrayList<>();
        list.add(new Models.QualityCert("def_qc1", "علف بادي تسمين سوبر 23% - مطابق للمواصفات القياسية", "Super Broiler Starter 23% - ISO & Lab Certified", "LAB-EG-2026-104", "23.4%", "11.0%", "3050 kcal", "< 5 ppb (آمن تماماً)"));
        list.add(new Models.QualityCert("def_qc2", "ذرة صفراء درجة أولى (تصدير ومزارع)", "Grade-A Yellow Corn (Export & Farms)", "LAB-EG-2026-219", "8.9%", "12.5%", "3350 kcal", "< 4 ppb (خالي من السموم)"));
        return list;
    }

    public static void fetchQualityCerts(DataCallback<List<Models.QualityCert>> cb) {
        db().collection("quality_certs").limit(80).get()
                .addOnSuccessListener(snap -> {
                    List<Models.QualityCert> list = new ArrayList<>();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        Models.QualityCert c = new Models.QualityCert();
                        c.id = d.getId();
                        c.title = str(d.get("title"), "");
                        c.titleEn = str(d.get("titleEn"), "");
                        c.certNo = str(d.get("certNo"), "");
                        c.protein = str(d.get("protein"), "");
                        c.moisture = str(d.get("moisture"), "");
                        c.energy = str(d.get("energy"), "");
                        c.aflatoxin = str(d.get("aflatoxin"), "");
                        c.fiber = str(d.get("fiber"), "");
                        c.ash = str(d.get("ash"), "");
                        c.fat = str(d.get("fat"), "");
                        list.add(c);
                    }
                    cb.onSuccess(list.isEmpty() ? defaultQualityCerts() : list);
                })
                .addOnFailureListener(e -> cb.onError(errMsg(e)));
    }

    public static List<Models.ExportSpec> defaultExportSpecs() {
        List<Models.ExportSpec> list = new ArrayList<>();
        list.add(new Models.ExportSpec("exp_spec_1", "علف دواجن وتسمين ماشية مركز (تصدير)", "Concentrated Poultry & Cattle Feed (Export)", "2309.90", "21% - 23.5%", "Max 11.5%", "شكاير PP 50 كجم أو جامبو باج 1000 كجم", "50kg PP Woven Bags or 1000kg Jumbo Bags", "الإسكندرية / دمياط / العين السخنة", "Alexandria / Damietta / Sokhna", 24, 445));
        list.add(new Models.ExportSpec("exp_spec_2", "برسيم حجازي مصري مكبوس بالات عالية الكثافة", "Double-Compressed Egyptian Alfalfa Hay Bales", "1214.90", "16% - 19%", "Max 12%", "بالات مضغوطة 400-450 كجم (حاوية 40 HC)", "400-450kg Compressed Bales (40ft HC)", "الإسكندرية / دمياط / سفاجا", "Alexandria / Damietta / Safaga", 26, 295));
        list.add(new Models.ExportSpec("exp_spec_3", "نخالة قمح خشنة (ردة) وذرة صفراء مفروزة", "Coarse Wheat Bran & Graded Yellow Corn", "2302.30", "14.5% - 16%", "Max 12.5%", "شكاير 40 / 50 كجم أو شحن صب", "40/50kg PP Bags or Bulk", "دمياط / الإسكندرية", "Damietta / Alexandria", 25, 265));
        list.add(new Models.ExportSpec("exp_spec_4", "كسب فول صويا 46% بروتين عالي الطاقة", "High-Energy Soybean Meal 46% Protein", "2304.00", "Min 46%", "Max 11.5%", "شكاير 50 كجم ضد الرطوبة أو جامبو باج", "50kg Moisture-Barrier Bags or Jumbo", "الإسكندرية / العين السخنة", "Alexandria / Sokhna", 25, 490));
        return list;
    }

    public static List<Models.ExportDoc> defaultExportDocs() {
        List<Models.ExportDoc> list = new ArrayList<>();
        list.add(new Models.ExportDoc("exp_doc_1", "CO / GAFTA / EUR.1", "شهادة المنشأ المعتمدة (إعفاء جمركي)", "Certified Certificate of Origin", "تُصدر من الهيئة العامة للرقابة على الصادرات والواردات للإعفاء الجمركي.", "Issued by GOEIC granting customs duty exemption."));
        list.add(new Models.ExportDoc("exp_doc_2", "PHYTO / VET", "شهادة الحجر الزراعي والصحية البيطرية", "Phytosanitary & Veterinary Certificate", "تثبت خلو الشحنة من الآفات ومطابقتها لاشتراطات الاستيراد.", "Certifies pest-free status and import compliance."));
        list.add(new Models.ExportDoc("exp_doc_3", "COA / AFLATOXIN", "شهادة التحليل المعملي وخلو السموم الفطرية", "Certificate of Analysis (COA)", "تحليل دقيق للبروتين والرطوبة والطاقة وخلو الأفلاتوكسين (< 5 ppb).", "Lab analysis for protein, moisture & Aflatoxin (< 5 ppb)."));
        list.add(new Models.ExportDoc("exp_doc_4", "CI / PL / B/L", "الفاتورة التجارية + قائمة التعبئة + بوليصة الشحن", "Commercial Invoice + Packing List + B/L", "مستندات الشحن البنكية والجمركية الكاملة (L/C أو T/T).", "Full banking & customs shipping document set."));
        list.add(new Models.ExportDoc("exp_doc_5", "SGS / INTERTEK", "شهادة الفحص والوزن قبل الشحن (اختياري)", "Pre-Shipment Inspection & Weight Certificate", "فحص دولي مستقل للوزن والمواصفات قبل إغلاق الحاوية.", "Independent international quality & weight inspection prior to sealing."));
        return list;
    }

    public static void fetchPaymentConfig(DataCallback<Models.PaymentConfig> cb) {
        db().collection("app_settings").document("payments_config").get()
                .addOnSuccessListener(d -> {
                    Models.PaymentConfig cfg = new Models.PaymentConfig();
                    if (d.exists()) {
                        cfg.beneficiaryName = str(d.get("beneficiaryName"), cfg.beneficiaryName);
                        String ipa = str(d.get("instapayIpa"), "").trim();
                        if (!ipa.isEmpty()) cfg.instapayIpa = ipa;
                        cfg.instapayLink = str(d.get("instapayLink"), "");
                        cfg.walletNumbers = str(d.get("walletNumbers"), cfg.walletNumbers);
                        cfg.walletProviders = str(d.get("walletProviders"), cfg.walletProviders);
                        cfg.transferNotes = str(d.get("transferNotes"), cfg.transferNotes);
                    }
                    paymentConfig = cfg;
                    cb.onSuccess(cfg);
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "fetchPaymentConfig fallback to cached config: " + errMsg(e));
                    cb.onSuccess(paymentConfig);
                });
    }

    public static void fetchExportSettings(DataCallback<Models.ExportSettings> cb) {
        db().collection("export_settings").document("general").get()
                .addOnSuccessListener(d -> {
                    Models.ExportSettings s = new Models.ExportSettings();
                    if (d.exists()) {
                        Object en = d.get("enabled");
                        s.enabled = !(en instanceof Boolean) || (Boolean) en;
                        s.heroTitleAr = str(d.get("heroTitleAr"), s.heroTitleAr);
                        s.heroTitleEn = str(d.get("heroTitleEn"), s.heroTitleEn);
                        s.heroDescAr = str(d.get("heroDescAr"), s.heroDescAr);
                        s.heroDescEn = str(d.get("heroDescEn"), s.heroDescEn);
                        s.portsBannerAr = str(d.get("portsBannerAr"), s.portsBannerAr);
                        s.portsBannerEn = str(d.get("portsBannerEn"), s.portsBannerEn);
                        s.waPhone = str(d.get("waPhone"), s.waPhone);
                        s.directPhone = str(d.get("directPhone"), s.directPhone);
                        s.defaultUsdRate = num(d.get("defaultUsdRate"), s.defaultUsdRate);
                        s.cap20ft = (int) num(d.get("cap20ft"), s.cap20ft);
                        s.cap40hc = (int) num(d.get("cap40hc"), s.cap40hc);
                    }
                    exportSettings = s;
                    cb.onSuccess(s);
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "fetchExportSettings fallback to cached settings: " + errMsg(e));
                    cb.onSuccess(exportSettings);
                });
    }

    public static Models.Order parseOrder(DocumentSnapshot d) {
        Models.Order o = new Models.Order();
        o.id = d.getId();
        o.userEmail = str(d.get("userEmail"), "");
        o.phone = str(d.get("phone"), "");
        o.subtotal = num(d.get("subtotal"), 0);
        o.total = num(d.get("total"), 0);
        o.status = str(d.get("status"), "قيد المراجعة والشحن");
        o.paymentType = str(d.get("paymentType"), "");
        o.paymentMethod = str(d.get("paymentMethod"), "");
        o.paymentStatus = str(d.get("paymentStatus"), "");
        o.wholesaleDiscount = num(d.get("wholesaleDiscount"), 0);
        o.couponCode = str(d.get("couponCode"), "");
        o.couponDiscount = num(d.get("couponDiscount"), 0);
        if (o.wholesaleDiscount == 0 && o.couponDiscount == 0) {
            double legacyDiscount = num(d.get("discount"), 0);
            if (legacyDiscount > 0) o.wholesaleDiscount = legacyDiscount;
        }
        o.transferRef = str(d.get("transferRef"), "");
        o.receiptUrl = str(d.get("receiptUrl"), "");
        o.rejectionReason = str(d.get("rejectionReason"), "");
        if (o.rejectionReason.isEmpty()) o.rejectionReason = str(d.get("rejectReason"), "");
        o.paidAt = timestampStr(d.get("paidAt"));
        o.verifiedBy = str(d.get("verifiedBy"), "");
        o.lat = num(d.get("lat"), 30.0444);
        o.lng = num(d.get("lng"), 31.2357);
        o.assignedVehicle = str(d.get("assignedVehicle"), "غير محدد");
        o.assignedDriver = str(d.get("assignedDriver"), "غير محدد");
        o.date = str(d.get("date"), "");
        o.createdAt = timestampStr(d.get("createdAt"));
        o.weighbridgeNetKg = num(d.get("weighbridgeNetKg"), 0);
        o.podRecipient = str(d.get("podRecipient"), "");
        o.podSignature = str(d.get("podSignature"), "");
        o.customerRating = (int) num(d.get("customerRating"), 0);
        Object itemsObj = d.get("items");
        if (itemsObj instanceof List) {
            for (Object itemObj : (List<?>) itemsObj) {
                if (itemObj instanceof Map) {
                    Map<?, ?> m = (Map<?, ?>) itemObj;
                    Models.OrderItem oi = new Models.OrderItem();
                    oi.id = str(m.get("id"), "");
                    oi.name = str(m.get("name"), "");
                    oi.price = num(m.get("price"), 0);
                    oi.qty = Math.max(1, (int) num(m.get("qty"), 1));
                    o.items.add(oi);
                }
            }
        }
        return o;
    }

    /**
     * Fetches orders. Pass null ONLY for staff/admin global view.
     * Passing an empty string "" fails closed (returns empty list) so unauthenticated/broken callers never leak all orders.
     */
    public static void fetchOrders(String filterEmailOrNull, DataCallback<List<Models.Order>> cb) {
        if (filterEmailOrNull != null && filterEmailOrNull.trim().isEmpty()) {
            cb.onSuccess(new ArrayList<>());
            return;
        }
        Query q = (filterEmailOrNull != null)
                ? db().collection("orders").whereEqualTo("userEmail", filterEmailOrNull.trim()).limit(250)
                : db().collection("orders").orderBy("createdAt", Query.Direction.DESCENDING).limit(300);
        q.get().addOnSuccessListener(snap -> {
            List<Models.Order> list = new ArrayList<>();
            for (DocumentSnapshot d : snap.getDocuments()) list.add(parseOrder(d));
            Collections.sort(list, (a, b) -> b.createdAt.compareTo(a.createdAt));
            cb.onSuccess(list);
        }).addOnFailureListener(e -> {
            if (filterEmailOrNull == null) {
                // Fallback if legacy orders lack createdAt index
                db().collection("orders").limit(300).get().addOnSuccessListener(snap -> {
                    List<Models.Order> list = new ArrayList<>();
                    for (DocumentSnapshot d : snap.getDocuments()) list.add(parseOrder(d));
                    Collections.sort(list, (a, b) -> b.createdAt.compareTo(a.createdAt));
                    cb.onSuccess(list);
                }).addOnFailureListener(e2 -> cb.onError(errMsg(e2)));
            } else {
                cb.onError(errMsg(e));
            }
        });
    }

    public static void fetchCreditPayments(String filterEmailOrNull, DataCallback<List<Models.CreditPayment>> cb) {
        if (filterEmailOrNull != null && filterEmailOrNull.trim().isEmpty()) {
            cb.onSuccess(new ArrayList<>());
            return;
        }
        Query q = (filterEmailOrNull != null)
                ? db().collection("credit_payments").whereEqualTo("clientEmail", filterEmailOrNull.trim()).limit(250)
                : db().collection("credit_payments").orderBy("createdAt", Query.Direction.DESCENDING).limit(500);
        q.get().addOnSuccessListener(snap -> {
            List<Models.CreditPayment> list = parseCreditPayments(snap.getDocuments());
            cb.onSuccess(list);
        }).addOnFailureListener(e -> {
            if (filterEmailOrNull == null) {
                db().collection("credit_payments").limit(500).get().addOnSuccessListener(snap ->
                        cb.onSuccess(parseCreditPayments(snap.getDocuments()))
                ).addOnFailureListener(e2 -> cb.onError(errMsg(e2)));
            } else {
                cb.onError(errMsg(e));
            }
        });
    }

    private static List<Models.CreditPayment> parseCreditPayments(List<DocumentSnapshot> docs) {
        List<Models.CreditPayment> list = new ArrayList<>();
        for (DocumentSnapshot d : docs) {
            Models.CreditPayment p = new Models.CreditPayment();
            p.id = d.getId();
            p.clientEmail = str(d.get("clientEmail"), "");
            p.amount = num(d.get("amount"), 0);
            p.note = str(d.get("note"), "");
            p.date = str(d.get("date"), "");
            p.createdAt = timestampStr(d.get("createdAt"));
            list.add(p);
        }
        Collections.sort(list, (a, b) -> b.createdAt.compareTo(a.createdAt));
        return list;
    }

    public static void fetchRfqOrders(String filterEmailOrNull, DataCallback<List<Models.RfqOrder>> cb) {
        if (filterEmailOrNull != null && filterEmailOrNull.trim().isEmpty()) {
            cb.onSuccess(new ArrayList<>());
            return;
        }
        Query q = (filterEmailOrNull != null)
                ? db().collection("rfq_orders").whereEqualTo("userEmail", filterEmailOrNull.trim()).limit(100)
                : db().collection("rfq_orders").orderBy("createdAt", Query.Direction.DESCENDING).limit(150);
        q.get().addOnSuccessListener(snap -> cb.onSuccess(parseRfqs(snap.getDocuments())))
                .addOnFailureListener(e -> {
                    if (filterEmailOrNull == null) {
                        db().collection("rfq_orders").limit(150).get()
                                .addOnSuccessListener(snap -> cb.onSuccess(parseRfqs(snap.getDocuments())))
                                .addOnFailureListener(e2 -> cb.onError(errMsg(e2)));
                    } else {
                        cb.onError(errMsg(e));
                    }
                });
    }

    private static List<Models.RfqOrder> parseRfqs(List<DocumentSnapshot> docs) {
        List<Models.RfqOrder> list = new ArrayList<>();
        for (DocumentSnapshot d : docs) {
            Models.RfqOrder r = new Models.RfqOrder();
            r.id = d.getId();
            r.type = str(d.get("type"), "");
            r.companyName = str(d.get("companyName"), "");
            r.destination = str(d.get("destination"), "");
            r.quantity = str(d.get("quantity"), "");
            r.incoterm = str(d.get("incoterm"), "FOB");
            r.phone = str(d.get("phone"), "");
            r.productTitle = str(d.get("productTitle"), "");
            r.userEmail = str(d.get("userEmail"), "");
            r.date = str(d.get("date"), "");
            r.createdAt = timestampStr(d.get("createdAt"));
            r.status = str(d.get("status"), "قيد المراجعة");
            r.exportStageStep = (int) num(d.get("exportStageStep"), 1);
            r.containerNo = str(d.get("containerNo"), "");
            r.vesselName = str(d.get("vesselName"), "");
            r.quotedUsdPerTon = num(d.get("quotedUsdPerTon"), 0);
            list.add(r);
        }
        Collections.sort(list, (a, b) -> b.createdAt.compareTo(a.createdAt));
        return list;
    }

    public static void fetchDriverOrders(String driverEmail, DataCallback<List<Models.Order>> cb) {
        if (!isStaff() && (driverEmail == null || driverEmail.trim().isEmpty())) {
            cb.onSuccess(new ArrayList<>());
            return;
        }
        Query q = isStaff()
                ? db().collection("orders").orderBy("createdAt", Query.Direction.DESCENDING).limit(200)
                : db().collection("orders").whereEqualTo("assignedDriver", driverEmail.trim()).limit(150);
        q.get().addOnSuccessListener(snap -> {
            List<Models.Order> list = new ArrayList<>();
            for (DocumentSnapshot d : snap.getDocuments()) list.add(parseOrder(d));
            Collections.sort(list, (a, b) -> b.createdAt.compareTo(a.createdAt));
            cb.onSuccess(list);
        }).addOnFailureListener(e -> {
            if (isStaff()) {
                db().collection("orders").limit(200).get().addOnSuccessListener(snap -> {
                    List<Models.Order> list = new ArrayList<>();
                    for (DocumentSnapshot d : snap.getDocuments()) list.add(parseOrder(d));
                    Collections.sort(list, (a, b) -> b.createdAt.compareTo(a.createdAt));
                    cb.onSuccess(list);
                }).addOnFailureListener(e2 -> cb.onError(errMsg(e2)));
            } else {
                cb.onError(errMsg(e));
            }
        });
    }

    public static void fetchDriverVehicles(String driverEmail, DataCallback<List<Models.Vehicle>> cb) {
        if (!isStaff() && (driverEmail == null || driverEmail.trim().isEmpty())) {
            cb.onSuccess(new ArrayList<>());
            return;
        }
        Query q = isStaff()
                ? db().collection("vehicles").limit(80)
                : db().collection("vehicles").whereEqualTo("driver", driverEmail.trim()).limit(25);
        q.get().addOnSuccessListener(snap -> {
            List<Models.Vehicle> list = new ArrayList<>();
            for (DocumentSnapshot d : snap.getDocuments()) {
                Models.Vehicle v = new Models.Vehicle();
                v.id = d.getId();
                v.plate = str(d.get("plate"), "");
                v.model = str(d.get("model"), "");
                v.driver = str(d.get("driver"), "");
                v.lat = num(d.get("lat"), 30.0444);
                v.lng = num(d.get("lng"), 31.2357);
                list.add(v);
            }
            cb.onSuccess(list);
        }).addOnFailureListener(e -> cb.onError(errMsg(e)));
    }

    public static void fetchVehicles(DataCallback<List<Models.Vehicle>> cb) {
        db().collection("vehicles").limit(80).get()
                .addOnSuccessListener(snap -> {
                    List<Models.Vehicle> list = new ArrayList<>();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        Models.Vehicle v = new Models.Vehicle();
                        v.id = d.getId();
                        v.plate = str(d.get("plate"), "");
                        v.model = str(d.get("model"), "");
                        v.driver = str(d.get("driver"), "");
                        v.lat = num(d.get("lat"), 30.0444);
                        v.lng = num(d.get("lng"), 31.2357);
                        list.add(v);
                    }
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(errMsg(e)));
    }

    public static void fetchNotifications(DataCallback<List<Models.AppNotification>> cb) {
        db().collection("notifications").limit(50).get()
                .addOnSuccessListener(snap -> {
                    List<Models.AppNotification> list = new ArrayList<>();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        Models.AppNotification n = new Models.AppNotification();
                        n.id = d.getId();
                        n.title = str(d.get("title"), "");
                        n.body = str(d.get("body"), "");
                        n.date = str(d.get("date"), "");
                        n.createdAt = timestampStr(d.get("createdAt"));
                        list.add(n);
                    }
                    Collections.sort(list, (a, b) -> {
                        String ka = !a.createdAt.isEmpty() ? a.createdAt : a.date;
                        String kb = !b.createdAt.isEmpty() ? b.createdAt : b.date;
                        return kb.compareTo(ka);
                    });
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(errMsg(e)));
    }
}
