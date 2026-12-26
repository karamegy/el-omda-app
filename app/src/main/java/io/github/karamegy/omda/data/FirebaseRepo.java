package io.github.karamegy.omda.data;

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

/**
 * Unified Firestore repository using on-demand get() synchronization (Offline-First).
 * Preserves 100% schema compatibility with existing El-Omda Firestore collections.
 */
public class FirebaseRepo {

    public static final String EXPORT_WHATSAPP = "201114099799";
    public static final String EXPORT_PHONE = "+201114099799";
    public static final String SUPER_ADMIN_EMAIL = "haretg@gmail.com";
    public static final String SUPER_ADMIN_EMAIL_2 = "karamegy@gmail.com";

    public static boolean isSuperAdminEmail(String email) {
        return email != null && (SUPER_ADMIN_EMAIL.equalsIgnoreCase(email) || SUPER_ADMIN_EMAIL_2.equalsIgnoreCase(email));
    }

    public static String currentRole = "customer";
    public static String currentPhone = "";
    public static double currentCreditLimit = 50000;
    public static Models.PaymentConfig paymentConfig = new Models.PaymentConfig();
    public static Models.ExportSettings exportSettings = new Models.ExportSettings();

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
        return (u != null && u.getEmail() != null) ? u.getEmail() : "";
    }

    public static boolean isAdmin() {
        return "admin".equals(currentRole) || isSuperAdminEmail(currentEmail());
    }

    public static boolean isStaff() {
        return Arrays.asList("admin", "assistant_manager", "accountant", "employee").contains(currentRole)
                || isSuperAdminEmail(currentEmail());
    }

    public static boolean isDriver() {
        return Arrays.asList("driver", "admin", "assistant_manager").contains(currentRole)
                || isSuperAdminEmail(currentEmail());
    }

    public static String nowIso() {
        return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(new Date());
    }

    public static String todayDate() {
        return new SimpleDateFormat("yyyy/MM/dd", Locale.US).format(new Date());
    }

    public static String nowTime() {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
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

    public static void fetchCurrentUserProfile(DataCallback<Models.UserAccount> cb) {
        FirebaseUser u = currentUser();
        if (u == null || u.getEmail() == null) {
            currentRole = "customer";
            currentPhone = "";
            cb.onSuccess(null);
            return;
        }
        String email = u.getEmail();
        db().collection("users").document(email).get()
                .addOnSuccessListener(doc -> {
                    Models.UserAccount acc = new Models.UserAccount();
                    acc.email = email;
                    if (doc.exists()) {
                        acc.name = str(doc.get("name"), u.getDisplayName() != null ? u.getDisplayName() : "عميل");
                        String r = str(doc.get("role"), "");
                        if (r.isEmpty()) r = str(doc.get("rol"), "");
                        if (r.isEmpty()) r = str(doc.get("col"), "customer");
                        acc.role = isSuperAdminEmail(email) ? "admin" : r;
                        acc.phone = str(doc.get("phone"), "");
                        acc.lat = num(doc.get("lat"), 30.0444);
                        acc.lng = num(doc.get("lng"), 31.2357);
                        acc.creditLimit = num(doc.get("creditLimit"), 50000);
                    } else {
                        acc.name = u.getDisplayName() != null ? u.getDisplayName() : "عميل";
                        acc.role = isSuperAdminEmail(email) ? "admin" : "customer";
                        Map<String, Object> init = new HashMap<>();
                        init.put("email", email);
                        init.put("name", acc.name);
                        init.put("role", "customer");
                        init.put("rol", "customer");
                        init.put("col", "customer");
                        init.put("phone", "");
                        db().collection("users").document(email).set(init, SetOptions.merge());
                    }
                    currentRole = acc.role;
                    currentPhone = acc.phone;
                    currentCreditLimit = acc.creditLimit;
                    cb.onSuccess(acc);
                })
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public static void fetchCategories(DataCallback<List<Models.Category>> cb) {
        db().collection("categories").limit(50).get()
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
                        list.add(0, new Models.Category("export_feed", "التصدير والجملة B2B", "Export & Wholesale B2B"));
                    }
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public static void fetchProducts(DataCallback<List<Models.Product>> cb) {
        db().collection("products").limit(120).get()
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
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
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
        db().collection("market_prices").limit(50).get()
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
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public static List<Models.QualityCert> defaultQualityCerts() {
        List<Models.QualityCert> list = new ArrayList<>();
        list.add(new Models.QualityCert("def_qc1", "علف بادي تسمين سوبر 23% - مطابق للمواصفات القياسية", "Super Broiler Starter 23% - ISO & Lab Certified", "LAB-EG-2026-104", "23.4%", "11.0%", "3050 kcal", "< 5 ppb (آمن تماماً)"));
        list.add(new Models.QualityCert("def_qc2", "ذرة صفراء درجة أولى (تصدير ومزارع)", "Grade-A Yellow Corn (Export & Farms)", "LAB-EG-2026-219", "8.9%", "12.5%", "3350 kcal", "< 4 ppb (خالي من السموم)"));
        return list;
    }

    public static void fetchQualityCerts(DataCallback<List<Models.QualityCert>> cb) {
        db().collection("quality_certs").limit(50).get()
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
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public static List<Models.ExportSpec> defaultExportSpecs() {
        List<Models.ExportSpec> list = new ArrayList<>();
        list.add(new Models.ExportSpec("exp_1", "علف دواجن وتسمين ماشية مركز (تصدير)", "Concentrated Poultry & Cattle Feed (Export)", "2309.90", "21% - 23.5%", "Max 11.5%", "شكاير PP 50 كجم أو جامبو باج 1000 كجم", "50kg PP Woven Bags or 1000kg Jumbo Bags", "الإسكندرية / دمياط / العين السخنة", "Alexandria / Damietta / Sokhna", 24, 445));
        list.add(new Models.ExportSpec("exp_2", "برسيم حجازي مصري مكبوس بالات عالية الكثافة", "Double-Compressed Egyptian Alfalfa Hay Bales", "1214.90", "16% - 19%", "Max 12%", "بالات مضغوطة 400-450 كجم (حاوية 40 HC)", "400-450kg Compressed Bales (40ft HC)", "الإسكندرية / دمياط / سفاجا", "Alexandria / Damietta / Safaga", 26, 295));
        list.add(new Models.ExportSpec("exp_3", "نخالة قمح خشنة (ردة) وذرة صفراء مفروزة", "Coarse Wheat Bran & Graded Yellow Corn", "2302.30", "14.5% - 16%", "Max 12.5%", "شكاير 40 / 50 كجم أو شحن صب", "40/50kg PP Bags or Bulk", "دمياط / الإسكندرية", "Damietta / Alexandria", 25, 265));
        list.add(new Models.ExportSpec("exp_4", "كسب فول صويا 46% بروتين عالي الطاقة", "High-Energy Soybean Meal 46% Protein", "2304.00", "Min 46%", "Max 11.5%", "شكاير 50 كجم ضد الرطوبة أو جامبو باج", "50kg Moisture-Barrier Bags or Jumbo", "الإسكندرية / العين السخنة", "Alexandria / Sokhna", 25, 490));
        return list;
    }

    public static List<Models.ExportDoc> defaultExportDocs() {
        List<Models.ExportDoc> list = new ArrayList<>();
        list.add(new Models.ExportDoc("doc_1", "CO / GAFTA / EUR.1", "شهادة المنشأ المعتمدة (إعفاء جمركي)", "Certified Certificate of Origin", "تُصدر من الهيئة العامة للرقابة على الصادرات والواردات للإعفاء الجمركي.", "Issued by GOEIC granting customs duty exemption."));
        list.add(new Models.ExportDoc("doc_2", "PHYTO / VET", "شهادة الحجر الزراعي والصحية البيطرية", "Phytosanitary & Veterinary Certificate", "تثبت خلو الشحنة من الآفات ومطابقتها لاشتراطات الاستيراد.", "Certifies pest-free status and import compliance."));
        list.add(new Models.ExportDoc("doc_3", "COA / AFLATOXIN", "شهادة التحليل المعملي وخلو السموم الفطرية", "Certificate of Analysis (COA)", "تحليل دقيق للبروتين والرطوبة والطاقة وخلو الأفلاتوكسين (< 5 ppb).", "Lab analysis for protein, moisture & Aflatoxin (< 5 ppb)."));
        list.add(new Models.ExportDoc("doc_4", "CI / PL / B/L", "الفاتورة التجارية + قائمة التعبئة + بوليصة الشحن", "Commercial Invoice + Packing List + B/L", "مستندات الشحن البنكية والجمركية الكاملة (L/C أو T/T).", "Full banking & customs shipping document set."));
        return list;
    }

    public static void fetchPaymentConfig(DataCallback<Models.PaymentConfig> cb) {
        db().collection("app_settings").document("payments_config").get()
                .addOnSuccessListener(d -> {
                    Models.PaymentConfig cfg = new Models.PaymentConfig();
                    if (d.exists()) {
                        cfg.beneficiaryName = str(d.get("beneficiaryName"), cfg.beneficiaryName);
                        String ipa = str(d.get("instapayIpa"), cfg.instapayIpa);
                        if (ipa.isEmpty() || "alekhlas.feed@instapay".equals(ipa)) ipa = "karamhamdy12@instapay";
                        cfg.instapayIpa = ipa;
                        cfg.instapayLink = str(d.get("instapayLink"), "");
                        cfg.walletNumbers = str(d.get("walletNumbers"), cfg.walletNumbers);
                        cfg.walletProviders = str(d.get("walletProviders"), cfg.walletProviders);
                        cfg.transferNotes = str(d.get("transferNotes"), cfg.transferNotes);
                    }
                    paymentConfig = cfg;
                    cb.onSuccess(cfg);
                })
                .addOnFailureListener(e -> cb.onSuccess(paymentConfig));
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
                .addOnFailureListener(e -> cb.onSuccess(exportSettings));
    }

    @SuppressWarnings("unchecked")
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
        o.transferRef = str(d.get("transferRef"), "");
        o.receiptUrl = str(d.get("receiptUrl"), "");
        o.rejectionReason = str(d.get("rejectionReason"), "");
        o.paidAt = str(d.get("paidAt"), "");
        o.verifiedBy = str(d.get("verifiedBy"), "");
        o.lat = num(d.get("lat"), 30.0444);
        o.lng = num(d.get("lng"), 31.2357);
        o.assignedVehicle = str(d.get("assignedVehicle"), "غير محدد");
        o.assignedDriver = str(d.get("assignedDriver"), "غير محدد");
        o.date = str(d.get("date"), "");
        o.createdAt = str(d.get("createdAt"), "");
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
                    o.items.add(oi);
                }
            }
        }
        return o;
    }

    public static void fetchOrders(String filterEmailOrNull, DataCallback<List<Models.Order>> cb) {
        Query q = (filterEmailOrNull != null && !filterEmailOrNull.isEmpty())
                ? db().collection("orders").whereEqualTo("userEmail", filterEmailOrNull).limit(80)
                : db().collection("orders").limit(120);
        q.get().addOnSuccessListener(snap -> {
            List<Models.Order> list = new ArrayList<>();
            for (DocumentSnapshot d : snap.getDocuments()) list.add(parseOrder(d));
            Collections.sort(list, (a, b) -> b.createdAt.compareTo(a.createdAt));
            cb.onSuccess(list);
        }).addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public static void fetchCreditPayments(String filterEmailOrNull, DataCallback<List<Models.CreditPayment>> cb) {
        Query q = (filterEmailOrNull != null && !filterEmailOrNull.isEmpty())
                ? db().collection("credit_payments").whereEqualTo("clientEmail", filterEmailOrNull).limit(80)
                : db().collection("credit_payments").limit(200);
        q.get().addOnSuccessListener(snap -> {
            List<Models.CreditPayment> list = new ArrayList<>();
            for (DocumentSnapshot d : snap.getDocuments()) {
                Models.CreditPayment p = new Models.CreditPayment();
                p.id = d.getId();
                p.clientEmail = str(d.get("clientEmail"), "");
                p.amount = num(d.get("amount"), 0);
                p.note = str(d.get("note"), "");
                p.date = str(d.get("date"), "");
                p.createdAt = str(d.get("createdAt"), "");
                list.add(p);
            }
            Collections.sort(list, (a, b) -> b.createdAt.compareTo(a.createdAt));
            cb.onSuccess(list);
        }).addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public static void fetchRfqOrders(String filterEmailOrNull, DataCallback<List<Models.RfqOrder>> cb) {
        Query q = (filterEmailOrNull != null && !filterEmailOrNull.isEmpty())
                ? db().collection("rfq_orders").whereEqualTo("userEmail", filterEmailOrNull).limit(50)
                : db().collection("rfq_orders").limit(100);
        q.get().addOnSuccessListener(snap -> {
            List<Models.RfqOrder> list = new ArrayList<>();
            for (DocumentSnapshot d : snap.getDocuments()) {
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
                r.createdAt = str(d.get("createdAt"), "");
                r.status = str(d.get("status"), "قيد المراجعة");
                r.exportStageStep = (int) num(d.get("exportStageStep"), 1);
                r.containerNo = str(d.get("containerNo"), "");
                r.vesselName = str(d.get("vesselName"), "");
                r.quotedUsdPerTon = num(d.get("quotedUsdPerTon"), 0);
                list.add(r);
            }
            Collections.sort(list, (a, b) -> b.createdAt.compareTo(a.createdAt));
            cb.onSuccess(list);
        }).addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public static void fetchDriverOrders(String driverEmail, DataCallback<List<Models.Order>> cb) {
        Query q = isStaff()
                ? db().collection("orders").limit(120)
                : db().collection("orders").whereEqualTo("assignedDriver", driverEmail).limit(80);
        q.get().addOnSuccessListener(snap -> {
            List<Models.Order> list = new ArrayList<>();
            for (DocumentSnapshot d : snap.getDocuments()) list.add(parseOrder(d));
            Collections.sort(list, (a, b) -> b.createdAt.compareTo(a.createdAt));
            cb.onSuccess(list);
        }).addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public static void fetchDriverVehicles(String driverEmail, DataCallback<List<Models.Vehicle>> cb) {
        Query q = isStaff()
                ? db().collection("vehicles").limit(60)
                : db().collection("vehicles").whereEqualTo("driver", driverEmail).limit(20);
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
        }).addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public static void fetchVehicles(DataCallback<List<Models.Vehicle>> cb) {
        db().collection("vehicles").limit(60).get()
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
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public static void fetchNotifications(DataCallback<List<Models.AppNotification>> cb) {
        db().collection("notifications").limit(30).get()
                .addOnSuccessListener(snap -> {
                    List<Models.AppNotification> list = new ArrayList<>();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        Models.AppNotification n = new Models.AppNotification();
                        n.id = d.getId();
                        n.title = str(d.get("title"), "");
                        n.body = str(d.get("body"), "");
                        n.date = str(d.get("date"), "");
                        list.add(n);
                    }
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }
}
