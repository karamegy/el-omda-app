package io.github.karamegy.omda.ui;

import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.karamegy.omda.R;
import io.github.karamegy.omda.data.FirebaseRepo;
import io.github.karamegy.omda.data.FirebaseStorageHelper;
import io.github.karamegy.omda.data.Models;
import io.github.karamegy.omda.util.QrPdfHelper;

public class AdminFragment extends Fragment {
    private SwipeRefreshLayout swipe;
    private LinearLayout root;
    private String activeTab = "products";
    private int chatViewToken = 0;

    private Uri pickedProductImageUri = null;
    private TextView tvPickedProdImage = null;
    private ActivityResultLauncher<String> pickProductImgLauncher;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pickProductImgLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null) {
                pickedProductImageUri = uri;
                if (tvPickedProdImage != null) tvPickedProdImage.setText("✓ تم اختيار الصورة (سيتم ضغطها وحفظها في Firestore مجاناً)");
            }
        });
    }

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_dynamic_scroll, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        swipe = v.findViewById(R.id.swipeRefreshDynamic);
        root = v.findViewById(R.id.dynamicContentRoot);
        swipe.setOnRefreshListener(this::renderCurrentTab);
        renderCurrentTab();
    }

    @Override
    public void onDestroyView() {
        chatViewToken++;
        tvPickedProdImage = null;
        root = null;
        swipe = null;
        super.onDestroyView();
    }

    private void confirmDelete(String title, String message, Runnable onConfirm) {
        if (!isAdded()) return;
        new AlertDialog.Builder(requireContext())
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("تأكيد الحذف", (d, w) -> {
                    if (isAdded()) onConfirm.run();
                })
                .show();
    }

    private void renderCurrentTab() {
        if (!isAdded() || swipe == null || root == null) return;
        swipe.setRefreshing(false);
        root.removeAllViews();
        tvPickedProdImage = null;

        if (!FirebaseRepo.isStaff()) {
            LinearLayout denied = UiKit.card(requireContext());
            denied.addView(UiKit.heading(requireContext(), "صلاحية غير كافية"));
            denied.addView(UiKit.subtext(requireContext(), "عذراً، لوحة تحكم الإدارة مخصصة للمديرين والموظفين المعتمدين فقط."));
            root.addView(denied);
            return;
        }
        if ("users".equals(activeTab) && !FirebaseRepo.isAdmin()) {
            activeTab = "products";
        }

        LinearLayout hero = UiKit.heroCard(requireContext());
        hero.addView(UiKit.heading(requireContext(), "لوحة الإدارة والتحكم الشامل — العمدة"));
        hero.addView(UiKit.subtext(requireContext(), "الرتبة الحالية: " + FirebaseRepo.currentRole + " • إدارة كاملة لكافة الأقسام"));
        root.addView(hero);

        // Horizontal Scrollable Admin Tabs
        HorizontalScrollView hsv = new HorizontalScrollView(requireContext());
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout tabsRow = new LinearLayout(requireContext());
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);

        String[][] tabs = {
                {"products", "المنتجات"},
                {"categories", "الأقسام"},
                {"orders", "الطلبات"},
                {"accounting", "المحاسبة والتحويلات"},
                {"export", "التصدير B2B"},
                {"market", "البورصة"},
                {"quality", "الجودة"},
                {"chats", "الشات"},
                {"fleet", "الأسطول"},
                {"notifs", "الإشعارات"},
                {"users", "الرتب"}
        };
        for (String[] t : tabs) {
            if ("users".equals(t[0]) && !FirebaseRepo.isAdmin()) continue;
            boolean active = t[0].equals(activeTab);
            Button b = UiKit.coloredButton(requireContext(), t[1], active ? 0xFFD4AF37 : 0xFF173627, active ? 0xFF000000 : 0xFFFFFFFF);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, UiKit.dp(requireContext(), 38));
            lp.setMarginEnd(UiKit.dp(requireContext(), 6));
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> { activeTab = t[0]; renderCurrentTab(); });
            tabsRow.addView(b);
        }
        hsv.addView(tabsRow);
        LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hsvLp.bottomMargin = UiKit.dp(requireContext(), 12);
        hsv.setLayoutParams(hsvLp);
        root.addView(hsv);

        switch (activeTab) {
            case "categories": renderCategoriesAdmin(); break;
            case "orders": renderOrdersAdmin(); break;
            case "accounting": renderAccountingAdmin(); break;
            case "export": renderExportAdmin(); break;
            case "market": renderMarketAdmin(); break;
            case "quality": renderQualityAdmin(); break;
            case "chats": renderChatsAdmin(); break;
            case "fleet": renderFleetAdmin(); break;
            case "notifs": renderNotifsAdmin(); break;
            case "users": renderUsersAdmin(); break;
            default: renderProductsAdmin(); break;
        }
    }

    // 1. Products CRUD (Compressed Firestore Image Storage)
    private void renderProductsAdmin() {
        pickedProductImageUri = null;
        LinearLayout form = UiKit.card(requireContext());
        form.addView(UiKit.heading(requireContext(), "إضافة منتج جديد (حفظ الصورة مضغوطة في Firestore)"));
        EditText etAr = UiKit.textInput(requireContext(), "اسم المنتج بالعربية");
        EditText etEn = UiKit.textInput(requireContext(), "اسم المنتج بالإنجليزية (اختياري)");
        EditText etPrice = UiKit.numberInput(requireContext(), "السعر القطاعي (ج.م)");
        EditText etWsPrice = UiKit.numberInput(requireContext(), "سعر الجملة للشكارة 20+ (اختياري)");
        EditText etCat = UiKit.textInput(requireContext(), "معرف القسم (مثال: feed أو export_feed)");
        etCat.setText("feed");
        etCat.setVisibility(View.GONE);
        final List<String> catIds = new ArrayList<>();
        catIds.add("feed");
        Spinner spCat = UiKit.spinner(requireContext(), new String[]{"جاري تحميل الأقسام..."});
        spCat.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                if (pos >= 0 && pos < catIds.size()) etCat.setText(catIds.get(pos));
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        FirebaseRepo.db().collection("categories").limit(60).get().addOnSuccessListener(snap -> {
            if (!isAdded()) return;
            List<String> labels = new ArrayList<>();
            catIds.clear();
            for (DocumentSnapshot d : snap.getDocuments()) {
                String cid = d.getString("id");
                if (cid == null || cid.trim().isEmpty()) cid = d.getId();
                String cname = d.getString("nameAr");
                if (cname == null || cname.trim().isEmpty()) cname = d.getString("name");
                if (cname == null || cname.trim().isEmpty()) cname = cid;
                catIds.add(cid);
                labels.add(cname + " (" + cid + ")");
            }
            if (catIds.isEmpty()) {
                catIds.add("feed");
                labels.add("أعلاف وحبوب (feed)");
            }
            // Place export_feed at the END so regular retail products never accidentally default to B2B export
            if (!catIds.contains("export_feed")) {
                catIds.add("export_feed");
                labels.add("التصدير والجملة B2B (export_feed)");
            }
            ArrayAdapter<String> catAd = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item, labels);
            catAd.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spCat.setAdapter(catAd);
            int defaultIdx = 0;
            for (int i = 0; i < catIds.size(); i++) {
                if (!"export_feed".equals(catIds.get(i))) { defaultIdx = i; break; }
            }
            spCat.setSelection(defaultIdx);
            etCat.setText(catIds.get(defaultIdx));
        }).addOnFailureListener(e -> {
            if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل الأقسام: " + FirebaseRepo.errMsg(e));
        });
        Button btnPick = UiKit.emeraldButton(requireContext(), "اختيار صورة المنتج (ضغط تلقائي + Firestore)");
        tvPickedProdImage = UiKit.subtext(requireContext(), "لم يتم اختيار صورة بعد");
        Button btnSave = UiKit.goldButton(requireContext(), "نشر المنتج الآن");

        btnPick.setOnClickListener(v -> pickProductImgLauncher.launch("image/*"));
        form.addView(etAr); form.addView(etEn); form.addView(etPrice); form.addView(etWsPrice);
        form.addView(UiKit.subtext(requireContext(), "اختر القسم:")); form.addView(spCat); form.addView(etCat); form.addView(btnPick); form.addView(tvPickedProdImage); form.addView(btnSave);
        root.addView(form);

        btnSave.setOnClickListener(v -> {
            String name = etAr.getText().toString().trim();
            String cat = etCat.getText().toString().trim();
            boolean isExp = "export_feed".equals(cat) || "export".equals(cat);
            double price = FirebaseRepo.num(etPrice.getText().toString(), -1);
            if (name.isEmpty() || (!isExp && price <= 0) || (isExp && price < 0)) {
                UiKit.toast(getContext(), isExp ? "أدخل اسم المنتج" : "أدخل اسماً وسعراً أكبر من صفر");
                return;
            }
            btnSave.setEnabled(false);

            if (pickedProductImageUri != null) {
                btnSave.setText("جاري ضغط ورفع الصورة...");
                FirebaseStorageHelper.uploadCompressedImage(requireContext(), pickedProductImageUri, "products", new FirebaseStorageHelper.UploadCallback() {
                    @Override public void onProgress(int p) { if (isAdded()) btnSave.setText("جاري الرفع (" + p + "%)..."); }
                    @Override public void onSuccess(String url) {
                        if (!isAdded()) return;
                        saveProductDoc(name, etEn.getText().toString().trim(), Math.max(0, price), FirebaseRepo.num(etWsPrice.getText().toString(), 0), cat, url, btnSave);
                    }
                    @Override public void onError(String err) {
                        if (!isAdded()) return;
                        btnSave.setEnabled(true);
                        btnSave.setText("نشر المنتج الآن");
                        UiKit.toast(getContext(), err);
                    }
                });
            } else {
                saveProductDoc(name, etEn.getText().toString().trim(), Math.max(0, price), FirebaseRepo.num(etWsPrice.getText().toString(), 0), cat, "", btnSave);
            }
        });

        LinearLayout listBox = new LinearLayout(requireContext());
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        FirebaseRepo.fetchProducts(new FirebaseRepo.DataCallback<List<Models.Product>>() {
            @Override public void onSuccess(List<Models.Product> list) {
                if (!isAdded()) return;
                for (Models.Product p : list) {
                    LinearLayout c = UiKit.card(requireContext());
                    c.addView(UiKit.label(requireContext(), p.name + " — " + String.format(Locale.US, "%,.0f ج.م", p.price) + " (" + p.category + ")"));
                    Button bDel = UiKit.coloredButton(requireContext(), "حذف المنتج", 0xFFDC2626, 0xFFFFFFFF);
                    bDel.setOnClickListener(x -> confirmDelete("حذف منتج", "هل تريد حذف المنتج (" + p.name + ") نهائياً؟", () ->
                            FirebaseRepo.db().collection("products").document(p.id).delete()
                                    .addOnSuccessListener(v -> { if (isAdded()) renderCurrentTab(); })
                                    .addOnFailureListener(e -> { if (isAdded()) UiKit.toast(getContext(), "تعذر الحذف: " + FirebaseRepo.errMsg(e)); })));
                    c.addView(bDel);
                    listBox.addView(c);
                }
            }
            @Override public void onError(String e) { if (isAdded()) UiKit.toast(getContext(), e); }
        });
    }

    private void saveProductDoc(String name, String nameEn, double price, double wsPrice, String cat, String mediaUrl, Button btnSave) {
        Map<String, Object> m = new HashMap<>();
        String cleanCat = cat.isEmpty() ? "feed" : cat;
        m.put("name", name);
        m.put("nameEn", nameEn);
        m.put("price", price);
        m.put("wholesalePrice", wsPrice);
        m.put("wholesaleMinQty", 20);
        m.put("category", cleanCat);
        m.put("isExport", "export_feed".equals(cleanCat) || "export".equals(cleanCat));
        m.put("mediaUrl", mediaUrl);
        m.put("mediaType", "image");
        m.put("updatedAt", FirebaseRepo.nowIso());
        FirebaseRepo.db().collection("products").add(m)
                .addOnSuccessListener(r -> {
                    if (!isAdded()) return;
                    UiKit.toast(getContext(), "تم نشر المنتج على Firebase بنجاح!");
                    renderCurrentTab();
                })
                .addOnFailureListener(e -> {
                    if (!isAdded()) return;
                    btnSave.setEnabled(true);
                    btnSave.setText("نشر المنتج الآن");
                    UiKit.toast(getContext(), "تعذر نشر المنتج: " + FirebaseRepo.errMsg(e));
                });
    }

    // 2. Categories CRUD
    private void renderCategoriesAdmin() {
        LinearLayout form = UiKit.card(requireContext());
        form.addView(UiKit.heading(requireContext(), "إضافة قسم جديد"));
        EditText etId = UiKit.textInput(requireContext(), "معرف القسم (أحرف إنجليزية وأرقام فقط، مثال: poultry)");
        EditText etAr = UiKit.textInput(requireContext(), "اسم القسم بالعربية");
        EditText etEn = UiKit.textInput(requireContext(), "اسم القسم بالإنجليزية");
        Button btnSave = UiKit.goldButton(requireContext(), "حفظ القسم");
        form.addView(etId); form.addView(etAr); form.addView(etEn); form.addView(btnSave);
        root.addView(form);

        btnSave.setOnClickListener(v -> {
            String id = etId.getText().toString().trim();
            String ar = etAr.getText().toString().trim();
            if (!id.matches("^[a-zA-Z0-9_-]{2,40}$")) {
                UiKit.toast(getContext(), "معرف القسم يجب أن يحتوي على حروف إنجليزية أو أرقام أو _ و - فقط (بدون / أو مسافات)");
                return;
            }
            if (ar.isEmpty()) {
                UiKit.toast(getContext(), "أدخل اسم القسم بالعربية");
                return;
            }
            btnSave.setEnabled(false);
            Map<String, Object> m = new HashMap<>();
            m.put("name", ar);
            m.put("nameEn", etEn.getText().toString().trim());
            m.put("icon", "fa-solid fa-wheat-awn");
            FirebaseRepo.db().collection("categories").document(id).set(m, SetOptions.merge())
                    .addOnSuccessListener(x -> {
                        if (!isAdded()) return;
                        UiKit.toast(getContext(), "تم حفظ القسم!");
                        renderCurrentTab();
                    })
                    .addOnFailureListener(e -> {
                        if (!isAdded()) return;
                        btnSave.setEnabled(true);
                        UiKit.toast(getContext(), "تعذر حفظ القسم: " + FirebaseRepo.errMsg(e));
                    });
        });

        LinearLayout listBox = new LinearLayout(requireContext());
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);
        FirebaseRepo.fetchCategories(new FirebaseRepo.DataCallback<List<Models.Category>>() {
            @Override public void onSuccess(List<Models.Category> list) {
                if (!isAdded()) return;
                for (Models.Category c : list) {
                    LinearLayout card = UiKit.card(requireContext());
                    card.addView(UiKit.label(requireContext(), c.name + " [" + c.id + "]"));
                    Button bDel = UiKit.coloredButton(requireContext(), "حذف", 0xFFDC2626, 0xFFFFFFFF);
                    bDel.setOnClickListener(x -> confirmDelete("حذف قسم", "هل تريد حذف القسم (" + c.name + ")؟", () ->
                            FirebaseRepo.db().collection("categories").document(c.id).delete()
                                    .addOnSuccessListener(v -> { if (isAdded()) renderCurrentTab(); })
                                    .addOnFailureListener(e -> { if (isAdded()) UiKit.toast(getContext(), FirebaseRepo.errMsg(e)); })));
                    card.addView(bDel);
                    listBox.addView(card);
                }
            }
            @Override public void onError(String e) { if (isAdded()) UiKit.toast(getContext(), e); }
        });
    }

    private void fetchRecentTransfers(int limit, FirebaseRepo.DataCallback<List<DocumentSnapshot>> cb) {
        FirebaseRepo.db().collection("payment_transfers")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit)
                .get()
                .addOnSuccessListener(snap -> cb.onSuccess(new ArrayList<>(snap.getDocuments())))
                .addOnFailureListener(e -> FirebaseRepo.db().collection("payment_transfers")
                        .limit(limit)
                        .get()
                        .addOnSuccessListener(snap -> {
                            List<DocumentSnapshot> docs = new ArrayList<>(snap.getDocuments());
                            Collections.sort(docs, (a, b) -> FirebaseRepo.timestampStr(b.get("createdAt"))
                                    .compareTo(FirebaseRepo.timestampStr(a.get("createdAt"))));
                            cb.onSuccess(docs);
                        })
                        .addOnFailureListener(e2 -> cb.onError(FirebaseRepo.errMsg(e2))));
    }

    // 3. Orders Management + Export A4/A5 Report + Ratings Viewer
    private void renderOrdersAdmin() {
        LinearLayout bar = UiKit.card(requireContext());
        Button btnExportReport = UiKit.goldButton(requireContext(), "تصدير تقرير الطلبات الشامل (PDF / PNG A4)");
        Button btnRatings = UiKit.emeraldButton(requireContext(), "عرض سجل تقييمات وتعليقات العملاء");
        bar.addView(btnExportReport);
        bar.addView(btnRatings);
        root.addView(bar);

        LinearLayout summaryCard = UiKit.heroCard(requireContext());
        root.addView(summaryCard);
        LinearLayout listBox = new LinearLayout(requireContext());
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        final boolean canApproveFinance = FirebaseRepo.isManagerOrAccountant();
        final boolean canDeleteAdmin = FirebaseRepo.isAdmin();

        FirebaseRepo.fetchVehicles(new FirebaseRepo.DataCallback<List<Models.Vehicle>>() {
            @Override public void onSuccess(List<Models.Vehicle> vehs) {
                if (!isAdded()) return;
                FirebaseRepo.fetchOrders(null, new FirebaseRepo.DataCallback<List<Models.Order>>() {
                    @Override public void onSuccess(List<Models.Order> orders) {
                        if (!isAdded()) return;
                        fetchRecentTransfers(200, new FirebaseRepo.DataCallback<List<DocumentSnapshot>>() {
                            @Override public void onSuccess(List<DocumentSnapshot> transferDocs) {
                                if (!isAdded()) return;
                                Map<String, DocumentSnapshot> transfersByOrderId = new HashMap<>();
                                int pendingTransfers = 0;
                                for (DocumentSnapshot transfer : transferDocs) {
                                    String tStatus = FirebaseRepo.str(transfer.get("status"), "");
                                    if ("pending".equals(tStatus)) pendingTransfers++;
                                    if ("order".equals(FirebaseRepo.str(transfer.get("purpose"), "order"))) {
                                        String orderId = FirebaseRepo.str(transfer.get("orderId"), "");
                                        if (!orderId.isEmpty()) {
                                            DocumentSnapshot existing = transfersByOrderId.get(orderId);
                                            if (existing == null || "pending".equals(tStatus)) {
                                                // Never overwrite an active pending transfer with an older rejected one
                                                if (existing == null || !"pending".equals(FirebaseRepo.str(existing.get("status"), ""))) {
                                                    transfersByOrderId.put(orderId, transfer);
                                                }
                                            }
                                        }
                                    }
                                }

                                int verifiedCount = 0;
                                int codUnpaidCount = 0;
                                int creditCount = 0;
                                double verifiedTotal = 0;
                                double creditTotal = 0;
                                for (Models.Order order : orders) {
                                    if (order.isVerifiedPaid()) {
                                        verifiedCount++;
                                        verifiedTotal += order.total;
                                    }
                                    if (order.isCodUnpaid()) codUnpaidCount++;
                                    if (order.countsTowardCreditDebt()) {
                                        creditCount++;
                                        creditTotal += order.total;
                                    }
                                }
                                summaryCard.addView(UiKit.heading(requireContext(), "ملخص الطلبات والمدفوعات"));
                                summaryCard.addView(UiKit.subtext(requireContext(), String.format(Locale.US,
                                        "إجمالي الطلبات: %d | فواتير مدفوعة ومعتمدة: %d (%,.0f ج.م) | تحويلات معلقة: %d | دفع عند الاستلام غير مسدد: %d | آجل معتمد: %d (%,.0f ج.م)",
                                        orders.size(), verifiedCount, verifiedTotal, pendingTransfers, codUnpaidCount, creditCount, creditTotal)));

                                btnExportReport.setOnClickListener(v -> {
                                    if (!isAdded()) return;
                                    List<String> lines = new ArrayList<>();
                                    double sum = 0;
                                    for (Models.Order o : orders) {
                                        sum += o.total;
                                        String sid = o.id.length() > 6 ? o.id.substring(0, 6) : o.id;
                                        lines.add("#" + sid + " | " + o.userEmail + " | " + String.format(Locale.US, "%,.0f ج.م", o.total) + " | " + o.status);
                                    }
                                    Bitmap bmp = QrPdfHelper.renderTableReportBitmap("تقرير الطلبات والمبيعات", "إجمالي: " + String.format(Locale.US, "%,.0f ج.م", sum), lines, false);
                                    try {
                                        QrPdfHelper.shareBitmapAsPdf(requireContext(), bmp, "Omda_Orders_Report_A4", "تقرير الطلبات", false);
                                    } finally {
                                        if (bmp != null && !bmp.isRecycled()) bmp.recycle();
                                    }
                                });

                                String[] vPlates = new String[vehs.size() + 1];
                                vPlates[0] = "اختر سيارة الأسطول";
                                for (int i = 0; i < vehs.size(); i++) vPlates[i + 1] = vehs.get(i).plate;

                                for (Models.Order o : orders) {
                                    LinearLayout c = UiKit.card(requireContext());
                                    String sid = o.id.length() > 6 ? o.id.substring(0, 6) : o.id;
                                    c.addView(UiKit.label(requireContext(), "طلب #" + sid + " • " + o.userEmail + " • " + String.format(Locale.US, "%,.0f ج.م", o.total)));
                                    c.addView(UiKit.subtext(requireContext(), "الحالة: " + o.status + " | الدفع: " + o.paymentType + " | السيارة: " + o.assignedVehicle));
                                    c.addView(UiKit.badge(requireContext(), o.paymentBadgeText(), paymentBadgeColor(o), 0xFFFFFFFF));
                                    if (!o.transferRef.isEmpty()) c.addView(UiKit.subtext(requireContext(), "مرجع التحويل: " + o.transferRef));
                                    if (!o.rejectionReason.isEmpty()) c.addView(UiKit.subtext(requireContext(), "سبب الرفض: " + o.rejectionReason));
                                    Spinner spVeh = UiKit.spinner(requireContext(), vPlates);
                                    c.addView(spVeh);

                                    LinearLayout paymentBtns = UiKit.row(requireContext());
                                    Button bInvoice = UiKit.emeraldButton(requireContext(), "الفاتورة QR");
                                    bInvoice.setOnClickListener(v -> showOrderInvoiceDialog(o));
                                    paymentBtns.addView(bInvoice);
                                    addReceiptButton(paymentBtns, o.receiptUrl);
                                    c.addView(paymentBtns);

                                    LinearLayout reviewBtns = UiKit.row(requireContext());
                                    if (canApproveFinance) {
                                        if (o.isCreditPendingApproval()) {
                                            Button bApproveCredit = UiKit.coloredButton(requireContext(), "موافقة الآجل", 0xFF15803D, 0xFFFFFFFF);
                                            bApproveCredit.setOnClickListener(v -> approveCreditOrder(o, bApproveCredit));
                                            reviewBtns.addView(bApproveCredit);
                                            Button bRejectCredit = UiKit.coloredButton(requireContext(), "رفض الآجل", 0xFFDC2626, 0xFFFFFFFF);
                                            bRejectCredit.setOnClickListener(v -> promptCreditOrderRejection(o, bRejectCredit));
                                            reviewBtns.addView(bRejectCredit);
                                        } else if (o.isPendingReview()) {
                                            Button bApprove = UiKit.coloredButton(requireContext(),
                                                    o.isElectronicTransfer() ? "اعتماد التحويل" : "تأكيد الدفع", 0xFF15803D, 0xFFFFFFFF);
                                            bApprove.setOnClickListener(v -> approvePayment(transfersByOrderId.get(o.id), o, bApprove));
                                            reviewBtns.addView(bApprove);
                                            Button bReject = UiKit.coloredButton(requireContext(), "رفض", 0xFFDC2626, 0xFFFFFFFF);
                                            bReject.setOnClickListener(v -> promptPaymentRejection(transfersByOrderId.get(o.id), o, bReject));
                                            reviewBtns.addView(bReject);
                                        } else if (o.isCodUnpaid()) {
                                            Button bConfirmCash = UiKit.coloredButton(requireContext(), "تأكيد الدفع", 0xFF15803D, 0xFFFFFFFF);
                                            bConfirmCash.setOnClickListener(v -> confirmCodPayment(o, bConfirmCash));
                                            reviewBtns.addView(bConfirmCash);
                                        }
                                    }
                                    if (reviewBtns.getChildCount() > 0) c.addView(reviewBtns);

                                    LinearLayout btns = UiKit.row(requireContext());
                                    Button bAssign = UiKit.coloredButton(requireContext(), "تعيين سيارة", 0xFF173627, 0xFFD4AF37);
                                    Button bDone = UiKit.coloredButton(requireContext(), "تم التسليم", 0xFF15803D, 0xFFFFFFFF);

                                    bAssign.setOnClickListener(x -> {
                                        if (!isAdded()) return;
                                        if (o.isDelivered()) {
                                            UiKit.toast(getContext(), "تم تسليم هذا الطلب بالفعل ولا يمكن إعادة تعيين سيارة له.");
                                            return;
                                        }
                                        if (o.isPendingReview() || o.isRejectedPayment()) {
                                            new AlertDialog.Builder(requireContext())
                                                    .setTitle("تعذر تعيين السيارة")
                                                    .setMessage(o.isRejectedPayment()
                                                            ? "تم رفض إثبات الدفع. راجع سبب الرفض قبل إسناد السيارة."
                                                            : "يجب اعتماد الدفع أو موافقة الآجل قبل إسناد السيارة.")
                                                    .setPositiveButton("حسناً", null).show();
                                            return;
                                        }
                                        int idx = spVeh.getSelectedItemPosition();
                                        if (idx <= 0) { UiKit.toast(getContext(), "اختر سيارة من القائمة أولاً"); return; }
                                        Models.Vehicle sel = vehs.get(idx - 1);
                                        bAssign.setEnabled(false);
                                        Map<String, Object> up = new HashMap<>();
                                        up.put("assignedVehicle", sel.plate);
                                        up.put("assignedDriver", sel.driver);
                                        up.put("status", "جاري التوصيل عبر سيارة (" + sel.plate + ")");
                                        FirebaseRepo.db().collection("orders").document(o.id).update(up)
                                                .addOnSuccessListener(v -> { if (isAdded()) renderCurrentTab(); })
                                                .addOnFailureListener(e -> {
                                                    if (!isAdded()) return;
                                                    bAssign.setEnabled(true);
                                                    UiKit.toast(getContext(), "تعذر تعيين السيارة: " + FirebaseRepo.errMsg(e));
                                                });
                                    });
                                    bDone.setOnClickListener(x -> {
                                        if (!isAdded()) return;
                                        if (o.isPendingReview() || o.isRejectedPayment()) {
                                            new AlertDialog.Builder(requireContext())
                                                    .setTitle("تعذر تأكيد التسليم")
                                                    .setMessage(o.isRejectedPayment()
                                                            ? "تم رفض إثبات الدفع أو طلب الآجل لهذا الطلب."
                                                            : "يجب اعتماد الدفع أو الموافقة على الآجل أولاً قبل تسليم الطلب.")
                                                    .setPositiveButton("حسناً", null).show();
                                            return;
                                        }
                                        if (o.isCodUnpaid()) {
                                            confirmCodDelivery(o, bDone);
                                        } else {
                                            bDone.setEnabled(false);
                                            FirebaseRepo.db().collection("orders").document(o.id).update("status", "تم التسليم بنجاح")
                                                    .addOnSuccessListener(v -> { if (isAdded()) renderCurrentTab(); })
                                                    .addOnFailureListener(e -> {
                                                        if (!isAdded()) return;
                                                        bDone.setEnabled(true);
                                                        UiKit.toast(getContext(), "تعذر تحديث حالة التسليم: " + FirebaseRepo.errMsg(e));
                                                    });
                                        }
                                    });
                                    btns.addView(bAssign);
                                    btns.addView(bDone);
                                    if (canDeleteAdmin) {
                                        Button bDel = UiKit.coloredButton(requireContext(), "حذف", 0xFFDC2626, 0xFFFFFFFF);
                                        bDel.setOnClickListener(x -> confirmDelete("حذف الطلب", "هل تريد حذف الطلب #" + sid + " نهائياً؟", () -> {
                                            bDel.setEnabled(false);
                                            FirebaseRepo.db().collection("orders").document(o.id).delete()
                                                    .addOnSuccessListener(v -> { if (isAdded()) renderCurrentTab(); })
                                                    .addOnFailureListener(e -> {
                                                        if (!isAdded()) return;
                                                        bDel.setEnabled(true);
                                                        UiKit.toast(getContext(), "تعذر حذف الطلب: " + FirebaseRepo.errMsg(e));
                                                    });
                                        }));
                                        btns.addView(bDel);
                                    }
                                    c.addView(btns);
                                    listBox.addView(c);
                                }
                            }
                            @Override public void onError(String e) {
                                if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل التحويلات: " + e);
                            }
                        });
                    }
                    @Override public void onError(String e) {
                        if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل الطلبات: " + e);
                    }
                });
            }
            @Override public void onError(String e) {
                if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل الأسطول: " + e);
            }
        });

        btnRatings.setOnClickListener(v -> {
            FirebaseRepo.db().collection("order_ratings").limit(80).get().addOnSuccessListener(snap -> {
                if (!isAdded()) return;
                StringBuilder sb = new StringBuilder();
                for (DocumentSnapshot d : snap.getDocuments()) {
                    sb.append("★ ").append((int) FirebaseRepo.num(d.get("stars"), 5)).append("/5 — ")
                            .append(FirebaseRepo.str(d.get("userEmail"), "")).append("\n")
                            .append(FirebaseRepo.str(d.get("note"), "(بدون تعليق)")).append("\n\n");
                }
                new AlertDialog.Builder(requireContext())
                        .setTitle("تقييمات العملاء")
                        .setMessage(sb.length() > 0 ? sb.toString() : "لا توجد تقييمات بعد.")
                        .setPositiveButton("إغلاق", null).show();
            }).addOnFailureListener(e -> {
                if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل التقييمات: " + FirebaseRepo.errMsg(e));
            });
        });
    }

    // 4. Accounting, Credit Ledger & Repayments, Transfer Approvals (InstaPay / Wallet) & Payment Config
    private void renderAccountingAdmin() {
        final boolean canApproveFinance = FirebaseRepo.isManagerOrAccountant();
        final boolean canAdminConfig = FirebaseRepo.isAdmin();

        final LinearLayout summaryCard = UiKit.heroCard(requireContext());
        summaryCard.addView(UiKit.heading(requireContext(), "ملخص الفواتير والمدفوعات والآجل"));
        root.addView(summaryCard);

        final LinearLayout creditBalancesCard = UiKit.card(requireContext());
        creditBalancesCard.addView(UiKit.heading(requireContext(), "كشف مديونيات عملاء الآجل"));
        root.addView(creditBalancesCard);

        final LinearLayout creditOrdersCard = UiKit.card(requireContext());
        creditOrdersCard.addView(UiKit.heading(requireContext(), "فواتير وطلبات الآجل"));
        root.addView(creditOrdersCard);

        final LinearLayout paidCard = UiKit.card(requireContext());
        paidCard.addView(UiKit.heading(requireContext(), "سجل الفواتير المدفوعة والمعتمدة"));
        root.addView(paidCard);

        final LinearLayout codCard = UiKit.card(requireContext());
        codCard.addView(UiKit.heading(requireContext(), "فواتير دفع عند الاستلام (بانتظار تأكيد التحصيل)"));
        root.addView(codCard);

        final LinearLayout fallbackCard = UiKit.card(requireContext());
        fallbackCard.addView(UiKit.heading(requireContext(), "طلبات التحويل المعلقة غير المرتبطة بسجل تحويل"));
        root.addView(fallbackCard);

        LinearLayout trCard = UiKit.card(requireContext());
        trCard.addView(UiKit.heading(requireContext(), "مراجعة تحويلات إنستا باي والمحافظ الإلكترونية"));
        final LinearLayout trList = new LinearLayout(requireContext());
        trList.setOrientation(LinearLayout.VERTICAL);
        trCard.addView(trList);
        root.addView(trCard);

        // Cash Repayment Form (Managers & Accountants only)
        final EditText etEmail;
        final EditText etAmt;
        if (canApproveFinance) {
            LinearLayout payForm = UiKit.card(requireContext());
            payForm.addView(UiKit.heading(requireContext(), "تسجيل دفعة سداد نقدي من عميل آجل"));
            etEmail = UiKit.textInput(requireContext(), "البريد الإلكتروني للعميل");
            etAmt = UiKit.numberInput(requireContext(), "المبلغ المسدد (ج.م)");
            final EditText etNote = UiKit.textInput(requireContext(), "ملاحظة / رقم الإيصال");
            Button btnRec = UiKit.goldButton(requireContext(), "تسجيل الدفعة وخصمها من المديونية");
            payForm.addView(etEmail); payForm.addView(etAmt); payForm.addView(etNote); payForm.addView(btnRec);
            root.addView(payForm);

            btnRec.setOnClickListener(v -> {
                if (!FirebaseRepo.isManagerOrAccountant()) {
                    UiKit.toast(getContext(), "صلاحية تسجيل الدفعات مقصورة على الإدارة والمحاسبين.");
                    return;
                }
                String em = etEmail.getText().toString().trim();
                double amt = FirebaseRepo.num(etAmt.getText().toString(), 0);
                if (em.isEmpty() || amt <= 0) {
                    UiKit.toast(getContext(), "أدخل بريد العميل ومبلغاً صحيحاً");
                    return;
                }
                btnRec.setEnabled(false);
                Map<String, Object> cp = new HashMap<>();
                cp.put("clientEmail", em);
                cp.put("amount", amt);
                cp.put("note", etNote.getText().toString().trim());
                cp.put("recordedBy", FirebaseRepo.currentEmail());
                cp.put("date", FirebaseRepo.todayDate());
                cp.put("createdAt", FirebaseRepo.nowIso());
                FirebaseRepo.db().collection("credit_payments").add(cp).addOnSuccessListener(x -> {
                    if (!isAdded()) return;
                    UiKit.toast(getContext(), "تم تسجيل الدفعة بنجاح!");
                    renderCurrentTab();
                }).addOnFailureListener(e -> {
                    if (!isAdded()) return;
                    btnRec.setEnabled(true);
                    UiKit.toast(getContext(), "تعذر تسجيل الدفعة: " + FirebaseRepo.errMsg(e));
                });
            });
        } else {
            etEmail = null;
            etAmt = null;
        }

        // Payment Accounts Settings (InstaPay & Wallet — Admin ONLY!)
        if (canAdminConfig) {
            LinearLayout cfgCard = UiKit.card(requireContext());
            cfgCard.addView(UiKit.heading(requireContext(), "إعدادات حسابات استقبال التحويلات (للمدير العام فقط)"));
            EditText etIpa = UiKit.textInput(requireContext(), "عنوان إنستا باي (IPA)");
            etIpa.setText(FirebaseRepo.paymentConfig.instapayIpa);
            EditText etWallet = UiKit.textInput(requireContext(), "أرقام المحافظ الإلكترونية (كاش)");
            etWallet.setText(FirebaseRepo.paymentConfig.walletNumbers);
            Button btnCfg = UiKit.emeraldButton(requireContext(), "حفظ حسابات الاستقبال");
            cfgCard.addView(etIpa); cfgCard.addView(etWallet); cfgCard.addView(btnCfg);
            root.addView(cfgCard);

            btnCfg.setOnClickListener(v -> {
                if (!FirebaseRepo.isAdmin()) {
                    UiKit.toast(getContext(), "تعديل حسابات استقبال الأموال متاح للمدير العام فقط.");
                    return;
                }
                String ipa = etIpa.getText().toString().trim();
                String wallet = etWallet.getText().toString().trim();
                btnCfg.setEnabled(false);
                Map<String, Object> m = new HashMap<>();
                m.put("instapayIpa", ipa);
                m.put("walletNumbers", wallet);
                m.put("updatedBy", FirebaseRepo.currentEmail());
                m.put("updatedAt", FirebaseRepo.nowIso());
                FirebaseRepo.db().collection("app_settings").document("payments_config").set(m, SetOptions.merge())
                        .addOnSuccessListener(x -> {
                            FirebaseRepo.paymentConfig.instapayIpa = ipa;
                            FirebaseRepo.paymentConfig.walletNumbers = wallet;
                            if (!isAdded()) return;
                            btnCfg.setEnabled(true);
                            UiKit.toast(getContext(), "تم حفظ إعدادات الحسابات!");
                        })
                        .addOnFailureListener(e -> {
                            if (!isAdded()) return;
                            btnCfg.setEnabled(true);
                            UiKit.toast(getContext(), "تعذر حفظ الإعدادات: " + FirebaseRepo.errMsg(e));
                        });
            });
        }

        // Load Transfers, Orders, and Credit Payments (ordered DESC with safe fallbacks)
        fetchRecentTransfers(200, new FirebaseRepo.DataCallback<List<DocumentSnapshot>>() {
            @Override public void onSuccess(List<DocumentSnapshot> transferDocs) {
                if (!isAdded()) return;
                if (transferDocs.isEmpty()) trList.addView(UiKit.subtext(requireContext(), "لا توجد تحويلات مسجلة حالياً."));
                int pendingTransferCount = 0;
                for (DocumentSnapshot transfer : transferDocs) {
                    if ("pending".equals(FirebaseRepo.str(transfer.get("status"), ""))) pendingTransferCount++;
                }
                final int finalPendingTransferCount = pendingTransferCount;

                for (DocumentSnapshot d : transferDocs) {
                    String status = FirebaseRepo.str(d.get("status"), "pending");
                    String email = FirebaseRepo.str(d.get("clientEmail"), "");
                    double amt = FirebaseRepo.num(d.get("amount"), 0);
                    String purpose = FirebaseRepo.str(d.get("purpose"), "order");
                    String refCode = FirebaseRepo.str(d.get("transferRef"), "");
                    String methodLbl = FirebaseRepo.str(d.get("methodLabel"), "");
                    String receiptUrl = FirebaseRepo.str(d.get("receiptUrl"), "");

                    int badgeColor = "approved".equals(status) ? 0xFF15803D
                            : ("rejected".equals(status) ? 0xFFDC2626 : 0xFF7C3AED);

                    LinearLayout c = UiKit.card(requireContext());
                    c.addView(UiKit.badge(requireContext(), status + " • " + methodLbl, badgeColor, 0xFFFFFFFF));
                    c.addView(UiKit.label(requireContext(), email + " — " + String.format(Locale.US, "%,.0f ج.م", amt)));
                    c.addView(UiKit.subtext(requireContext(), "المرجع: " + refCode + " | النوع: " + purpose));
                    if (!receiptUrl.isEmpty()) {
                        Button bViewReceipt = UiKit.emeraldButton(requireContext(), "عرض صورة إيصال التحويل");
                        bViewReceipt.setOnClickListener(v -> {
                            if (!isAdded()) return;
                            ImageView iv = new ImageView(requireContext());
                            iv.setAdjustViewBounds(true);
                            iv.setPadding(16, 16, 16, 16);
                            UiKit.loadImage(iv, receiptUrl);
                            new AlertDialog.Builder(requireContext())
                                    .setTitle("إيصال التحويل — " + email)
                                    .setView(iv)
                                    .setPositiveButton("إغلاق", null)
                                    .show();
                        });
                        c.addView(bViewReceipt);
                    }

                    LinearLayout row = UiKit.row(requireContext());
                    if ("pending".equals(status) && canApproveFinance) {
                        Button bOk = UiKit.coloredButton(requireContext(), "تأكيد الاستلام", 0xFF15803D, 0xFFFFFFFF);
                        Button bRej = UiKit.coloredButton(requireContext(), "رفض", 0xFFDC2626, 0xFFFFFFFF);
                        bOk.setOnClickListener(v -> approvePayment(d, null, bOk));
                        bRej.setOnClickListener(v -> promptPaymentRejection(d, null, bRej));
                        row.addView(bOk); row.addView(bRej);
                    }
                    if (canAdminConfig) {
                        Button bDel = UiKit.coloredButton(requireContext(), "حذف", 0xFF991B1B, 0xFFFFFFFF);
                        bDel.setOnClickListener(v -> confirmDelete("حذف سجل تحويل",
                                "حذف سجل التحويل هذا من الأرشيف (لن يحذف دفعات السداد المعتمدة)؟", () -> {
                                    bDel.setEnabled(false);
                                    FirebaseRepo.db().collection("payment_transfers").document(d.getId()).delete()
                                            .addOnSuccessListener(x -> { if (isAdded()) renderCurrentTab(); })
                                            .addOnFailureListener(e -> {
                                                if (!isAdded()) return;
                                                bDel.setEnabled(true);
                                                UiKit.toast(getContext(), "تعذر الحذف: " + FirebaseRepo.errMsg(e));
                                            });
                                }));
                        row.addView(bDel);
                    }
                    if (row.getChildCount() > 0) c.addView(row);
                    trList.addView(c);
                }

                FirebaseRepo.fetchOrders(null, new FirebaseRepo.DataCallback<List<Models.Order>>() {
                    @Override public void onSuccess(List<Models.Order> orders) {
                        if (!isAdded()) return;
                        FirebaseRepo.fetchCreditPayments(null, new FirebaseRepo.DataCallback<List<Models.CreditPayment>>() {
                            @Override public void onSuccess(List<Models.CreditPayment> creditPayments) {
                                if (!isAdded()) return;
                                populateAccountingLedgers(summaryCard, creditBalancesCard, creditOrdersCard,
                                        paidCard, codCard, fallbackCard,
                                        transferDocs, orders, creditPayments,
                                        finalPendingTransferCount, etEmail, etAmt);
                            }
                            @Override public void onError(String cpErr) {
                                if (!isAdded()) return;
                                populateAccountingLedgers(summaryCard, creditBalancesCard, creditOrdersCard,
                                        paidCard, codCard, fallbackCard,
                                        transferDocs, orders, new ArrayList<>(),
                                        finalPendingTransferCount, etEmail, etAmt);
                                UiKit.toast(getContext(), "تعذر تحميل دفعات الآجل: " + cpErr);
                            }
                        });
                    }
                    @Override public void onError(String error) {
                        if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل سجل الفواتير: " + error);
                    }
                });
            }
            @Override public void onError(String e) {
                if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل التحويلات: " + e);
            }
        });
    }

    private void populateAccountingLedgers(LinearLayout summaryCard,
                                           LinearLayout creditBalancesCard,
                                           LinearLayout creditOrdersCard,
                                           LinearLayout paidCard,
                                           LinearLayout codCard,
                                           LinearLayout fallbackCard,
                                           List<DocumentSnapshot> transferDocs,
                                           List<Models.Order> orders,
                                           List<Models.CreditPayment> creditPayments,
                                           int pendingTransferCount,
                                           final EditText etEmail,
                                           final EditText etAmt) {
        int verifiedCount = 0;
        int codCount = 0;
        int creditOrderCount = 0;
        int activeCreditOrderCount = 0;
        double verifiedTotal = 0;
        double totalCreditSales = 0;
        double totalCreditRepaid = 0;

        Set<String> linkedOrderIds = new HashSet<>();
        for (DocumentSnapshot transfer : transferDocs) {
            if ("order".equals(FirebaseRepo.str(transfer.get("purpose"), "order"))) {
                String linkedId = FirebaseRepo.str(transfer.get("orderId"), "");
                if (!linkedId.isEmpty()) linkedOrderIds.add(linkedId);
            }
        }

        // Per-client credit ledger maps (only APPROVED, non-rejected credit orders count toward debt)
        Map<String, String> displayEmailByKey = new LinkedHashMap<>();
        Map<String, Double> debitByKey = new HashMap<>();
        Map<String, Double> paidByKey = new HashMap<>();
        Map<String, Integer> orderCountByKey = new HashMap<>();

        for (Models.Order order : orders) {
            if (order.isVerifiedPaid()) {
                verifiedCount++;
                verifiedTotal += order.total;
                addLedgerOrder(paidCard, order, false);
            }
            if (order.isCodUnpaid()) {
                codCount++;
                addLedgerOrder(codCard, order, true);
            }
            if (order.isCreditOrder()) {
                creditOrderCount++;
                addCreditOrder(creditOrdersCard, order, etEmail, etAmt);

                if (order.countsTowardCreditDebt()) {
                    activeCreditOrderCount++;
                    totalCreditSales += order.total;
                    String rawEmail = order.userEmail != null ? order.userEmail.trim() : "";
                    String key = rawEmail.toLowerCase(Locale.ROOT);
                    if (!key.isEmpty()) {
                        if (!displayEmailByKey.containsKey(key)) displayEmailByKey.put(key, rawEmail);
                        double prevDebit = debitByKey.containsKey(key) ? debitByKey.get(key) : 0.0;
                        int prevCnt = orderCountByKey.containsKey(key) ? orderCountByKey.get(key) : 0;
                        debitByKey.put(key, prevDebit + order.total);
                        orderCountByKey.put(key, prevCnt + 1);
                    }
                }
            }
            if ("pending_verification".equals(order.paymentStatus) && !linkedOrderIds.contains(order.id)) {
                addFallbackPaymentOrder(fallbackCard, order);
            }
        }

        for (Models.CreditPayment cp : creditPayments) {
            String rawEmail = cp.clientEmail != null ? cp.clientEmail.trim() : "";
            double amt = cp.amount;
            if (amt <= 0) continue;
            totalCreditRepaid += amt;
            String key = rawEmail.toLowerCase(Locale.ROOT);
            if (!key.isEmpty()) {
                if (!displayEmailByKey.containsKey(key)) displayEmailByKey.put(key, rawEmail);
                double prevPaid = paidByKey.containsKey(key) ? paidByKey.get(key) : 0.0;
                paidByKey.put(key, prevPaid + amt);
            }
        }

        // Render Per-Client Credit Balances
        double totalRemainingDebt = 0;
        if (displayEmailByKey.isEmpty()) {
            creditBalancesCard.addView(UiKit.subtext(requireContext(), "لا توجد حسابات آجل أو دفعات سداد مسجلة حالياً."));
        } else {
            for (Map.Entry<String, String> entry : displayEmailByKey.entrySet()) {
                final String key = entry.getKey();
                final String clientEmail = entry.getValue();
                double debit = debitByKey.containsKey(key) ? debitByKey.get(key) : 0.0;
                double paid = paidByKey.containsKey(key) ? paidByKey.get(key) : 0.0;
                int cnt = orderCountByKey.containsKey(key) ? orderCountByKey.get(key) : 0;
                final double remaining = debit - paid;
                if (remaining > 0) totalRemainingDebt += remaining;

                LinearLayout c = UiKit.card(requireContext());
                String badgeTxt;
                int badgeBg;
                if (remaining > 0.5) {
                    badgeTxt = String.format(Locale.US, "مديونية متبقية: %,.0f ج.م", remaining);
                    badgeBg = 0xFFDC2626;
                } else if (remaining < -0.5) {
                    badgeTxt = String.format(Locale.US, "رصيد دائن للعميل: %,.0f ج.م", Math.abs(remaining));
                    badgeBg = 0xFF1D4ED8;
                } else {
                    badgeTxt = "✓ الحساب خالص بالكامل";
                    badgeBg = 0xFF15803D;
                }
                c.addView(UiKit.badge(requireContext(), badgeTxt, badgeBg, 0xFFFFFFFF));
                c.addView(UiKit.label(requireContext(), clientEmail));
                c.addView(UiKit.subtext(requireContext(), String.format(Locale.US,
                        "إجمالي الآجل المعتمد: %,.0f ج.م (%d فاتورة) | المسدد: %,.0f ج.م",
                        debit, cnt, paid)));

                if (remaining > 0.5 && etEmail != null && etAmt != null) {
                    Button bFill = UiKit.goldButton(requireContext(), "تعبئة بيانات العميل للسداد النقدي ↓");
                    bFill.setOnClickListener(v -> {
                        etEmail.setText(clientEmail);
                        etAmt.setText(String.valueOf(Math.round(remaining)));
                        etAmt.requestFocus();
                        UiKit.toast(getContext(), "تم تعبئة بريد العميل والمبلغ في نموذج السداد بالأسفل");
                    });
                    c.addView(bFill);
                }
                creditBalancesCard.addView(c);
            }
        }

        if (creditOrderCount == 0) creditOrdersCard.addView(UiKit.subtext(requireContext(), "لا توجد فواتير أو طلبات آجل مسجلة حالياً."));
        if (verifiedCount == 0) paidCard.addView(UiKit.subtext(requireContext(), "لا توجد فواتير مدفوعة ومعتمدة حالياً."));
        if (codCount == 0) codCard.addView(UiKit.subtext(requireContext(), "لا توجد فواتير دفع عند الاستلام بانتظار التحصيل."));
        if (fallbackCard.getChildCount() == 1) fallbackCard.addView(UiKit.subtext(requireContext(), "لا توجد طلبات تحويل معلقة بدون سجل تحويل."));

        summaryCard.addView(UiKit.subtext(requireContext(), String.format(Locale.US,
                "• إجمالي الطلبات: %d\n• فواتير مدفوعة ومعتمدة: %d (%,.0f ج.م)\n• مبيعات الآجل المعتمدة: %d فاتورة (%,.0f ج.م) | المسدد: %,.0f ج.م | المتبقي: %,.0f ج.م\n• تحويلات معلقة: %d | دفع عند الاستلام غير مسدد: %d",
                orders.size(), verifiedCount, verifiedTotal,
                activeCreditOrderCount, totalCreditSales, totalCreditRepaid, totalRemainingDebt,
                pendingTransferCount, codCount)));
    }

    private int paymentBadgeColor(Models.Order order) {
        if (order.isVerifiedPaid()) return 0xFF15803D;
        if (order.isRejectedPayment()) return 0xFFDC2626;
        if (order.isCreditPendingApproval()) return 0xFFD97706;
        if (order.isPendingReview()) return 0xFF7C3AED;
        if (order.isCreditOrder()) return 0xFF1D4ED8;
        return 0xFFB45309;
    }

    private void addCreditOrder(LinearLayout parent, final Models.Order order, final EditText etEmail, final EditText etAmt) {
        LinearLayout card = UiKit.card(requireContext());
        String sid = order.id.length() > 6 ? order.id.substring(0, 6) : order.id;
        boolean awaitingApproval = order.isCreditPendingApproval();
        card.addView(UiKit.badge(requireContext(),
                awaitingApproval ? "⏳ طلب آجل — بانتظار موافقة الإدارة" : order.paymentBadgeText(),
                paymentBadgeColor(order), 0xFFFFFFFF));
        card.addView(UiKit.label(requireContext(), "فاتورة آجل #" + sid + " • " + order.userEmail + " • "
                + String.format(Locale.US, "%,.0f ج.م", order.total)));
        card.addView(UiKit.subtext(requireContext(), "الحالة: " + order.status + " | التاريخ: " + order.date + " | الهاتف: " + order.phone));
        if (!order.rejectionReason.isEmpty()) {
            card.addView(UiKit.subtext(requireContext(), "سبب الرفض: " + order.rejectionReason));
        }

        LinearLayout actions = UiKit.row(requireContext());
        Button invoice = UiKit.emeraldButton(requireContext(), "الفاتورة QR");
        invoice.setOnClickListener(v -> showOrderInvoiceDialog(order));
        actions.addView(invoice);

        if (order.countsTowardCreditDebt() && etEmail != null && etAmt != null) {
            Button bRepay = UiKit.coloredButton(requireContext(), "سداد دفعة", 0xFF173627, 0xFFD4AF37);
            bRepay.setOnClickListener(v -> {
                etEmail.setText(order.userEmail != null ? order.userEmail : "");
                etAmt.setText(String.valueOf(Math.round(order.total)));
                etAmt.requestFocus();
                UiKit.toast(getContext(), "تم تعبئة بيانات الفاتورة في نموذج السداد بالأسفل");
            });
            actions.addView(bRepay);
        }
        card.addView(actions);

        if (awaitingApproval && FirebaseRepo.isManagerOrAccountant()) {
            LinearLayout approveRow = UiKit.row(requireContext());
            Button bApproveCredit = UiKit.coloredButton(requireContext(), "موافقة الآجل", 0xFF15803D, 0xFFFFFFFF);
            bApproveCredit.setOnClickListener(v -> approveCreditOrder(order, bApproveCredit));
            approveRow.addView(bApproveCredit);
            Button bRejectCredit = UiKit.coloredButton(requireContext(), "رفض الآجل", 0xFFDC2626, 0xFFFFFFFF);
            bRejectCredit.setOnClickListener(v -> promptCreditOrderRejection(order, bRejectCredit));
            approveRow.addView(bRejectCredit);
            card.addView(approveRow);
        }
        parent.addView(card);
    }

    private void addLedgerOrder(LinearLayout parent, Models.Order order, boolean codUnpaid) {
        LinearLayout card = UiKit.card(requireContext());
        String sid = order.id.length() > 6 ? order.id.substring(0, 6) : order.id;
        card.addView(UiKit.label(requireContext(), "#" + sid + " • " + order.userEmail + " • "
                + String.format(Locale.US, "%,.0f ج.م", order.total)));
        card.addView(UiKit.subtext(requireContext(), order.status + " | " + order.paymentType));
        card.addView(UiKit.badge(requireContext(), order.paymentBadgeText(), paymentBadgeColor(order), 0xFFFFFFFF));
        if (!order.transferRef.isEmpty()) card.addView(UiKit.subtext(requireContext(), "مرجع التحويل: " + order.transferRef));
        if (!order.rejectionReason.isEmpty()) card.addView(UiKit.subtext(requireContext(), "سبب الرفض: " + order.rejectionReason));
        LinearLayout actions = UiKit.row(requireContext());
        Button invoice = UiKit.emeraldButton(requireContext(), "الفاتورة QR");
        invoice.setOnClickListener(v -> showOrderInvoiceDialog(order));
        actions.addView(invoice);
        addReceiptButton(actions, order.receiptUrl);
        card.addView(actions);
        if (codUnpaid && FirebaseRepo.isManagerOrAccountant()) {
            LinearLayout paymentActions = UiKit.row(requireContext());
            Button confirmCash = UiKit.coloredButton(requireContext(), "تأكيد استلام النقدية", 0xFF15803D, 0xFFFFFFFF);
            confirmCash.setOnClickListener(v -> confirmCodPayment(order, confirmCash));
            paymentActions.addView(confirmCash);
            card.addView(paymentActions);
        }
        parent.addView(card);
    }

    private void addFallbackPaymentOrder(LinearLayout parent, Models.Order order) {
        LinearLayout card = UiKit.card(requireContext());
        String sid = order.id.length() > 6 ? order.id.substring(0, 6) : order.id;
        card.addView(UiKit.label(requireContext(), "طلب #" + sid + " • " + order.userEmail + " • "
                + String.format(Locale.US, "%,.0f ج.م", order.total)));
        card.addView(UiKit.badge(requireContext(), order.paymentBadgeText(), paymentBadgeColor(order), 0xFFFFFFFF));
        if (!order.transferRef.isEmpty()) card.addView(UiKit.subtext(requireContext(), "مرجع التحويل: " + order.transferRef));
        LinearLayout actions = UiKit.row(requireContext());
        Button invoice = UiKit.emeraldButton(requireContext(), "الفاتورة QR");
        invoice.setOnClickListener(v -> showOrderInvoiceDialog(order));
        actions.addView(invoice);
        addReceiptButton(actions, order.receiptUrl);
        card.addView(actions);
        if (FirebaseRepo.isManagerOrAccountant()) {
            LinearLayout reviewActions = UiKit.row(requireContext());
            Button approve = UiKit.coloredButton(requireContext(), "اعتماد التحويل", 0xFF15803D, 0xFFFFFFFF);
            approve.setOnClickListener(v -> approvePayment(null, order, approve));
            reviewActions.addView(approve);
            Button reject = UiKit.coloredButton(requireContext(), "رفض", 0xFFDC2626, 0xFFFFFFFF);
            reject.setOnClickListener(v -> promptPaymentRejection(null, order, reject));
            reviewActions.addView(reject);
            card.addView(reviewActions);
        }
        parent.addView(card);
    }

    private void addReceiptButton(LinearLayout actions, String receiptUrl) {
        if (receiptUrl == null || receiptUrl.isEmpty()) return;
        Button receipt = UiKit.emeraldButton(requireContext(), "الإيصال");
        receipt.setOnClickListener(v -> {
            if (!isAdded()) return;
            ImageView image = new ImageView(requireContext());
            image.setAdjustViewBounds(true);
            image.setPadding(16, 16, 16, 16);
            UiKit.loadImage(image, receiptUrl);
            new AlertDialog.Builder(requireContext())
                    .setTitle("إيصال التحويل")
                    .setView(image)
                    .setPositiveButton("إغلاق", null)
                    .show();
        });
        actions.addView(receipt);
    }

    private void showOrderInvoiceDialog(Models.Order order) {
        if (!isAdded()) return;
        Bitmap previewBmp = QrPdfHelper.renderInvoiceBitmap(order, false);
        ImageView preview = new ImageView(requireContext());
        preview.setAdjustViewBounds(true);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setImageBitmap(previewBmp);
        preview.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(requireContext(), 440)));
        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle("معاينة الفاتورة QR")
                .setView(preview)
                .setPositiveButton("مشاركة A4", null)
                .setNegativeButton("مشاركة A5", null)
                .setNeutralButton("إغلاق", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                if (!isAdded()) return;
                Bitmap b = QrPdfHelper.renderInvoiceBitmap(order, false);
                try {
                    QrPdfHelper.shareBitmapAsPdf(requireContext(), b,
                            "Omda_Invoice_A4_" + order.id, "فاتورة الطلب A4", false);
                } finally {
                    if (b != null && !b.isRecycled()) b.recycle();
                }
            });
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> {
                if (!isAdded()) return;
                Bitmap b = QrPdfHelper.renderInvoiceBitmap(order, true);
                try {
                    QrPdfHelper.shareBitmapAsPdf(requireContext(), b,
                            "Omda_Invoice_A5_" + order.id, "فاتورة الطلب A5", true);
                } finally {
                    if (b != null && !b.isRecycled()) b.recycle();
                }
            });
        });
        dialog.setOnDismissListener(d -> {
            preview.setImageDrawable(null);
            if (previewBmp != null && !previewBmp.isRecycled()) previewBmp.recycle();
        });
        dialog.show();
    }

    private void approvePayment(DocumentSnapshot transfer, Models.Order order, Button button) {
        if (!FirebaseRepo.isManagerOrAccountant()) {
            UiKit.toast(getContext(), "صلاحية اعتماد التحويلات مقصورة على الإدارة والمحاسبين.");
            return;
        }
        if (transfer == null && order == null) {
            UiKit.toast(getContext(), "تعذر تحديد الطلب المرتبط بالتحويل");
            return;
        }
        String purpose = transfer == null ? "order" : FirebaseRepo.str(transfer.get("purpose"), "order");
        if ("credit_repayment".equals(purpose)) {
            approveCreditRepayment(transfer, button);
            return;
        }
        if (!"order".equals(purpose)) {
            UiKit.toast(getContext(), "نوع التحويل غير معروف، لم يتم اعتماده");
            return;
        }
        String orderId = transfer == null ? order.id : FirebaseRepo.str(transfer.get("orderId"), "");
        if (orderId.isEmpty()) {
            UiKit.toast(getContext(), "لا يوجد طلب مرتبط بسجل التحويل");
            return;
        }

        button.setEnabled(false);
        String now = FirebaseRepo.nowIso();
        String reviewer = FirebaseRepo.currentEmail();
        DocumentReference orderRef = FirebaseRepo.db().collection("orders").document(orderId);
        DocumentReference transferRef = transfer == null ? null
                : FirebaseRepo.db().collection("payment_transfers").document(transfer.getId());

        FirebaseRepo.db().runTransaction(transaction -> {
            DocumentSnapshot linkedOrder = transaction.get(orderRef);
            if (!linkedOrder.exists()) throw new IllegalStateException("الطلب المرتبط غير موجود");
            if (transferRef != null) {
                DocumentSnapshot latestTransfer = transaction.get(transferRef);
                if (!latestTransfer.exists()) throw new IllegalStateException("سجل التحويل غير موجود");
                String curTransferStatus = FirebaseRepo.str(latestTransfer.get("status"), "pending");
                if (!"pending".equals(curTransferStatus)) {
                    throw new IllegalStateException("تمت معالجة هذا التحويل مسبقاً (" + curTransferStatus + ")");
                }
            }
            String curPayStatus = FirebaseRepo.str(linkedOrder.get("paymentStatus"), "");
            if ("verified".equals(curPayStatus)) {
                throw new IllegalStateException("هذا الطلب معتمد ومدفوع بالفعل");
            }
            String curOrderStatus = FirebaseRepo.str(linkedOrder.get("status"), "");
            Map<String, Object> orderUpdates = new HashMap<>();
            if (!curOrderStatus.contains("تم التسليم")) {
                orderUpdates.put("status", "مدفوع (تم تأكيد التحويل) - قيد الشحن");
            }
            orderUpdates.put("paymentStatus", "verified");
            orderUpdates.put("paidAt", now);
            orderUpdates.put("verifiedBy", reviewer);
            transaction.update(orderRef, orderUpdates);
            if (transferRef != null) {
                Map<String, Object> transferUpdates = new HashMap<>();
                transferUpdates.put("status", "approved");
                transferUpdates.put("reviewedBy", reviewer);
                transferUpdates.put("reviewedAt", now);
                transferUpdates.put("verifiedBy", reviewer);
                transferUpdates.put("verifiedAt", now);
                transaction.update(transferRef, transferUpdates);
            }
            return null;
        }).addOnSuccessListener(ignored -> {
            if (!isAdded()) return;
            UiKit.toast(getContext(), "تم اعتماد الدفع وتحديث الفاتورة بنجاح");
            renderCurrentTab();
        }).addOnFailureListener(error -> {
            if (!isAdded()) return;
            button.setEnabled(true);
            UiKit.toast(getContext(), "تعذر اعتماد الدفع: " + FirebaseRepo.errMsg(error));
        });
    }

    private void approveCreditRepayment(DocumentSnapshot transfer, Button button) {
        if (!FirebaseRepo.isManagerOrAccountant()) {
            UiKit.toast(getContext(), "صلاحية اعتماد السداد مقصورة على الإدارة والمحاسبين.");
            return;
        }
        button.setEnabled(false);
        String now = FirebaseRepo.nowIso();
        String reviewer = FirebaseRepo.currentEmail();
        String storedCreditPaymentId = FirebaseRepo.str(transfer.get("creditPaymentId"), "");
        String creditPaymentId = storedCreditPaymentId.isEmpty() || storedCreditPaymentId.contains("/")
                ? "transfer_" + transfer.getId() : storedCreditPaymentId;
        DocumentReference transferRef =
                FirebaseRepo.db().collection("payment_transfers").document(transfer.getId());
        DocumentReference creditRef =
                FirebaseRepo.db().collection("credit_payments").document(creditPaymentId);
        Map<String, Object> creditPayment = new HashMap<>();
        creditPayment.put("creditPaymentId", creditPaymentId);
        creditPayment.put("clientEmail", FirebaseRepo.str(transfer.get("clientEmail"), ""));
        creditPayment.put("amount", FirebaseRepo.num(transfer.get("amount"), 0));
        creditPayment.put("note", FirebaseRepo.str(transfer.get("methodLabel"), "")
                + " معتمد - مرجع: " + FirebaseRepo.str(transfer.get("transferRef"), ""));
        creditPayment.put("recordedBy", reviewer);
        creditPayment.put("date", FirebaseRepo.todayDate());
        creditPayment.put("createdAt", now);

        FirebaseRepo.db().runTransaction(transaction -> {
            DocumentSnapshot latestTransfer = transaction.get(transferRef);
            if (!latestTransfer.exists()) throw new IllegalStateException("سجل التحويل غير موجود");
            String curStatus = FirebaseRepo.str(latestTransfer.get("status"), "pending");
            if (!"pending".equals(curStatus)) {
                throw new IllegalStateException("تمت معالجة هذا التحويل مسبقاً (" + curStatus + ")");
            }
            DocumentSnapshot existingPayment = transaction.get(creditRef);
            if (!existingPayment.exists()) transaction.set(creditRef, creditPayment);
            Map<String, Object> transferUpdates = new HashMap<>();
            transferUpdates.put("status", "approved");
            transferUpdates.put("reviewedBy", reviewer);
            transferUpdates.put("reviewedAt", now);
            transferUpdates.put("verifiedBy", reviewer);
            transferUpdates.put("verifiedAt", now);
            transferUpdates.put("creditPaymentId", creditPaymentId);
            transaction.update(transferRef, transferUpdates);
            return null;
        }).addOnSuccessListener(ignored -> {
            if (!isAdded()) return;
            UiKit.toast(getContext(), "تم اعتماد السداد وتسجيله مرة واحدة");
            renderCurrentTab();
        }).addOnFailureListener(error -> {
            if (!isAdded()) return;
            button.setEnabled(true);
            UiKit.toast(getContext(), "تعذر اعتماد السداد: " + FirebaseRepo.errMsg(error));
        });
    }

    private void promptPaymentRejection(DocumentSnapshot transfer, Models.Order order, Button button) {
        if (!isAdded()) return;
        EditText reasonInput = UiKit.textInput(requireContext(), "سبب رفض إثبات الدفع");
        new AlertDialog.Builder(requireContext())
                .setTitle("رفض إثبات الدفع")
                .setView(reasonInput)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("تأكيد الرفض", (dialog, which) -> {
                    String reason = reasonInput.getText().toString().trim();
                    if (reason.isEmpty()) {
                        UiKit.toast(getContext(), "أدخل سبب الرفض");
                        return;
                    }
                    rejectPayment(transfer, order, reason, button);
                })
                .show();
    }

    private void rejectPayment(DocumentSnapshot transfer, Models.Order order, String reason, Button button) {
        if (!FirebaseRepo.isManagerOrAccountant()) {
            UiKit.toast(getContext(), "صلاحية رفض التحويلات مقصورة على الإدارة والمحاسبين.");
            return;
        }
        String purpose = transfer == null ? "order" : FirebaseRepo.str(transfer.get("purpose"), "order");
        String orderId = transfer == null ? (order == null ? "" : order.id) : FirebaseRepo.str(transfer.get("orderId"), "");
        if (transfer != null && !"order".equals(purpose) && !"credit_repayment".equals(purpose)) {
            UiKit.toast(getContext(), "نوع التحويل غير معروف، لم يتم رفضه");
            return;
        }
        if ("order".equals(purpose) && orderId.isEmpty()) {
            UiKit.toast(getContext(), "لا يوجد طلب مرتبط بسجل التحويل");
            return;
        }
        button.setEnabled(false);
        String now = FirebaseRepo.nowIso();
        String reviewer = FirebaseRepo.currentEmail();
        Map<String, Object> orderUpdates = new HashMap<>();
        orderUpdates.put("paymentStatus", "rejected");
        orderUpdates.put("rejectionReason", reason);
        orderUpdates.put("rejectReason", reason);
        orderUpdates.put("status", "تم رفض إثبات الدفع - يرجى المراجعة");
        DocumentReference transferRef = transfer == null ? null
                : FirebaseRepo.db().collection("payment_transfers").document(transfer.getId());
        Map<String, Object> transferUpdates = new HashMap<>();
        transferUpdates.put("status", "rejected");
        transferUpdates.put("rejectionReason", reason);
        transferUpdates.put("rejectReason", reason);
        transferUpdates.put("reviewedBy", reviewer);
        transferUpdates.put("reviewedAt", now);

        FirebaseRepo.db().runTransaction(transaction -> {
            if (transferRef != null) {
                DocumentSnapshot latestTransfer = transaction.get(transferRef);
                if (!latestTransfer.exists()) throw new IllegalStateException("سجل التحويل غير موجود");
                if ("approved".equals(FirebaseRepo.str(latestTransfer.get("status"), ""))) {
                    throw new IllegalStateException("لا يمكن رفض تحويل تم اعتماده مسبقاً");
                }
            }
            if ("order".equals(purpose)) {
                DocumentReference orderRef = FirebaseRepo.db().collection("orders").document(orderId);
                DocumentSnapshot linkedOrder = transaction.get(orderRef);
                if (!linkedOrder.exists()) throw new IllegalStateException("الطلب المرتبط غير موجود");
                if ("verified".equals(FirebaseRepo.str(linkedOrder.get("paymentStatus"), ""))) {
                    throw new IllegalStateException("لا يمكن رفض طلب مدفوع ومعتمد بالفعل");
                }
                transaction.update(orderRef, orderUpdates);
            }
            if (transferRef != null) transaction.update(transferRef, transferUpdates);
            return null;
        }).addOnSuccessListener(ignored -> {
            if (!isAdded()) return;
            UiKit.toast(getContext(), "تم رفض إثبات الدفع وتسجيل السبب");
            renderCurrentTab();
        }).addOnFailureListener(error -> {
            if (!isAdded()) return;
            button.setEnabled(true);
            UiKit.toast(getContext(), "تعذر رفض إثبات الدفع: " + FirebaseRepo.errMsg(error));
        });
    }

    private void approveCreditOrder(Models.Order order, Button button) {
        if (!FirebaseRepo.isManagerOrAccountant()) {
            UiKit.toast(getContext(), "صلاحية الموافقة على الآجل مقصورة على الإدارة والمحاسبين.");
            return;
        }
        button.setEnabled(false);
        Map<String, Object> up = new HashMap<>();
        up.put("status", "قيد المراجعة والشحن");
        up.put("paymentMethod", "credit");
        up.put("paymentStatus", "credit_unpaid");
        up.put("paymentType", "آجل (حساب معتمد)");
        up.put("approvedBy", FirebaseRepo.currentEmail());
        up.put("approvedAt", FirebaseRepo.nowIso());
        FirebaseRepo.db().collection("orders").document(order.id).update(up)
                .addOnSuccessListener(ignored -> {
                    if (!isAdded()) return;
                    UiKit.toast(getContext(), "تمت الموافقة على طلب الآجل");
                    renderCurrentTab();
                })
                .addOnFailureListener(error -> {
                    if (!isAdded()) return;
                    button.setEnabled(true);
                    UiKit.toast(getContext(), "تعذرت الموافقة على الآجل: " + FirebaseRepo.errMsg(error));
                });
    }

    private void promptCreditOrderRejection(Models.Order order, Button button) {
        if (!isAdded()) return;
        EditText reasonInput = UiKit.textInput(requireContext(), "سبب رفض طلب الآجل (مثلاً: تجاوز الحد الائتماني)");
        new AlertDialog.Builder(requireContext())
                .setTitle("رفض طلب الشراء الآجل")
                .setView(reasonInput)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("تأكيد الرفض", (d, w) -> {
                    String reason = reasonInput.getText().toString().trim();
                    if (reason.isEmpty()) {
                        UiKit.toast(getContext(), "أدخل سبب الرفض");
                        return;
                    }
                    rejectCreditOrder(order, reason, button);
                })
                .show();
    }

    private void rejectCreditOrder(Models.Order order, String reason, Button button) {
        if (!FirebaseRepo.isManagerOrAccountant()) {
            UiKit.toast(getContext(), "صلاحية رفض الآجل مقصورة على الإدارة والمحاسبين.");
            return;
        }
        button.setEnabled(false);
        Map<String, Object> up = new HashMap<>();
        up.put("paymentStatus", "rejected");
        up.put("rejectionReason", reason);
        up.put("rejectReason", reason);
        up.put("status", "تم رفض طلب الآجل - يرجى المراجعة");
        up.put("reviewedBy", FirebaseRepo.currentEmail());
        up.put("reviewedAt", FirebaseRepo.nowIso());
        FirebaseRepo.db().collection("orders").document(order.id).update(up)
                .addOnSuccessListener(ignored -> {
                    if (!isAdded()) return;
                    UiKit.toast(getContext(), "تم رفض طلب الآجل وتسجيل السبب");
                    renderCurrentTab();
                })
                .addOnFailureListener(error -> {
                    if (!isAdded()) return;
                    button.setEnabled(true);
                    UiKit.toast(getContext(), "تعذر رفض طلب الآجل: " + FirebaseRepo.errMsg(error));
                });
    }

    private void confirmCodPayment(Models.Order order, Button button) {
        if (!FirebaseRepo.isManagerOrAccountant()) {
            UiKit.toast(getContext(), "صلاحية تأكيد التحصيل مقصورة على الإدارة والمحاسبين.");
            return;
        }
        if (!isAdded()) return;
        new AlertDialog.Builder(requireContext())
                .setTitle("تأكيد استلام النقدية")
                .setMessage(String.format(Locale.US, "هل تم استلام كامل مبلغ الفاتورة (%,.0f ج.م)؟", order.total))
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("نعم، تم الاستلام", (dialog, which) -> {
                    button.setEnabled(false);
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("paymentStatus", "verified");
                    updates.put("paidAt", FirebaseRepo.nowIso());
                    updates.put("verifiedBy", FirebaseRepo.currentEmail());
                    if (order.status != null && order.status.contains("تم التسليم")) {
                        updates.put("status", "تم التسليم بنجاح");
                    }
                    FirebaseRepo.db().collection("orders").document(order.id).update(updates)
                            .addOnSuccessListener(ignored -> {
                                if (!isAdded()) return;
                                UiKit.toast(getContext(), "تم تأكيد استلام النقدية");
                                renderCurrentTab();
                            })
                            .addOnFailureListener(error -> {
                                if (!isAdded()) return;
                                button.setEnabled(true);
                                UiKit.toast(getContext(), "تعذر تأكيد النقدية: " + FirebaseRepo.errMsg(error));
                            });
                })
                .show();
    }

    private void confirmCodDelivery(Models.Order order, Button button) {
        if (!isAdded()) return;
        new AlertDialog.Builder(requireContext())
                .setTitle("تأكيد تسليم طلب الدفع عند الاستلام")
                .setMessage("هل تم استلام النقدية من العميل؟")
                .setNegativeButton("لم تُستلم بعد", (dialog, which) -> saveCodDelivery(order, button, false))
                .setPositiveButton("نعم، تم استلامها", (dialog, which) -> saveCodDelivery(order, button, true))
                .show();
    }

    private void saveCodDelivery(Models.Order order, Button button, boolean cashReceived) {
        if (cashReceived && !FirebaseRepo.isManagerOrAccountant()) {
            UiKit.toast(getContext(), "صلاحية اعتماد تحصيل النقدية مقصورة على الإدارة والمحاسبين.");
            return;
        }
        button.setEnabled(false);
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", cashReceived ? "تم التسليم بنجاح" : "تم التسليم (بانتظار توريد النقدية)");
        if (cashReceived) {
            updates.put("paymentStatus", "verified");
            updates.put("paidAt", FirebaseRepo.nowIso());
            updates.put("verifiedBy", FirebaseRepo.currentEmail());
        }
        FirebaseRepo.db().collection("orders").document(order.id).update(updates)
                .addOnSuccessListener(ignored -> {
                    if (!isAdded()) return;
                    UiKit.toast(getContext(), cashReceived ? "تم تأكيد التسليم واستلام النقدية" : "تم تسجيل التسليم بانتظار توريد النقدية");
                    renderCurrentTab();
                })
                .addOnFailureListener(error -> {
                    if (!isAdded()) return;
                    button.setEnabled(true);
                    UiKit.toast(getContext(), "تعذر حفظ حالة التسليم: " + FirebaseRepo.errMsg(error));
                });
    }

    // 5. Export B2B RFQs & Shipment Stages
    private void renderExportAdmin() {
        LinearLayout listBox = new LinearLayout(requireContext());
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        final boolean canDeleteAdmin = FirebaseRepo.isAdmin();

        FirebaseRepo.fetchRfqOrders(null, new FirebaseRepo.DataCallback<List<Models.RfqOrder>>() {
            @Override public void onSuccess(List<Models.RfqOrder> list) {
                if (!isAdded()) return;
                if (list.isEmpty()) listBox.addView(UiKit.subtext(requireContext(), "لا توجد طلبات تصدير أو عينات حالياً."));
                for (Models.RfqOrder r : list) {
                    LinearLayout c = UiKit.card(requireContext());
                    c.addView(UiKit.badge(requireContext(), "SAMPLE".equals(r.incoterm) ? "عينة فحص" : "تصدير B2B • " + r.incoterm, 0xFF173627, 0xFFD4AF37));
                    c.addView(UiKit.label(requireContext(), r.companyName + " — " + r.productTitle));
                    c.addView(UiKit.subtext(requireContext(), "الكمية: " + r.quantity + " | الوجهة: " + r.destination + " | الهاتف: " + r.phone));
                    EditText etCont = UiKit.textInput(requireContext(), "رقم الحاوية / B/L");
                    etCont.setText(r.containerNo);
                    Spinner spStage = UiKit.spinner(requireContext(), new String[]{"1. اعتماد RFQ", "2. التصنيع والتعبئة", "3. الفحص والحجر", "4. التخليص الجمركي", "5. في البحر", "6. وصلت الميناء"});
                    spStage.setSelection(Math.max(0, Math.min(5, r.exportStageStep - 1)));
                    c.addView(etCont); c.addView(spStage);

                    LinearLayout row = UiKit.row(requireContext());
                    Button bSave = UiKit.coloredButton(requireContext(), "حفظ التحديث", 0xFF173627, 0xFFD4AF37);
                    Button bWa = UiKit.coloredButton(requireContext(), "واتساب", 0xFF25D366, 0xFFFFFFFF);
                    bSave.setOnClickListener(v -> {
                        bSave.setEnabled(false);
                        Map<String, Object> up = new HashMap<>();
                        up.put("containerNo", etCont.getText().toString().trim());
                        up.put("exportStageStep", spStage.getSelectedItemPosition() + 1);
                        up.put("status", spStage.getSelectedItem().toString());
                        up.put("updatedAt", FirebaseRepo.nowIso());
                        FirebaseRepo.db().collection("rfq_orders").document(r.id).update(up)
                                .addOnSuccessListener(x -> {
                                    if (!isAdded()) return;
                                    bSave.setEnabled(true);
                                    UiKit.toast(getContext(), "تم التحديث!");
                                })
                                .addOnFailureListener(e -> {
                                    if (!isAdded()) return;
                                    bSave.setEnabled(true);
                                    UiKit.toast(getContext(), "تعذر التحديث: " + FirebaseRepo.errMsg(e));
                                });
                    });
                    bWa.setOnClickListener(v -> UiKit.openWhatsApp(requireContext(), r.phone, "مرحباً " + r.companyName + " بخصوص طلب " + r.productTitle));
                    row.addView(bSave); row.addView(bWa);
                    if (canDeleteAdmin) {
                        Button bDel = UiKit.coloredButton(requireContext(), "حذف", 0xFFDC2626, 0xFFFFFFFF);
                        bDel.setOnClickListener(v -> confirmDelete("حذف طلب التصدير",
                                "هل تريد حذف طلب " + r.companyName + " نهائياً؟", () -> {
                                    bDel.setEnabled(false);
                                    FirebaseRepo.db().collection("rfq_orders").document(r.id).delete()
                                            .addOnSuccessListener(x -> { if (isAdded()) renderCurrentTab(); })
                                            .addOnFailureListener(e -> {
                                                if (!isAdded()) return;
                                                bDel.setEnabled(true);
                                                UiKit.toast(getContext(), "تعذر الحذف: " + FirebaseRepo.errMsg(e));
                                            });
                                }));
                        row.addView(bDel);
                    }
                    c.addView(row);
                    listBox.addView(c);
                }
            }
            @Override public void onError(String e) {
                if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل طلبات التصدير: " + e);
            }
        });
    }

    // 6. Market Prices Admin
    private void renderMarketAdmin() {
        LinearLayout form = UiKit.card(requireContext());
        form.addView(UiKit.heading(requireContext(), "إضافة / تحديث سعر في البورصة اليومية"));
        EditText etAr = UiKit.textInput(requireContext(), "اسم الخامة بالعربية");
        EditText etEn = UiKit.textInput(requireContext(), "اسم الخامة بالإنجليزية");
        EditText etPrice = UiKit.numberInput(requireContext(), "سعر الطن (ج.م)");
        EditText etUnit = UiKit.textInput(requireContext(), "وحدة القياس"); etUnit.setText("طن صب / معبأ");
        Spinner spTrend = UiKit.spinner(requireContext(), new String[]{"stable", "up", "down"});
        EditText etChange = UiKit.textInput(requireContext(), "مقدار التغير (مثال: +200 ج.م أو ثبات)"); etChange.setText("ثبات");
        Button btnSave = UiKit.goldButton(requireContext(), "نشر في البورصة");
        form.addView(etAr); form.addView(etEn); form.addView(etPrice); form.addView(etUnit); form.addView(spTrend); form.addView(etChange); form.addView(btnSave);
        root.addView(form);

        btnSave.setOnClickListener(v -> {
            String nameAr = etAr.getText().toString().trim();
            double p = FirebaseRepo.num(etPrice.getText().toString(), 0);
            if (nameAr.isEmpty() || p <= 0) {
                UiKit.toast(getContext(), "أدخل اسم الخامة وسعراً صحيحاً أكبر من صفر");
                return;
            }
            btnSave.setEnabled(false);
            Map<String, Object> m = new HashMap<>();
            m.put("nameAr", nameAr);
            m.put("nameEn", etEn.getText().toString().trim());
            m.put("price", p);
            m.put("unit", etUnit.getText().toString().trim());
            m.put("trend", spTrend.getSelectedItem().toString());
            m.put("change", etChange.getText().toString().trim());
            m.put("updatedAtLabel", FirebaseRepo.todayDate());
            m.put("updatedAt", FirebaseRepo.nowIso());
            FirebaseRepo.db().collection("market_prices").add(m)
                    .addOnSuccessListener(x -> {
                        if (!isAdded()) return;
                        UiKit.toast(getContext(), "تم النشر!");
                        renderCurrentTab();
                    })
                    .addOnFailureListener(e -> {
                        if (!isAdded()) return;
                        btnSave.setEnabled(true);
                        UiKit.toast(getContext(), "تعذر النشر: " + FirebaseRepo.errMsg(e));
                    });
        });

        LinearLayout listBox = new LinearLayout(requireContext());
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        FirebaseRepo.db().collection("market_prices").limit(80).get()
                .addOnSuccessListener(snap -> {
                    if (!isAdded()) return;
                    if (snap.isEmpty()) {
                        listBox.addView(UiKit.subtext(requireContext(), "لا توجد أسعار منشورة في قاعدة البيانات بعد (تُعرض الأسعار الافتراضية للمستخدمين)."));
                        return;
                    }
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        String nAr = FirebaseRepo.str(d.get("nameAr"), "");
                        double pr = FirebaseRepo.num(d.get("price"), 0);
                        String unit = FirebaseRepo.str(d.get("unit"), "طن");
                        String chg = FirebaseRepo.str(d.get("change"), "");
                        LinearLayout card = UiKit.card(requireContext());
                        card.addView(UiKit.label(requireContext(), nAr + " — " + String.format(Locale.US, "%,.0f ج.م", pr) + " / " + unit));
                        if (!chg.isEmpty()) card.addView(UiKit.subtext(requireContext(), "التغير: " + chg + " | " + FirebaseRepo.str(d.get("updatedAtLabel"), "")));
                        Button bDel = UiKit.coloredButton(requireContext(), "حذف السعر", 0xFFDC2626, 0xFFFFFFFF);
                        bDel.setOnClickListener(x -> confirmDelete("حذف سعر خامة", "هل تريد حذف (" + nAr + ") من البورصة؟", () -> {
                            bDel.setEnabled(false);
                            FirebaseRepo.db().collection("market_prices").document(d.getId()).delete()
                                    .addOnSuccessListener(z -> { if (isAdded()) renderCurrentTab(); })
                                    .addOnFailureListener(e -> {
                                        if (!isAdded()) return;
                                        bDel.setEnabled(true);
                                        UiKit.toast(getContext(), "تعذر الحذف: " + FirebaseRepo.errMsg(e));
                                    });
                        }));
                        card.addView(bDel);
                        listBox.addView(card);
                    }
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل قائمة الأسعار: " + FirebaseRepo.errMsg(e));
                });
    }

    // 7. Quality Certs Admin
    private void renderQualityAdmin() {
        LinearLayout form = UiKit.card(requireContext());
        form.addView(UiKit.heading(requireContext(), "إضافة شهادة جودة / تحليل معملي"));
        EditText etTitle = UiKit.textInput(requireContext(), "عنوان الشهادة / المنتج");
        EditText etCert = UiKit.textInput(requireContext(), "رقم الشهادة (مثال: LAB-EG-2026-884)");
        EditText etProt = UiKit.textInput(requireContext(), "نسبة البروتين (مثال: 23.4%)");
        EditText etMoist = UiKit.textInput(requireContext(), "نسبة الرطوبة (مثال: 11.2%)");
        EditText etEnergy = UiKit.textInput(requireContext(), "الطاقة الممثلة (مثال: 3050 kcal)");
        EditText etAfla = UiKit.textInput(requireContext(), "السموم الفطرية"); etAfla.setText("< 5 ppb (آمن تماماً)");
        Button btnSave = UiKit.goldButton(requireContext(), "نشر الشهادة");
        form.addView(etTitle); form.addView(etCert); form.addView(etProt); form.addView(etMoist); form.addView(etEnergy); form.addView(etAfla); form.addView(btnSave);
        root.addView(form);

        btnSave.setOnClickListener(v -> {
            String title = etTitle.getText().toString().trim();
            if (title.isEmpty()) {
                UiKit.toast(getContext(), "أدخل عنوان الشهادة أولاً");
                return;
            }
            btnSave.setEnabled(false);
            Map<String, Object> m = new HashMap<>();
            m.put("title", title);
            m.put("certNo", etCert.getText().toString().trim());
            m.put("protein", etProt.getText().toString().trim());
            m.put("moisture", etMoist.getText().toString().trim());
            m.put("energy", etEnergy.getText().toString().trim());
            m.put("aflatoxin", etAfla.getText().toString().trim());
            m.put("createdAt", FirebaseRepo.nowIso());
            FirebaseRepo.db().collection("quality_certs").add(m)
                    .addOnSuccessListener(x -> {
                        if (!isAdded()) return;
                        UiKit.toast(getContext(), "تم نشر الشهادة!");
                        renderCurrentTab();
                    })
                    .addOnFailureListener(e -> {
                        if (!isAdded()) return;
                        btnSave.setEnabled(true);
                        UiKit.toast(getContext(), "تعذر نشر الشهادة: " + FirebaseRepo.errMsg(e));
                    });
        });

        LinearLayout listBox = new LinearLayout(requireContext());
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        FirebaseRepo.db().collection("quality_certs").limit(80).get()
                .addOnSuccessListener(snap -> {
                    if (!isAdded()) return;
                    if (snap.isEmpty()) {
                        listBox.addView(UiKit.subtext(requireContext(), "لا توجد شهادات منشورة في قاعدة البيانات بعد."));
                        return;
                    }
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        String title = FirebaseRepo.str(d.get("title"), "");
                        String certNo = FirebaseRepo.str(d.get("certNo"), "");
                        LinearLayout card = UiKit.card(requireContext());
                        card.addView(UiKit.label(requireContext(), title + (certNo.isEmpty() ? "" : " • " + certNo)));
                        card.addView(UiKit.subtext(requireContext(), "البروتين: " + FirebaseRepo.str(d.get("protein"), "-")
                                + " | الرطوبة: " + FirebaseRepo.str(d.get("moisture"), "-")
                                + " | السموم: " + FirebaseRepo.str(d.get("aflatoxin"), "-")));
                        Button bDel = UiKit.coloredButton(requireContext(), "حذف الشهادة", 0xFFDC2626, 0xFFFFFFFF);
                        bDel.setOnClickListener(x -> confirmDelete("حذف شهادة جودة", "هل تريد حذف الشهادة (" + title + ")؟", () -> {
                            bDel.setEnabled(false);
                            FirebaseRepo.db().collection("quality_certs").document(d.getId()).delete()
                                    .addOnSuccessListener(z -> { if (isAdded()) renderCurrentTab(); })
                                    .addOnFailureListener(e -> {
                                        if (!isAdded()) return;
                                        bDel.setEnabled(true);
                                        UiKit.toast(getContext(), "تعذر الحذف: " + FirebaseRepo.errMsg(e));
                                    });
                        }));
                        card.addView(bDel);
                        listBox.addView(card);
                    }
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل الشهادات: " + FirebaseRepo.errMsg(e));
                });
    }

    // 8. Admin Live Chat Threads (WhatsApp-Style Inbox + Conversation Bubbles)
    private int chatDp(android.content.Context ctx, int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    private android.graphics.drawable.GradientDrawable chatBoxBg(android.content.Context ctx, int fill, int stroke, int radiusDp, int strokeDp) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(chatDp(ctx, radiusDp));
        if (strokeDp > 0) g.setStroke(chatDp(ctx, strokeDp), stroke);
        return g;
    }

    private void renderChatsAdmin() {
        android.content.Context ctx = requireContext();
        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        root.addView(container);
        renderAdminChatInbox(container);
    }

    private void renderAdminChatInbox(LinearLayout container) {
        if (!isAdded()) return;
        final int myToken = ++chatViewToken;
        android.content.Context ctx = requireContext();
        container.removeAllViews();

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        header.setPadding(chatDp(ctx, 4), chatDp(ctx, 4), chatDp(ctx, 4), chatDp(ctx, 10));

        android.widget.TextView tvTitle = new android.widget.TextView(ctx);
        tvTitle.setText("💬 محادثات العملاء");
        tvTitle.setTextSize(17);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        tvTitle.setTextColor(android.graphics.Color.parseColor("#E2C195"));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tvTitle.setLayoutParams(tp);

        android.widget.TextView btnRef = new android.widget.TextView(ctx);
        btnRef.setText("تحديث ↻");
        btnRef.setTextSize(13);
        btnRef.setTypeface(null, android.graphics.Typeface.BOLD);
        btnRef.setTextColor(android.graphics.Color.parseColor("#E2C195"));
        btnRef.setPadding(chatDp(ctx, 12), chatDp(ctx, 6), chatDp(ctx, 12), chatDp(ctx, 6));
        btnRef.setBackground(chatBoxBg(ctx, android.graphics.Color.parseColor("#1E1810"), android.graphics.Color.parseColor("#635139"), 18, 1));
        btnRef.setOnClickListener(v -> renderAdminChatInbox(container));

        header.addView(tvTitle);
        header.addView(btnRef);
        container.addView(header);

        android.widget.TextView tvLoad = new android.widget.TextView(ctx);
        tvLoad.setText("جاري تحميل المحادثات...");
        tvLoad.setTextColor(android.graphics.Color.parseColor("#A39E95"));
        tvLoad.setPadding(chatDp(ctx, 8), chatDp(ctx, 12), chatDp(ctx, 8), chatDp(ctx, 12));
        container.addView(tvLoad);

        FirebaseRepo.db().collection("chat_threads").limit(80).get()
            .addOnSuccessListener(snap -> {
                if (!isAdded() || myToken != chatViewToken) return;
                container.removeView(tvLoad);
                if (snap.isEmpty()) {
                    container.addView(UiKit.subtext(requireContext(), "لا توجد محادثات عملاء حالياً."));
                    return;
                }
                List<DocumentSnapshot> docs = new ArrayList<>(snap.getDocuments());
                Collections.sort(docs, (a, b) -> {
                    String ta = FirebaseRepo.timestampStr(a.get("updatedAt"));
                    String tb = FirebaseRepo.timestampStr(b.get("updatedAt"));
                    return tb.compareTo(ta);
                });

                android.content.Context c2 = requireContext();
                for (DocumentSnapshot d : docs) {
                    final String threadDocId = d.getId();
                    final String email = FirebaseRepo.str(d.get("userEmail"), threadDocId);
                    final String phone = FirebaseRepo.str(d.get("userPhone"), "");
                    String lastMsg = FirebaseRepo.str(d.get("lastMsg"), "");
                    String lastSender = FirebaseRepo.str(d.get("lastSender"), "");
                    String dateLabel = FirebaseRepo.str(d.get("lastDateLabel"), "");
                    boolean unread = Boolean.TRUE.equals(d.get("unreadAdmin"));

                    LinearLayout rowCard = new LinearLayout(c2);
                    rowCard.setOrientation(LinearLayout.VERTICAL);
                    rowCard.setPadding(chatDp(c2, 14), chatDp(c2, 12), chatDp(c2, 14), chatDp(c2, 12));
                    rowCard.setBackground(chatBoxBg(
                        c2,
                        android.graphics.Color.parseColor("#14151B"),
                        android.graphics.Color.parseColor(unread ? "#C8A97E" : "#2B2927"),
                        18,
                        1
                    ));
                    LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    cardLp.setMargins(0, 0, 0, chatDp(c2, 10));
                    rowCard.setLayoutParams(cardLp);

                    LinearLayout topLine = new LinearLayout(c2);
                    topLine.setOrientation(LinearLayout.HORIZONTAL);
                    topLine.setGravity(android.view.Gravity.CENTER_VERTICAL);

                    android.widget.TextView tvUser = new android.widget.TextView(c2);
                    tvUser.setText(phone.isEmpty() ? email : (email + "\n\u200E" + phone + "\u200E"));
                    tvUser.setTextSize(14);
                    tvUser.setTypeface(null, android.graphics.Typeface.BOLD);
                    tvUser.setTextColor(android.graphics.Color.parseColor("#F4F1EA"));
                    tvUser.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    topLine.addView(tvUser);

                    if (unread) {
                        android.widget.TextView badge = new android.widget.TextView(c2);
                        badge.setText("جديد");
                        badge.setTextSize(11);
                        badge.setTypeface(null, android.graphics.Typeface.BOLD);
                        badge.setTextColor(android.graphics.Color.parseColor("#4EDEA3"));
                        badge.setPadding(chatDp(c2, 10), chatDp(c2, 3), chatDp(c2, 10), chatDp(c2, 3));
                        badge.setBackground(chatBoxBg(c2, android.graphics.Color.parseColor("#072319"), android.graphics.Color.parseColor("#0B4F38"), 14, 1));
                        topLine.addView(badge);
                    } else if (!dateLabel.isEmpty()) {
                        android.widget.TextView tvTime = new android.widget.TextView(c2);
                        tvTime.setText(dateLabel);
                        tvTime.setTextSize(11);
                        tvTime.setTextColor(android.graphics.Color.parseColor("#78736A"));
                        topLine.addView(tvTime);
                    }
                    rowCard.addView(topLine);

                    android.widget.TextView tvPreview = new android.widget.TextView(c2);
                    String prefix = "admin".equalsIgnoreCase(lastSender) ? "الإدارة: " : "العميل: ";
                    tvPreview.setText(lastMsg.isEmpty() ? "اضغط لفتح المحادثة" : (prefix + lastMsg));
                    tvPreview.setTextSize(13);
                    tvPreview.setMaxLines(2);
                    tvPreview.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    tvPreview.setTextColor(android.graphics.Color.parseColor("#A39E95"));
                    tvPreview.setPadding(0, chatDp(c2, 6), 0, chatDp(c2, 4));
                    rowCard.addView(tvPreview);

                    android.widget.TextView tvOpen = new android.widget.TextView(c2);
                    tvOpen.setText("فتح المحادثة والرد ←");
                    tvOpen.setTextSize(12);
                    tvOpen.setTypeface(null, android.graphics.Typeface.BOLD);
                    tvOpen.setTextColor(android.graphics.Color.parseColor("#C8A97E"));
                    rowCard.addView(tvOpen);

                    rowCard.setOnClickListener(v -> openAdminChatThread(container, threadDocId, email, phone));
                    container.addView(rowCard);
                }
            })
            .addOnFailureListener(err -> {
                if (!isAdded() || myToken != chatViewToken) return;
                tvLoad.setText("تعذر تحميل المحادثات: " + FirebaseRepo.errMsg(err));
            });
    }

    private void openAdminChatThread(LinearLayout container, String threadDocId, String email, String phone) {
        if (!isAdded()) return;
        final int myToken = ++chatViewToken;
        final String resolvedThreadId = (threadDocId != null && !threadDocId.trim().isEmpty()) ? threadDocId.trim() : email;
        android.content.Context ctx = requireContext();
        container.removeAllViews();

        // Mark as read silently using exact document ID
        Map<String, Object> readMap = new HashMap<>();
        readMap.put("unreadAdmin", false);
        FirebaseRepo.db().collection("chat_threads").document(resolvedThreadId).set(readMap, SetOptions.merge());

        // Top Conversation Header (Obsidian Harvest)
        LinearLayout topBar = new LinearLayout(ctx);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        topBar.setPadding(chatDp(ctx, 12), chatDp(ctx, 10), chatDp(ctx, 12), chatDp(ctx, 10));
        topBar.setBackground(chatBoxBg(ctx, android.graphics.Color.parseColor("#14151B"), android.graphics.Color.parseColor("#635139"), 16, 1));
        LinearLayout.LayoutParams topLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        topLp.setMargins(0, 0, 0, chatDp(ctx, 10));
        topBar.setLayoutParams(topLp);

        android.widget.TextView btnBack = new android.widget.TextView(ctx);
        btnBack.setText("→ رجوع");
        btnBack.setTextSize(13);
        btnBack.setTypeface(null, android.graphics.Typeface.BOLD);
        btnBack.setTextColor(android.graphics.Color.parseColor("#E2C195"));
        btnBack.setPadding(chatDp(ctx, 10), chatDp(ctx, 6), chatDp(ctx, 10), chatDp(ctx, 6));
        btnBack.setBackground(chatBoxBg(ctx, android.graphics.Color.parseColor("#1E1810"), android.graphics.Color.parseColor("#635139"), 12, 1));
        btnBack.setOnClickListener(v -> renderAdminChatInbox(container));

        android.widget.TextView tvPeer = new android.widget.TextView(ctx);
        tvPeer.setText(phone.isEmpty() ? email : (email + "\n\u200E" + phone + "\u200E"));
        tvPeer.setTextSize(13);
        tvPeer.setTypeface(null, android.graphics.Typeface.BOLD);
        tvPeer.setTextColor(android.graphics.Color.parseColor("#F4F1EA"));
        tvPeer.setPadding(chatDp(ctx, 10), 0, chatDp(ctx, 10), 0);
        tvPeer.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        android.widget.TextView btnReload = new android.widget.TextView(ctx);
        btnReload.setText("↻");
        btnReload.setTextSize(16);
        btnReload.setTypeface(null, android.graphics.Typeface.BOLD);
        btnReload.setTextColor(android.graphics.Color.parseColor("#E2C195"));
        btnReload.setPadding(chatDp(ctx, 10), chatDp(ctx, 4), chatDp(ctx, 10), chatDp(ctx, 4));
        btnReload.setOnClickListener(v -> openAdminChatThread(container, resolvedThreadId, email, phone));

        topBar.addView(btnBack);
        topBar.addView(tvPeer);
        topBar.addView(btnReload);
        container.addView(topBar);

        android.widget.ScrollView chatScroll = new android.widget.ScrollView(ctx);
        chatScroll.setFillViewport(true);
        chatScroll.setBackground(chatBoxBg(ctx, android.graphics.Color.parseColor("#0E0F13"), android.graphics.Color.parseColor("#2B2927"), 16, 1));
        int sh = Math.max(chatDp(ctx, 260), Math.min(chatDp(ctx, 390), Math.round(ctx.getResources().getDisplayMetrics().heightPixels * 0.43f)));
        LinearLayout.LayoutParams msgBoxLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, sh);
        msgBoxLp.setMargins(0, 0, 0, chatDp(ctx, 8));
        chatScroll.setLayoutParams(msgBoxLp);
        chatScroll.setOnTouchListener((v, ev) -> {
            boolean cs = v.canScrollVertically(-1) || v.canScrollVertically(1);
            if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(cs && ev.getActionMasked() != android.view.MotionEvent.ACTION_UP && ev.getActionMasked() != android.view.MotionEvent.ACTION_CANCEL);
            return false;
        });
        LinearLayout msgsBox = new LinearLayout(ctx);
        msgsBox.setOrientation(LinearLayout.VERTICAL);
        msgsBox.setPadding(chatDp(ctx, 10), chatDp(ctx, 10), chatDp(ctx, 10), chatDp(ctx, 10));
        chatScroll.addView(msgsBox);
        container.addView(chatScroll);

        android.widget.TextView tvLoading = new android.widget.TextView(ctx);
        tvLoading.setText("جاري تحميل الرسائل...");
        tvLoading.setTextColor(android.graphics.Color.parseColor("#A39E95"));
        tvLoading.setGravity(android.view.Gravity.CENTER);
        msgsBox.addView(tvLoading);

        // Horizontal Reply Composer Bar
        LinearLayout composer = new LinearLayout(ctx);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        composer.setGravity(android.view.Gravity.CENTER_VERTICAL);
        composer.setPadding(chatDp(ctx, 8), chatDp(ctx, 8), chatDp(ctx, 8), chatDp(ctx, 8));
        composer.setBackground(chatBoxBg(ctx, android.graphics.Color.parseColor("#14151B"), android.graphics.Color.parseColor("#635139"), 16, 1));

        EditText etReply = new EditText(ctx);
        etReply.setHint("اكتب رد الإدارة للعميل...");
        etReply.setTextColor(android.graphics.Color.parseColor("#F4F1EA"));
        etReply.setHintTextColor(android.graphics.Color.parseColor("#78736A"));
        etReply.setTextSize(14);
        etReply.setBackground(null);
        etReply.setPadding(chatDp(ctx, 8), chatDp(ctx, 6), chatDp(ctx, 8), chatDp(ctx, 6));
        etReply.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button bSend = new Button(ctx);
        bSend.setText("إرسال");
        bSend.setAllCaps(false);
        bSend.setTextSize(13);
        bSend.setTypeface(null, android.graphics.Typeface.BOLD);
        bSend.setTextColor(android.graphics.Color.parseColor("#1A140B"));
        bSend.setBackground(chatBoxBg(ctx, android.graphics.Color.parseColor("#C8A97E"), android.graphics.Color.parseColor("#635139"), 12, 1));
        bSend.setPadding(chatDp(ctx, 16), chatDp(ctx, 8), chatDp(ctx, 16), chatDp(ctx, 8));
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, chatDp(ctx, 42));
        sendLp.setMarginStart(chatDp(ctx, 8));
        bSend.setLayoutParams(sendLp);

        composer.addView(etReply);
        composer.addView(bSend);
        container.addView(composer);

        final List<Models.ChatMessage> msgList = new ArrayList<>();
        final int[] lim = {12};
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            if (!isAdded() || myToken != chatViewToken) return;
            android.content.Context c2 = requireContext();
            msgsBox.removeAllViews();
            if (msgList.isEmpty()) {
                android.widget.TextView empty = new android.widget.TextView(c2);
                empty.setText("لا توجد رسائل بعد. اكتب أول رد من الأسفل.");
                empty.setTextColor(android.graphics.Color.parseColor("#A39E95"));
                empty.setGravity(android.view.Gravity.CENTER);
                msgsBox.addView(empty);
                return;
            }
            int st = Math.max(0, msgList.size() - lim[0]);
            if (st > 0) {
                android.widget.TextView bo = new android.widget.TextView(c2);
                bo.setText("↑ عرض الرسائل الأقدم (" + st + ")");
                bo.setTextSize(12); bo.setTypeface(null, android.graphics.Typeface.BOLD);
                bo.setTextColor(android.graphics.Color.parseColor("#E2C195"));
                bo.setPadding(chatDp(c2, 12), chatDp(c2, 6), chatDp(c2, 12), chatDp(c2, 6));
                bo.setBackground(chatBoxBg(c2, android.graphics.Color.parseColor("#1E1810"), android.graphics.Color.parseColor("#635139"), 14, 1));
                LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                olp.gravity = android.view.Gravity.CENTER_HORIZONTAL; olp.bottomMargin = chatDp(c2, 8);
                bo.setLayoutParams(olp);
                bo.setOnClickListener(v -> { lim[0] += 15; draw[0].run(); });
                msgsBox.addView(bo);
            }
            for (int i = st; i < msgList.size(); i++) {
                Models.ChatMessage m = msgList.get(i);
                boolean isAdmin = "admin".equalsIgnoreCase(m.sender);

                LinearLayout row = new LinearLayout(c2);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(isAdmin ? android.view.Gravity.START : android.view.Gravity.END);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rlp.setMargins(0, 0, 0, chatDp(c2, 8));
                row.setLayoutParams(rlp);

                LinearLayout bubble = new LinearLayout(c2);
                bubble.setOrientation(LinearLayout.VERTICAL);
                bubble.setPadding(chatDp(c2, 12), chatDp(c2, 8), chatDp(c2, 12), chatDp(c2, 8));
                bubble.setBackground(chatBoxBg(
                    c2,
                    android.graphics.Color.parseColor(isAdmin ? "#072319" : "#1C1D24"),
                    android.graphics.Color.parseColor(isAdmin ? "#0B4F38" : "#2B2927"),
                    16,
                    1
                ));

                android.widget.TextView tvWho = new android.widget.TextView(c2);
                tvWho.setText(isAdmin ? "الإدارة" : "العميل");
                tvWho.setTextSize(10);
                tvWho.setTypeface(null, android.graphics.Typeface.BOLD);
                tvWho.setTextColor(android.graphics.Color.parseColor(isAdmin ? "#4EDEA3" : "#E2C195"));
                bubble.addView(tvWho);

                android.widget.TextView tvMsg = new android.widget.TextView(c2);
                tvMsg.setText(m.message);
                tvMsg.setTextSize(14);
                tvMsg.setTextIsSelectable(true);
                tvMsg.setTextColor(android.graphics.Color.parseColor("#F4F1EA"));
                tvMsg.setPadding(0, chatDp(c2, 2), 0, chatDp(c2, 2));
                bubble.addView(tvMsg);

                if (m.date != null && !m.date.isEmpty()) {
                    android.widget.TextView tvDt = new android.widget.TextView(c2);
                    tvDt.setText(m.date);
                    tvDt.setTextSize(10);
                    tvDt.setTextColor(android.graphics.Color.parseColor("#A39E95"));
                    bubble.addView(tvDt);
                }

                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                if (isAdmin) blp.setMarginEnd(chatDp(c2, 42));
                else blp.setMarginStart(chatDp(c2, 42));
                bubble.setLayoutParams(blp);

                row.addView(bubble);
                msgsBox.addView(row);
            }
        };

        // Load Messages for this Client
        FirebaseRepo.db().collection("chats").whereEqualTo("userEmail", email).limit(150).get()
            .addOnSuccessListener(snap -> {
                if (!isAdded() || myToken != chatViewToken) return;
                msgList.clear();
                for (DocumentSnapshot d : snap.getDocuments()) {
                    Models.ChatMessage cm = new Models.ChatMessage();
                    cm.id = d.getId();
                    cm.userEmail = FirebaseRepo.str(d.get("userEmail"), email);
                    cm.sender = FirebaseRepo.str(d.get("sender"), "client");
                    cm.message = FirebaseRepo.str(d.get("message"), "");
                    cm.date = FirebaseRepo.str(d.get("date"), "");
                    String ts = FirebaseRepo.timestampStr(d.get("createdAt"));
                    cm.createdAt = ts.isEmpty() ? FirebaseRepo.timestampStr(d.get("timestamp")) : ts;
                    msgList.add(cm);
                }
                Collections.sort(msgList, (a, b) -> a.createdAt.compareTo(b.createdAt));
                draw[0].run();
                chatScroll.post(() -> chatScroll.fullScroll(android.view.View.FOCUS_DOWN));
            })
            .addOnFailureListener(err -> {
                if (!isAdded() || myToken != chatViewToken) return;
                tvLoading.setText("تعذر تحميل الرسائل: " + FirebaseRepo.errMsg(err));
            });

        // Atomic Send Reply Handler (WriteBatch)
        bSend.setOnClickListener(v -> {
            String txt = etReply.getText().toString().trim();
            if (txt.isEmpty()) return;
            bSend.setEnabled(false);
            String nowIso = FirebaseRepo.nowIso();
            String tStr = FirebaseRepo.nowTime();

            Map<String, Object> msg = new HashMap<>();
            msg.put("userEmail", email);
            msg.put("userPhone", phone);
            msg.put("sender", "admin");
            msg.put("message", txt);
            msg.put("timestamp", nowIso);
            msg.put("createdAt", nowIso);
            msg.put("date", tStr);

            Map<String, Object> th = new HashMap<>();
            th.put("userEmail", email);
            th.put("userPhone", phone);
            th.put("lastMsg", txt);
            th.put("lastSender", "admin");
            th.put("lastDateLabel", tStr);
            th.put("updatedAt", nowIso);
            th.put("unreadAdmin", false);

            WriteBatch batch = FirebaseRepo.db().batch();
            DocumentReference msgRef = FirebaseRepo.db().collection("chats").document();
            DocumentReference threadRef = FirebaseRepo.db().collection("chat_threads").document(resolvedThreadId);
            batch.set(msgRef, msg);
            batch.set(threadRef, th, SetOptions.merge());
            batch.commit().addOnSuccessListener(x -> {
                if (!isAdded() || myToken != chatViewToken) return;
                bSend.setEnabled(true);
                etReply.setText("");
                Models.ChatMessage sent = new Models.ChatMessage();
                sent.id = msgRef.getId();
                sent.userEmail = email;
                sent.sender = "admin";
                sent.message = txt;
                sent.date = tStr;
                sent.createdAt = nowIso;
                msgList.add(sent);
                draw[0].run();
                chatScroll.post(() -> chatScroll.fullScroll(android.view.View.FOCUS_DOWN));
                UiKit.toast(getContext(), "تم إرسال الرد");
            }).addOnFailureListener(err -> {
                if (!isAdded() || myToken != chatViewToken) return;
                bSend.setEnabled(true);
                UiKit.toast(getContext(), "فشل إرسال الرد: " + FirebaseRepo.errMsg(err));
            });
        });
    }

    // 9. Fleet & Vehicles Admin
    private void renderFleetAdmin() {
        LinearLayout form = UiKit.card(requireContext());
        form.addView(UiKit.heading(requireContext(), "إضافة سيارة للأسطول"));
        EditText etPlate = UiKit.textInput(requireContext(), "رقم اللوحة (مثال: ر و م 1234)");
        EditText etModel = UiKit.textInput(requireContext(), "النوع والموديل (مثال: ربع نقل / جامبو)");
        EditText etDriver = UiKit.textInput(requireContext(), "بريد السائق المسؤول");
        Button btnSave = UiKit.goldButton(requireContext(), "تسجيل السيارة");
        form.addView(etPlate); form.addView(etModel); form.addView(etDriver); form.addView(btnSave);
        root.addView(form);

        btnSave.setOnClickListener(v -> {
            String plate = etPlate.getText().toString().trim();
            if (plate.isEmpty()) {
                UiKit.toast(getContext(), "أدخل رقم لوحة السيارة أولاً");
                return;
            }
            btnSave.setEnabled(false);
            Map<String, Object> m = new HashMap<>();
            m.put("plate", plate);
            m.put("model", etModel.getText().toString().trim());
            m.put("driver", etDriver.getText().toString().trim());
            m.put("lat", 30.0444); m.put("lng", 31.2357);
            m.put("createdAt", FirebaseRepo.nowIso());
            FirebaseRepo.db().collection("vehicles").add(m)
                    .addOnSuccessListener(x -> {
                        if (!isAdded()) return;
                        UiKit.toast(getContext(), "تم تسجيل السيارة!");
                        renderCurrentTab();
                    })
                    .addOnFailureListener(e -> {
                        if (!isAdded()) return;
                        btnSave.setEnabled(true);
                        UiKit.toast(getContext(), "تعذر تسجيل السيارة: " + FirebaseRepo.errMsg(e));
                    });
        });

        LinearLayout listBox = new LinearLayout(requireContext());
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);
        FirebaseRepo.fetchVehicles(new FirebaseRepo.DataCallback<List<Models.Vehicle>>() {
            @Override public void onSuccess(List<Models.Vehicle> list) {
                if (!isAdded()) return;
                for (Models.Vehicle v : list) {
                    LinearLayout c = UiKit.card(requireContext());
                    c.addView(UiKit.label(requireContext(), v.plate + " (" + v.model + ") • السائق: " + v.driver));
                    Button bDel = UiKit.coloredButton(requireContext(), "حذف", 0xFFDC2626, 0xFFFFFFFF);
                    bDel.setOnClickListener(x -> confirmDelete("حذف سيارة من الأسطول",
                            "هل تريد حذف السيارة (" + v.plate + ")؟", () -> {
                                bDel.setEnabled(false);
                                FirebaseRepo.db().collection("vehicles").document(v.id).delete()
                                        .addOnSuccessListener(z -> { if (isAdded()) renderCurrentTab(); })
                                        .addOnFailureListener(e -> {
                                            if (!isAdded()) return;
                                            bDel.setEnabled(true);
                                            UiKit.toast(getContext(), "تعذر الحذف: " + FirebaseRepo.errMsg(e));
                                        });
                            }));
                    c.addView(bDel);
                    listBox.addView(c);
                }
            }
            @Override public void onError(String e) {
                if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل الأسطول: " + e);
            }
        });
    }

    // 10. Broadcast Notifications
    private void renderNotifsAdmin() {
        LinearLayout form = UiKit.card(requireContext());
        form.addView(UiKit.heading(requireContext(), "إرسال إشعار فوري لجميع المستخدمين"));
        EditText etTitle = UiKit.textInput(requireContext(), "عنوان الإشعار");
        EditText etBody = UiKit.textInput(requireContext(), "نص الرسالة");
        Button btnSend = UiKit.goldButton(requireContext(), "إرسال الإشعار الآن");
        form.addView(etTitle); form.addView(etBody); form.addView(btnSend);
        root.addView(form);

        btnSend.setOnClickListener(v -> {
            String title = etTitle.getText().toString().trim();
            if (title.isEmpty()) {
                UiKit.toast(getContext(), "أدخل عنوان الإشعار أولاً");
                return;
            }
            btnSend.setEnabled(false);
            Map<String, Object> m = new HashMap<>();
            m.put("title", title);
            m.put("body", etBody.getText().toString().trim());
            m.put("date", FirebaseRepo.todayDate());
            m.put("createdAt", FirebaseRepo.nowIso());
            m.put("sentBy", FirebaseRepo.currentEmail());
            m.put("read", false);
            FirebaseRepo.db().collection("notifications").add(m)
                    .addOnSuccessListener(x -> {
                        if (!isAdded()) return;
                        btnSend.setEnabled(true);
                        UiKit.toast(getContext(), "تم إرسال الإشعار بنجاح!");
                        etTitle.setText(""); etBody.setText("");
                    })
                    .addOnFailureListener(e -> {
                        if (!isAdded()) return;
                        btnSend.setEnabled(true);
                        UiKit.toast(getContext(), "تعذر إرسال الإشعار: " + FirebaseRepo.errMsg(e));
                    });
        });
    }

    // 11. Users & Roles Management (Admin Only)
    private void renderUsersAdmin() {
        if (!FirebaseRepo.isAdmin()) {
            root.addView(UiKit.subtext(requireContext(), "إدارة الصلاحيات متاحة للمدير العام فقط."));
            return;
        }
        LinearLayout listBox = new LinearLayout(requireContext());
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        String[] roles = {"customer", "driver", "employee", "accountant", "assistant_manager", "admin"};
        FirebaseRepo.db().collection("users").limit(150).get().addOnSuccessListener(snap -> {
            if (!isAdded()) return;
            String selfEmail = FirebaseRepo.currentEmail();
            for (DocumentSnapshot d : snap.getDocuments()) {
                final String email = d.getId();
                String name = FirebaseRepo.str(d.get("name"), "مستخدم");
                final String role = FirebaseRepo.str(d.get("role"), FirebaseRepo.str(d.get("rol"), "customer"));
                LinearLayout c = UiKit.card(requireContext());
                c.addView(UiKit.label(requireContext(), name + " • " + email));
                c.addView(UiKit.subtext(requireContext(), "الرتبة الحالية: " + role));
                Spinner spRole = UiKit.spinner(requireContext(), roles);
                for (int i = 0; i < roles.length; i++) if (roles[i].equals(role)) spRole.setSelection(i);
                c.addView(spRole);
                Button bUp = UiKit.emeraldButton(requireContext(), "تحديث الرتبة");
                bUp.setOnClickListener(v -> {
                    if (!FirebaseRepo.isAdmin()) return;
                    String nr = spRole.getSelectedItem().toString();
                    if (email.equalsIgnoreCase(selfEmail) && !"admin".equals(nr)) {
                        UiKit.toast(getContext(), "لا يمكنك تخفيض رتبة حسابك الشخصي كمدير عام.");
                        return;
                    }
                    if (nr.equals(role)) {
                        UiKit.toast(getContext(), "الرتبة المختارة هي نفس الرتبة الحالية.");
                        return;
                    }
                    new AlertDialog.Builder(requireContext())
                            .setTitle("تأكيد تغيير الصلاحية")
                            .setMessage("تغيير رتبة (" + email + ") من " + role + " إلى " + nr + "؟")
                            .setNegativeButton("إلغاء", null)
                            .setPositiveButton("تأكيد", (dlg, w) -> {
                                bUp.setEnabled(false);
                                Map<String, Object> up = new HashMap<>();
                                up.put("role", nr); up.put("rol", nr); up.put("col", nr);
                                up.put("updatedBy", FirebaseRepo.currentEmail());
                                up.put("updatedAt", FirebaseRepo.nowIso());
                                FirebaseRepo.db().collection("users").document(email).set(up, SetOptions.merge())
                                        .addOnSuccessListener(x -> {
                                            if (!isAdded()) return;
                                            UiKit.toast(getContext(), "تم تحديث الرتبة!");
                                            renderCurrentTab();
                                        })
                                        .addOnFailureListener(e -> {
                                            if (!isAdded()) return;
                                            bUp.setEnabled(true);
                                            UiKit.toast(getContext(), "تعذر تحديث الرتبة: " + FirebaseRepo.errMsg(e));
                                        });
                            })
                            .show();
                });
                c.addView(bUp);
                listBox.addView(c);
            }
        }).addOnFailureListener(e -> {
            if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل قائمة المستخدمين: " + FirebaseRepo.errMsg(e));
        });
    }
}
