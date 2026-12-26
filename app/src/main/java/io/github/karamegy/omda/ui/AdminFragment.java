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

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.SetOptions;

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

    private void renderCurrentTab() {
        swipe.setRefreshing(false);
        root.removeAllViews();

        LinearLayout hero = UiKit.heroCard(requireContext());
        hero.addView(UiKit.heading(requireContext(), "لوحة الإدارة والتحكم الشامل — العمدة"));
        hero.addView(UiKit.subtext(requireContext(), "حفظ الصور مضغوطة داخل Firestore مجاناً (باقة Spark) • إدارة كاملة لكافة الأقسام"));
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

    // 1. Products CRUD (Firebase Storage Compressed Upload)
    private void renderProductsAdmin() {
        pickedProductImageUri = null;
        LinearLayout form = UiKit.card(requireContext());
        form.addView(UiKit.heading(requireContext(), "إضافة منتج جديد (حفظ الصورة في Firestore)"));
        EditText etAr = UiKit.textInput(requireContext(), "اسم المنتج بالعربية");
        EditText etEn = UiKit.textInput(requireContext(), "اسم المنتج بالإنجليزية (اختياري)");
        EditText etPrice = UiKit.numberInput(requireContext(), "السعر القطاعي (ج.م)");
        EditText etWsPrice = UiKit.numberInput(requireContext(), "سعر الجملة للشكارة 20+ (اختياري)");
        EditText etCat = UiKit.textInput(requireContext(), "معرف القسم (مثال: feed أو export_feed)");
        etCat.setText("feed");
        etCat.setVisibility(View.GONE);
        final java.util.List<String> catIds = new java.util.ArrayList<>();
        catIds.add("feed");
        Spinner spCat = UiKit.spinner(requireContext(), new String[]{"جاري تحميل الأقسام..."});
        spCat.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                if (pos >= 0 && pos < catIds.size()) etCat.setText(catIds.get(pos));
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        FirebaseRepo.db().collection("categories").limit(50).get().addOnSuccessListener(snap -> {
            if (!isAdded()) return;
            java.util.List<String> labels = new java.util.ArrayList<>();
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
            if (!catIds.contains("export_feed")) {
                catIds.add(0, "export_feed");
                labels.add(0, "التصدير والجملة B2B (export_feed)");
            }
            if (catIds.isEmpty()) {
                catIds.add("feed");
                labels.add("أعلاف وحبوب (feed)");
            }
            ArrayAdapter<String> catAd = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item, labels);
            catAd.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spCat.setAdapter(catAd);
            etCat.setText(catIds.get(0));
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
            double price = FirebaseRepo.num(etPrice.getText().toString(), -1);
            if (name.isEmpty() || price < 0) { UiKit.toast(getContext(), "أدخل اسم وسعر صحيح"); return; }
            btnSave.setEnabled(false);

            if (pickedProductImageUri != null) {
                btnSave.setText("جاري ضغط ورفع الصورة...");
                FirebaseStorageHelper.uploadCompressedImage(requireContext(), pickedProductImageUri, "products", new FirebaseStorageHelper.UploadCallback() {
                    @Override public void onProgress(int p) { btnSave.setText("جاري الرفع (" + p + "%)..."); }
                    @Override public void onSuccess(String url) { saveProductDoc(name, etEn.getText().toString().trim(), price, FirebaseRepo.num(etWsPrice.getText().toString(), 0), etCat.getText().toString().trim(), url); }
                    @Override public void onError(String err) { btnSave.setEnabled(true); btnSave.setText("نشر المنتج الآن"); UiKit.toast(getContext(), err); }
                });
            } else {
                saveProductDoc(name, etEn.getText().toString().trim(), price, FirebaseRepo.num(etWsPrice.getText().toString(), 0), etCat.getText().toString().trim(), "");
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
                    bDel.setOnClickListener(x -> FirebaseRepo.db().collection("products").document(p.id).delete().addOnSuccessListener(v -> renderCurrentTab()));
                    c.addView(bDel);
                    listBox.addView(c);
                }
            }
            @Override public void onError(String e) {}
        });
    }

    private void saveProductDoc(String name, String nameEn, double price, double wsPrice, String cat, String mediaUrl) {
        Map<String, Object> m = new HashMap<>();
        m.put("name", name);
        m.put("nameEn", nameEn);
        m.put("price", price);
        m.put("wholesalePrice", wsPrice);
        m.put("wholesaleMinQty", 20);
        m.put("category", cat.isEmpty() ? "feed" : cat);
        m.put("mediaUrl", mediaUrl);
        m.put("mediaType", "image");
        m.put("updatedAt", FirebaseRepo.nowIso());
        FirebaseRepo.db().collection("products").add(m).addOnSuccessListener(r -> {
            UiKit.toast(getContext(), "تم نشر المنتج على Firebase بنجاح!");
            renderCurrentTab();
        });
    }

    // 2. Categories CRUD
    private void renderCategoriesAdmin() {
        LinearLayout form = UiKit.card(requireContext());
        form.addView(UiKit.heading(requireContext(), "إضافة قسم جديد"));
        EditText etId = UiKit.textInput(requireContext(), "معرف القسم (Slug) مثال: poultry");
        EditText etAr = UiKit.textInput(requireContext(), "اسم القسم بالعربية");
        EditText etEn = UiKit.textInput(requireContext(), "اسم القسم بالإنجليزية");
        Button btnSave = UiKit.goldButton(requireContext(), "حفظ القسم");
        form.addView(etId); form.addView(etAr); form.addView(etEn); form.addView(btnSave);
        root.addView(form);

        btnSave.setOnClickListener(v -> {
            String id = etId.getText().toString().trim();
            String ar = etAr.getText().toString().trim();
            if (id.isEmpty() || ar.isEmpty()) return;
            Map<String, Object> m = new HashMap<>();
            m.put("name", ar);
            m.put("nameEn", etEn.getText().toString().trim());
            m.put("icon", "fa-solid fa-wheat-awn");
            FirebaseRepo.db().collection("categories").document(id).set(m, SetOptions.merge())
                    .addOnSuccessListener(x -> { UiKit.toast(getContext(), "تم حفظ القسم!"); renderCurrentTab(); });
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
                    bDel.setOnClickListener(x -> FirebaseRepo.db().collection("categories").document(c.id).delete().addOnSuccessListener(v -> renderCurrentTab()));
                    card.addView(bDel);
                    listBox.addView(card);
                }
            }
            @Override public void onError(String e) {}
        });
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

        FirebaseRepo.fetchVehicles(new FirebaseRepo.DataCallback<List<Models.Vehicle>>() {
            @Override public void onSuccess(List<Models.Vehicle> vehs) {
                FirebaseRepo.fetchOrders(null, new FirebaseRepo.DataCallback<List<Models.Order>>() {
                    @Override public void onSuccess(List<Models.Order> orders) {
                        if (!isAdded()) return;
                        FirebaseRepo.db().collection("payment_transfers").limit(120).get().addOnSuccessListener(transferSnap -> {
                            if (!isAdded()) return;
                            Map<String, DocumentSnapshot> transfersByOrderId = new HashMap<>();
                            int pendingTransfers = 0;
                            for (DocumentSnapshot transfer : transferSnap.getDocuments()) {
                                if ("pending".equals(FirebaseRepo.str(transfer.get("status"), ""))) pendingTransfers++;
                                if ("order".equals(FirebaseRepo.str(transfer.get("purpose"), "order"))) {
                                    String orderId = FirebaseRepo.str(transfer.get("orderId"), "");
                                    if (!orderId.isEmpty()) transfersByOrderId.put(orderId, transfer);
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
                                if (order.isCreditOrder()) {
                                    creditCount++;
                                    creditTotal += order.total;
                                }
                            }
                            summaryCard.addView(UiKit.heading(requireContext(), "ملخص الطلبات والمدفوعات"));
                            summaryCard.addView(UiKit.subtext(requireContext(), String.format(Locale.US,
                                    "إجمالي الطلبات: %d | فواتير مدفوعة ومعتمدة: %d (%,.0f ج.م) | تحويلات معلقة: %d | دفع عند الاستلام غير مسدد: %d | آجل: %d (%,.0f ج.م)",
                                    orders.size(), verifiedCount, verifiedTotal, pendingTransfers, codUnpaidCount, creditCount, creditTotal)));

                            btnExportReport.setOnClickListener(v -> {
                                List<String> lines = new ArrayList<>();
                                double sum = 0;
                                for (Models.Order o : orders) {
                                    sum += o.total;
                                    String sid = o.id.length() > 6 ? o.id.substring(0, 6) : o.id;
                                    lines.add("#" + sid + " | " + o.userEmail + " | " + String.format(Locale.US, "%,.0f ج.م", o.total) + " | " + o.status);
                                }
                                Bitmap bmp = QrPdfHelper.renderTableReportBitmap("تقرير الطلبات والمبيعات", "إجمالي: " + String.format(Locale.US, "%,.0f ج.م", sum), lines, false);
                                QrPdfHelper.shareBitmapAsPdf(requireContext(), bmp, "Omda_Orders_Report_A4", "تقرير الطلبات", false);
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
                                if (o.isCreditOrder() && "طلب آجل - بانتظار موافقة الإدارة".equals(o.status)) {
                                    Button bApproveCredit = UiKit.coloredButton(requireContext(), "موافقة الآجل", 0xFF15803D, 0xFFFFFFFF);
                                    bApproveCredit.setOnClickListener(v -> approveCreditOrder(o, bApproveCredit));
                                    reviewBtns.addView(bApproveCredit);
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
                                if (reviewBtns.getChildCount() > 0) c.addView(reviewBtns);

                                LinearLayout btns = UiKit.row(requireContext());
                                Button bAssign = UiKit.coloredButton(requireContext(), "تعيين سيارة", 0xFF173627, 0xFFD4AF37);
                                Button bDone = UiKit.coloredButton(requireContext(), "تم التسليم", 0xFF15803D, 0xFFFFFFFF);
                                Button bDel = UiKit.coloredButton(requireContext(), "حذف", 0xFFDC2626, 0xFFFFFFFF);

                                bAssign.setOnClickListener(x -> {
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
                                    Map<String, Object> up = new HashMap<>();
                                    up.put("assignedVehicle", sel.plate);
                                    up.put("assignedDriver", sel.driver);
                                    up.put("status", "جاري التوصيل عبر سيارة (" + sel.plate + ")");
                                    FirebaseRepo.db().collection("orders").document(o.id).update(up)
                                            .addOnSuccessListener(v -> renderCurrentTab())
                                            .addOnFailureListener(e -> UiKit.toast(getContext(), "تعذر تعيين السيارة: " + e.getMessage()));
                                });
                                bDone.setOnClickListener(x -> {
                                    if (o.isCodUnpaid()) {
                                        confirmCodDelivery(o, bDone);
                                    } else {
                                        FirebaseRepo.db().collection("orders").document(o.id).update("status", "تم التسليم بنجاح")
                                                .addOnSuccessListener(v -> renderCurrentTab())
                                                .addOnFailureListener(e -> UiKit.toast(getContext(), "تعذر تحديث حالة التسليم: " + e.getMessage()));
                                    }
                                });
                                bDel.setOnClickListener(x -> FirebaseRepo.db().collection("orders").document(o.id).delete()
                                        .addOnSuccessListener(v -> renderCurrentTab())
                                        .addOnFailureListener(e -> UiKit.toast(getContext(), "تعذر حذف الطلب: " + e.getMessage())));
                                btns.addView(bAssign); btns.addView(bDone); btns.addView(bDel);
                                c.addView(btns);
                                listBox.addView(c);
                            }
                        }).addOnFailureListener(e -> UiKit.toast(getContext(), "تعذر تحميل التحويلات: " + e.getMessage()));
                    }
                    @Override public void onError(String e) { UiKit.toast(getContext(), "تعذر تحميل الطلبات: " + e); }
                });
            }
            @Override public void onError(String e) { UiKit.toast(getContext(), "تعذر تحميل الأسطول: " + e); }
        });

        btnRatings.setOnClickListener(v -> {
            FirebaseRepo.db().collection("order_ratings").limit(80).get().addOnSuccessListener(snap -> {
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
            });
        });
    }

    // 4. Accounting, Credit Ledger & Repayments, Transfer Approvals (InstaPay / Wallet) & Payment Config
    private void renderAccountingAdmin() {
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

        // Prepare Cash Repayment Form for Credit Clients (added below cards, referenced by "تعبئة للسداد" buttons)
        LinearLayout payForm = UiKit.card(requireContext());
        payForm.addView(UiKit.heading(requireContext(), "تسجيل دفعة سداد نقدي من عميل آجل"));
        final EditText etEmail = UiKit.textInput(requireContext(), "البريد الإلكتروني للعميل");
        final EditText etAmt = UiKit.numberInput(requireContext(), "المبلغ المسدد (ج.م)");
        final EditText etNote = UiKit.textInput(requireContext(), "ملاحظة / رقم الإيصال");
        Button btnRec = UiKit.goldButton(requireContext(), "تسجيل الدفعة وخصمها من المديونية");
        payForm.addView(etEmail); payForm.addView(etAmt); payForm.addView(etNote); payForm.addView(btnRec);
        root.addView(payForm);

        btnRec.setOnClickListener(v -> {
            String em = etEmail.getText().toString().trim();
            double amt = FirebaseRepo.num(etAmt.getText().toString(), 0);
            if (em.isEmpty() || amt <= 0) {
                UiKit.toast(getContext(), "أدخل بريد العميل ومبلغاً صحيحاً");
                return;
            }
            Map<String, Object> cp = new HashMap<>();
            cp.put("clientEmail", em);
            cp.put("amount", amt);
            cp.put("note", etNote.getText().toString().trim());
            cp.put("recordedBy", FirebaseRepo.currentEmail());
            cp.put("date", FirebaseRepo.todayDate());
            cp.put("createdAt", FirebaseRepo.nowIso());
            FirebaseRepo.db().collection("credit_payments").add(cp).addOnSuccessListener(x -> {
                UiKit.toast(getContext(), "تم تسجيل الدفعة بنجاح!");
                renderCurrentTab();
            }).addOnFailureListener(e -> UiKit.toast(getContext(), "تعذر تسجيل الدفعة: " + e.getMessage()));
        });

        // Payment Accounts Settings (InstaPay & Wallet)
        LinearLayout cfgCard = UiKit.card(requireContext());
        cfgCard.addView(UiKit.heading(requireContext(), "إعدادات حسابات استقبال التحويلات"));
        EditText etIpa = UiKit.textInput(requireContext(), "عنوان إنستا باي (IPA)");
        etIpa.setText(FirebaseRepo.paymentConfig.instapayIpa);
        EditText etWallet = UiKit.textInput(requireContext(), "أرقام المحافظ الإلكترونية (كاش)");
        etWallet.setText(FirebaseRepo.paymentConfig.walletNumbers);
        Button btnCfg = UiKit.emeraldButton(requireContext(), "حفظ حسابات الاستقبال");
        cfgCard.addView(etIpa); cfgCard.addView(etWallet); cfgCard.addView(btnCfg);
        root.addView(cfgCard);

        btnCfg.setOnClickListener(v -> {
            Map<String, Object> m = new HashMap<>();
            m.put("instapayIpa", etIpa.getText().toString().trim());
            m.put("walletNumbers", etWallet.getText().toString().trim());
            m.put("updatedAt", FirebaseRepo.nowIso());
            FirebaseRepo.db().collection("app_settings").document("payments_config").set(m, SetOptions.merge())
                    .addOnSuccessListener(x -> {
                        FirebaseRepo.paymentConfig.instapayIpa = etIpa.getText().toString().trim();
                        FirebaseRepo.paymentConfig.walletNumbers = etWallet.getText().toString().trim();
                        UiKit.toast(getContext(), "تم حفظ إعدادات الحسابات!");
                    });
        });

        // Load Transfers, Orders, and Credit Payments
        FirebaseRepo.db().collection("payment_transfers").limit(80).get().addOnSuccessListener(snap -> {
            if (!isAdded()) return;
            if (snap.isEmpty()) trList.addView(UiKit.subtext(requireContext(), "لا توجد تحويلات مسجلة حالياً."));
            final List<DocumentSnapshot> transferDocs = snap.getDocuments();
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

                LinearLayout c = UiKit.card(requireContext());
                c.addView(UiKit.badge(requireContext(), status + " • " + methodLbl, "approved".equals(status) ? 0xFF15803D : 0xFF7C3AED, 0xFFFFFFFF));
                c.addView(UiKit.label(requireContext(), email + " — " + String.format(Locale.US, "%,.0f ج.م", amt)));
                c.addView(UiKit.subtext(requireContext(), "المرجع: " + refCode + " | النوع: " + purpose));
                if (!receiptUrl.isEmpty()) {
                    Button bViewReceipt = UiKit.emeraldButton(requireContext(), "عرض صورة إيصال التحويل");
                    bViewReceipt.setOnClickListener(v -> {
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
                if ("pending".equals(status)) {
                    Button bOk = UiKit.coloredButton(requireContext(), "تأكيد الاستلام", 0xFF15803D, 0xFFFFFFFF);
                    Button bRej = UiKit.coloredButton(requireContext(), "رفض", 0xFFDC2626, 0xFFFFFFFF);
                    bOk.setOnClickListener(v -> approvePayment(d, null, bOk));
                    bRej.setOnClickListener(v -> promptPaymentRejection(d, null, bRej));
                    row.addView(bOk); row.addView(bRej);
                }
                Button bDel = UiKit.coloredButton(requireContext(), "حذف", 0xFF991B1B, 0xFFFFFFFF);
                bDel.setOnClickListener(v -> FirebaseRepo.db().collection("payment_transfers").document(d.getId()).delete().addOnSuccessListener(x -> renderCurrentTab()));
                row.addView(bDel);
                c.addView(row);
                trList.addView(c);
            }

            FirebaseRepo.fetchOrders(null, new FirebaseRepo.DataCallback<List<Models.Order>>() {
                @Override public void onSuccess(List<Models.Order> orders) {
                    if (!isAdded()) return;
                    FirebaseRepo.db().collection("credit_payments").limit(300).get()
                            .addOnSuccessListener(cpSnap -> {
                                if (!isAdded()) return;
                                populateAccountingLedgers(summaryCard, creditBalancesCard, creditOrdersCard,
                                        paidCard, codCard, fallbackCard,
                                        transferDocs, orders, cpSnap.getDocuments(),
                                        finalPendingTransferCount, etEmail, etAmt);
                            })
                            .addOnFailureListener(cpErr -> {
                                if (!isAdded()) return;
                                populateAccountingLedgers(summaryCard, creditBalancesCard, creditOrdersCard,
                                        paidCard, codCard, fallbackCard,
                                        transferDocs, orders, new ArrayList<>(),
                                        finalPendingTransferCount, etEmail, etAmt);
                                UiKit.toast(getContext(), "تعذر تحميل دفعات الآجل: " + cpErr.getMessage());
                            });
                }
                @Override public void onError(String error) {
                    if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل سجل الفواتير: " + error);
                }
            });
        }).addOnFailureListener(e -> {
            if (isAdded()) UiKit.toast(getContext(), "تعذر تحميل التحويلات: " + e.getMessage());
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
                                           List<DocumentSnapshot> creditPaymentDocs,
                                           int pendingTransferCount,
                                           final EditText etEmail,
                                           final EditText etAmt) {
        int verifiedCount = 0;
        int codCount = 0;
        int creditOrderCount = 0;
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

        // Per-client credit ledger maps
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
                totalCreditSales += order.total;
                addCreditOrder(creditOrdersCard, order, etEmail, etAmt);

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
            if ("pending_verification".equals(order.paymentStatus) && !linkedOrderIds.contains(order.id)) {
                addFallbackPaymentOrder(fallbackCard, order);
            }
        }

        for (DocumentSnapshot cp : creditPaymentDocs) {
            String rawEmail = FirebaseRepo.str(cp.get("clientEmail"), "").trim();
            double amt = FirebaseRepo.num(cp.get("amount"), 0);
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
                        "إجمالي الآجل: %,.0f ج.م (%d فاتورة) | المسدد: %,.0f ج.م",
                        debit, cnt, paid)));

                if (remaining > 0.5) {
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
                "• إجمالي الطلبات: %d\n• فواتير مدفوعة ومعتمدة: %d (%,.0f ج.م)\n• مبيعات الآجل: %d فاتورة (%,.0f ج.م) | المسدد: %,.0f ج.م | المتبقي: %,.0f ج.م\n• تحويلات معلقة: %d | دفع عند الاستلام غير مسدد: %d",
                orders.size(), verifiedCount, verifiedTotal,
                creditOrderCount, totalCreditSales, totalCreditRepaid, totalRemainingDebt,
                pendingTransferCount, codCount)));
    }

    private int paymentBadgeColor(Models.Order order) {
        if (order.isVerifiedPaid()) return 0xFF15803D;
        if (order.isPendingReview()) return 0xFF7C3AED;
        if (order.isRejectedPayment()) return 0xFFDC2626;
        if (order.isCreditOrder()) return 0xFF1D4ED8;
        return 0xFFB45309;
    }

    private void addCreditOrder(LinearLayout parent, final Models.Order order, final EditText etEmail, final EditText etAmt) {
        LinearLayout card = UiKit.card(requireContext());
        String sid = order.id.length() > 6 ? order.id.substring(0, 6) : order.id;
        boolean awaitingApproval = "طلب آجل - بانتظار موافقة الإدارة".equals(order.status);
        card.addView(UiKit.badge(requireContext(),
                awaitingApproval ? "⏳ طلب آجل — بانتظار موافقة الإدارة" : order.paymentBadgeText(),
                awaitingApproval ? 0xFFD97706 : 0xFF1D4ED8, 0xFFFFFFFF));
        card.addView(UiKit.label(requireContext(), "فاتورة آجل #" + sid + " • " + order.userEmail + " • "
                + String.format(Locale.US, "%,.0f ج.م", order.total)));
        card.addView(UiKit.subtext(requireContext(), "الحالة: " + order.status + " | التاريخ: " + order.date + " | الهاتف: " + order.phone));

        LinearLayout actions = UiKit.row(requireContext());
        Button invoice = UiKit.emeraldButton(requireContext(), "الفاتورة QR");
        invoice.setOnClickListener(v -> showOrderInvoiceDialog(order));
        actions.addView(invoice);

        Button bRepay = UiKit.coloredButton(requireContext(), "سداد دفعة", 0xFF173627, 0xFFD4AF37);
        bRepay.setOnClickListener(v -> {
            etEmail.setText(order.userEmail != null ? order.userEmail : "");
            etAmt.setText(String.valueOf(Math.round(order.total)));
            etAmt.requestFocus();
            UiKit.toast(getContext(), "تم تعبئة بيانات الفاتورة في نموذج السداد بالأسفل");
        });
        actions.addView(bRepay);
        card.addView(actions);

        if (awaitingApproval) {
            LinearLayout approveRow = UiKit.row(requireContext());
            Button bApproveCredit = UiKit.coloredButton(requireContext(), "موافقة الإدارة على الآجل", 0xFF15803D, 0xFFFFFFFF);
            bApproveCredit.setOnClickListener(v -> approveCreditOrder(order, bApproveCredit));
            approveRow.addView(bApproveCredit);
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
        if (codUnpaid) {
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
        LinearLayout reviewActions = UiKit.row(requireContext());
        Button approve = UiKit.coloredButton(requireContext(), "اعتماد التحويل", 0xFF15803D, 0xFFFFFFFF);
        approve.setOnClickListener(v -> approvePayment(null, order, approve));
        reviewActions.addView(approve);
        Button reject = UiKit.coloredButton(requireContext(), "رفض", 0xFFDC2626, 0xFFFFFFFF);
        reject.setOnClickListener(v -> promptPaymentRejection(null, order, reject));
        reviewActions.addView(reject);
        card.addView(reviewActions);
        parent.addView(card);
    }

    private void addReceiptButton(LinearLayout actions, String receiptUrl) {
        if (receiptUrl == null || receiptUrl.isEmpty()) return;
        Button receipt = UiKit.emeraldButton(requireContext(), "الإيصال");
        receipt.setOnClickListener(v -> {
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
        ImageView preview = new ImageView(requireContext());
        preview.setAdjustViewBounds(true);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setImageBitmap(QrPdfHelper.renderInvoiceBitmap(order, false));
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
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v ->
                    QrPdfHelper.shareBitmapAsPdf(requireContext(), QrPdfHelper.renderInvoiceBitmap(order, false),
                            "Omda_Invoice_A4_" + order.id, "فاتورة الطلب A4", false));
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v ->
                    QrPdfHelper.shareBitmapAsPdf(requireContext(), QrPdfHelper.renderInvoiceBitmap(order, true),
                            "Omda_Invoice_A5_" + order.id, "فاتورة الطلب A5", true));
        });
        dialog.show();
    }

    private void approvePayment(DocumentSnapshot transfer, Models.Order order, Button button) {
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
        Map<String, Object> orderUpdates = new HashMap<>();
        orderUpdates.put("status", "مدفوع (تم تأكيد التحويل) - قيد الشحن");
        orderUpdates.put("paymentStatus", "verified");
        orderUpdates.put("paidAt", now);
        orderUpdates.put("verifiedBy", FirebaseRepo.currentEmail());
        com.google.firebase.firestore.DocumentReference orderRef = FirebaseRepo.db().collection("orders").document(orderId);
        FirebaseRepo.db().runTransaction(transaction -> {
            DocumentSnapshot linkedOrder = transaction.get(orderRef);
            if (!linkedOrder.exists()) throw new IllegalStateException("الطلب المرتبط غير موجود");
            transaction.update(orderRef, orderUpdates);
            if (transfer != null) {
                Map<String, Object> transferUpdates = new HashMap<>();
                transferUpdates.put("status", "approved");
                transferUpdates.put("reviewedBy", FirebaseRepo.currentEmail());
                transferUpdates.put("reviewedAt", now);
                transaction.update(FirebaseRepo.db().collection("payment_transfers").document(transfer.getId()), transferUpdates);
            }
            return null;
        }).addOnSuccessListener(ignored -> {
            if (!isAdded()) return;
            UiKit.toast(getContext(), "تم اعتماد الدفع وتحديث الفاتورة بنجاح");
            renderCurrentTab();
        }).addOnFailureListener(error -> {
            button.setEnabled(true);
            if (isAdded()) UiKit.toast(getContext(), "تعذر اعتماد الدفع: " + error.getMessage());
        });
    }

    private void approveCreditRepayment(DocumentSnapshot transfer, Button button) {
        button.setEnabled(false);
        String now = FirebaseRepo.nowIso();
        String storedCreditPaymentId = FirebaseRepo.str(transfer.get("creditPaymentId"), "");
        String creditPaymentId = storedCreditPaymentId.isEmpty() || storedCreditPaymentId.contains("/")
                ? "transfer_" + transfer.getId() : storedCreditPaymentId;
        com.google.firebase.firestore.DocumentReference transferRef =
                FirebaseRepo.db().collection("payment_transfers").document(transfer.getId());
        com.google.firebase.firestore.DocumentReference creditRef =
                FirebaseRepo.db().collection("credit_payments").document(creditPaymentId);
        Map<String, Object> creditPayment = new HashMap<>();
        creditPayment.put("creditPaymentId", creditPaymentId);
        creditPayment.put("clientEmail", FirebaseRepo.str(transfer.get("clientEmail"), ""));
        creditPayment.put("amount", FirebaseRepo.num(transfer.get("amount"), 0));
        creditPayment.put("note", FirebaseRepo.str(transfer.get("methodLabel"), "")
                + " معتمد - مرجع: " + FirebaseRepo.str(transfer.get("transferRef"), ""));
        creditPayment.put("recordedBy", FirebaseRepo.currentEmail());
        creditPayment.put("date", FirebaseRepo.todayDate());
        creditPayment.put("createdAt", now);

        FirebaseRepo.db().runTransaction(transaction -> {
            DocumentSnapshot existingPayment = transaction.get(creditRef);
            if (!existingPayment.exists()) transaction.set(creditRef, creditPayment);
            Map<String, Object> transferUpdates = new HashMap<>();
            transferUpdates.put("status", "approved");
            transferUpdates.put("reviewedBy", FirebaseRepo.currentEmail());
            transferUpdates.put("reviewedAt", now);
            transferUpdates.put("creditPaymentId", creditPaymentId);
            transaction.update(transferRef, transferUpdates);
            return null;
        }).addOnSuccessListener(ignored -> {
            if (!isAdded()) return;
            UiKit.toast(getContext(), "تم اعتماد السداد وتسجيله مرة واحدة");
            renderCurrentTab();
        }).addOnFailureListener(error -> {
            button.setEnabled(true);
            if (isAdded()) UiKit.toast(getContext(), "تعذر اعتماد السداد: " + error.getMessage());
        });
    }

    private void promptPaymentRejection(DocumentSnapshot transfer, Models.Order order, Button button) {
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
        Map<String, Object> orderUpdates = new HashMap<>();
        orderUpdates.put("paymentStatus", "rejected");
        orderUpdates.put("rejectionReason", reason);
        orderUpdates.put("status", "تم رفض إثبات الدفع - يرجى المراجعة");
        com.google.firebase.firestore.DocumentReference transferRef = transfer == null ? null
                : FirebaseRepo.db().collection("payment_transfers").document(transfer.getId());
        Map<String, Object> transferUpdates = new HashMap<>();
        transferUpdates.put("status", "rejected");
        transferUpdates.put("reviewedBy", FirebaseRepo.currentEmail());
        transferUpdates.put("reviewedAt", now);

        FirebaseRepo.db().runTransaction(transaction -> {
            if ("order".equals(purpose)) {
                com.google.firebase.firestore.DocumentReference orderRef = FirebaseRepo.db().collection("orders").document(orderId);
                DocumentSnapshot linkedOrder = transaction.get(orderRef);
                if (!linkedOrder.exists()) throw new IllegalStateException("الطلب المرتبط غير موجود");
                transaction.update(orderRef, orderUpdates);
            }
            if (transferRef != null) transaction.update(transferRef, transferUpdates);
            return null;
        }).addOnSuccessListener(ignored -> {
            if (!isAdded()) return;
            UiKit.toast(getContext(), "تم رفض إثبات الدفع وتسجيل السبب");
            renderCurrentTab();
        }).addOnFailureListener(error -> {
            button.setEnabled(true);
            if (isAdded()) UiKit.toast(getContext(), "تعذر رفض إثبات الدفع: " + error.getMessage());
        });
    }

    private void approveCreditOrder(Models.Order order, Button button) {
        button.setEnabled(false);
        FirebaseRepo.db().collection("orders").document(order.id).update("status", "قيد المراجعة والشحن")
                .addOnSuccessListener(ignored -> {
                    UiKit.toast(getContext(), "تمت الموافقة على طلب الآجل");
                    renderCurrentTab();
                })
                .addOnFailureListener(error -> {
                    button.setEnabled(true);
                    UiKit.toast(getContext(), "تعذرت الموافقة على الآجل: " + error.getMessage());
                });
    }

    private void confirmCodPayment(Models.Order order, Button button) {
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
                                UiKit.toast(getContext(), "تم تأكيد استلام النقدية");
                                renderCurrentTab();
                            })
                            .addOnFailureListener(error -> {
                                button.setEnabled(true);
                                UiKit.toast(getContext(), "تعذر تأكيد النقدية: " + error.getMessage());
                            });
                })
                .show();
    }

    private void confirmCodDelivery(Models.Order order, Button button) {
        new AlertDialog.Builder(requireContext())
                .setTitle("تأكيد تسليم طلب الدفع عند الاستلام")
                .setMessage("هل تم استلام النقدية من العميل؟")
                .setNegativeButton("لم تُستلم بعد", (dialog, which) -> saveCodDelivery(order, button, false))
                .setPositiveButton("نعم، تم استلامها", (dialog, which) -> saveCodDelivery(order, button, true))
                .show();
    }

    private void saveCodDelivery(Models.Order order, Button button, boolean cashReceived) {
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
                    UiKit.toast(getContext(), cashReceived ? "تم تأكيد التسليم واستلام النقدية" : "تم تسجيل التسليم بانتظار توريد النقدية");
                    renderCurrentTab();
                })
                .addOnFailureListener(error -> {
                    button.setEnabled(true);
                    UiKit.toast(getContext(), "تعذر حفظ حالة التسليم: " + error.getMessage());
                });
    }

    // 5. Export B2B RFQs & Shipment Stages
    private void renderExportAdmin() {
        LinearLayout listBox = new LinearLayout(requireContext());
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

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
                    Button bDel = UiKit.coloredButton(requireContext(), "حذف", 0xFFDC2626, 0xFFFFFFFF);
                    bSave.setOnClickListener(v -> {
                        Map<String, Object> up = new HashMap<>();
                        up.put("containerNo", etCont.getText().toString().trim());
                        up.put("exportStageStep", spStage.getSelectedItemPosition() + 1);
                        up.put("status", spStage.getSelectedItem().toString());
                        FirebaseRepo.db().collection("rfq_orders").document(r.id).update(up).addOnSuccessListener(x -> UiKit.toast(getContext(), "تم التحديث!"));
                    });
                    bWa.setOnClickListener(v -> UiKit.openWhatsApp(requireContext(), r.phone, "مرحباً " + r.companyName + " بخصوص طلب " + r.productTitle));
                    bDel.setOnClickListener(v -> FirebaseRepo.db().collection("rfq_orders").document(r.id).delete().addOnSuccessListener(x -> renderCurrentTab()));
                    row.addView(bSave); row.addView(bWa); row.addView(bDel);
                    c.addView(row);
                    listBox.addView(c);
                }
            }
            @Override public void onError(String e) {}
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
            double p = FirebaseRepo.num(etPrice.getText().toString(), 0);
            if (etAr.getText().toString().trim().isEmpty() || p <= 0) return;
            Map<String, Object> m = new HashMap<>();
            m.put("nameAr", etAr.getText().toString().trim());
            m.put("nameEn", etEn.getText().toString().trim());
            m.put("price", p);
            m.put("unit", etUnit.getText().toString().trim());
            m.put("trend", spTrend.getSelectedItem().toString());
            m.put("change", etChange.getText().toString().trim());
            m.put("updatedAtLabel", FirebaseRepo.todayDate());
            m.put("updatedAt", FirebaseRepo.nowIso());
            FirebaseRepo.db().collection("market_prices").add(m).addOnSuccessListener(x -> { UiKit.toast(getContext(), "تم النشر!"); renderCurrentTab(); });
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
            if (etTitle.getText().toString().trim().isEmpty()) return;
            Map<String, Object> m = new HashMap<>();
            m.put("title", etTitle.getText().toString().trim());
            m.put("certNo", etCert.getText().toString().trim());
            m.put("protein", etProt.getText().toString().trim());
            m.put("moisture", etMoist.getText().toString().trim());
            m.put("energy", etEnergy.getText().toString().trim());
            m.put("aflatoxin", etAfla.getText().toString().trim());
            m.put("createdAt", FirebaseRepo.nowIso());
            FirebaseRepo.db().collection("quality_certs").add(m).addOnSuccessListener(x -> { UiKit.toast(getContext(), "تم نشر الشهادة!"); renderCurrentTab(); });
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
        tvTitle.setTextColor(android.graphics.Color.parseColor("#14422C"));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tvTitle.setLayoutParams(tp);

        android.widget.TextView btnRef = new android.widget.TextView(ctx);
        btnRef.setText("تحديث ↻");
        btnRef.setTextSize(13);
        btnRef.setTypeface(null, android.graphics.Typeface.BOLD);
        btnRef.setTextColor(android.graphics.Color.parseColor("#14422C"));
        btnRef.setPadding(chatDp(ctx, 12), chatDp(ctx, 6), chatDp(ctx, 12), chatDp(ctx, 6));
        btnRef.setBackground(chatBoxBg(ctx, android.graphics.Color.WHITE, android.graphics.Color.parseColor("#C99A2E"), 18, 1));
        btnRef.setOnClickListener(v -> renderAdminChatInbox(container));

        header.addView(tvTitle);
        header.addView(btnRef);
        container.addView(header);

        android.widget.TextView tvLoad = new android.widget.TextView(ctx);
        tvLoad.setText("جاري تحميل المحادثات...");
        tvLoad.setTextColor(android.graphics.Color.parseColor("#74877D"));
        tvLoad.setPadding(chatDp(ctx, 8), chatDp(ctx, 12), chatDp(ctx, 8), chatDp(ctx, 12));
        container.addView(tvLoad);

        FirebaseRepo.db().collection("chat_threads").limit(50).get()
            .addOnSuccessListener(snap -> {
                if (!isAdded()) return;
                container.removeView(tvLoad);
                if (snap.isEmpty()) {
                    container.addView(UiKit.subtext(requireContext(), "لا توجد محادثات عملاء حالياً."));
                    return;
                }
                java.util.List<DocumentSnapshot> docs = new java.util.ArrayList<>(snap.getDocuments());
                java.util.Collections.sort(docs, (a, b) -> {
                    String ta = FirebaseRepo.str(a.get("updatedAt"), "");
                    String tb = FirebaseRepo.str(b.get("updatedAt"), "");
                    return tb.compareTo(ta);
                });

                android.content.Context c2 = requireContext();
                for (DocumentSnapshot d : docs) {
                    String email = FirebaseRepo.str(d.get("userEmail"), d.getId());
                    String phone = FirebaseRepo.str(d.get("userPhone"), "");
                    String lastMsg = FirebaseRepo.str(d.get("lastMsg"), "");
                    String lastSender = FirebaseRepo.str(d.get("lastSender"), "");
                    String dateLabel = FirebaseRepo.str(d.get("lastDateLabel"), "");
                    boolean unread = Boolean.TRUE.equals(d.get("unreadAdmin"));

                    LinearLayout rowCard = new LinearLayout(c2);
                    rowCard.setOrientation(LinearLayout.VERTICAL);
                    rowCard.setPadding(chatDp(c2, 14), chatDp(c2, 12), chatDp(c2, 14), chatDp(c2, 12));
                    rowCard.setBackground(chatBoxBg(
                        c2,
                        android.graphics.Color.WHITE,
                        android.graphics.Color.parseColor(unread ? "#C99A2E" : "#D5E0D9"),
                        14,
                        unread ? 2 : 1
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
                    tvUser.setTextColor(android.graphics.Color.parseColor("#122018"));
                    tvUser.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    topLine.addView(tvUser);

                    if (unread) {
                        android.widget.TextView badge = new android.widget.TextView(c2);
                        badge.setText("جديد");
                        badge.setTextSize(11);
                        badge.setTypeface(null, android.graphics.Typeface.BOLD);
                        badge.setTextColor(android.graphics.Color.WHITE);
                        badge.setPadding(chatDp(c2, 8), chatDp(c2, 3), chatDp(c2, 8), chatDp(c2, 3));
                        badge.setBackground(chatBoxBg(c2, android.graphics.Color.parseColor("#16A34A"), 0, 12, 0));
                        topLine.addView(badge);
                    } else if (!dateLabel.isEmpty()) {
                        android.widget.TextView tvTime = new android.widget.TextView(c2);
                        tvTime.setText(dateLabel);
                        tvTime.setTextSize(11);
                        tvTime.setTextColor(android.graphics.Color.parseColor("#74877D"));
                        topLine.addView(tvTime);
                    }
                    rowCard.addView(topLine);

                    android.widget.TextView tvPreview = new android.widget.TextView(c2);
                    String prefix = "admin".equalsIgnoreCase(lastSender) ? "الإدارة: " : "العميل: ";
                    tvPreview.setText(lastMsg.isEmpty() ? "اضغط لفتح المحادثة" : (prefix + lastMsg));
                    tvPreview.setTextSize(13);
                    tvPreview.setMaxLines(2);
                    tvPreview.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    tvPreview.setTextColor(android.graphics.Color.parseColor("#4A5D53"));
                    tvPreview.setPadding(0, chatDp(c2, 6), 0, chatDp(c2, 4));
                    rowCard.addView(tvPreview);

                    android.widget.TextView tvOpen = new android.widget.TextView(c2);
                    tvOpen.setText("فتح المحادثة والرد ←");
                    tvOpen.setTextSize(12);
                    tvOpen.setTypeface(null, android.graphics.Typeface.BOLD);
                    tvOpen.setTextColor(android.graphics.Color.parseColor("#14422C"));
                    rowCard.addView(tvOpen);

                    rowCard.setOnClickListener(v -> openAdminChatThread(container, email, phone));
                    container.addView(rowCard);
                }
            })
            .addOnFailureListener(err -> {
                if (!isAdded()) return;
                tvLoad.setText("تعذر تحميل المحادثات: " + err.getMessage());
            });
    }

    private void openAdminChatThread(LinearLayout container, String email, String phone) {
        if (!isAdded()) return;
        android.content.Context ctx = requireContext();
        container.removeAllViews();

        // Mark as read silently
        Map<String, Object> readMap = new HashMap<>();
        readMap.put("unreadAdmin", false);
        FirebaseRepo.db().collection("chat_threads").document(email).set(readMap, SetOptions.merge());

        // Top Conversation Header (Royal Emerald)
        LinearLayout topBar = new LinearLayout(ctx);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        topBar.setPadding(chatDp(ctx, 12), chatDp(ctx, 10), chatDp(ctx, 12), chatDp(ctx, 10));
        topBar.setBackground(chatBoxBg(ctx, android.graphics.Color.parseColor("#14422C"), android.graphics.Color.parseColor("#C99A2E"), 14, 1));
        LinearLayout.LayoutParams topLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        topLp.setMargins(0, 0, 0, chatDp(ctx, 10));
        topBar.setLayoutParams(topLp);

        android.widget.TextView btnBack = new android.widget.TextView(ctx);
        btnBack.setText("→ رجوع");
        btnBack.setTextSize(13);
        btnBack.setTypeface(null, android.graphics.Typeface.BOLD);
        btnBack.setTextColor(android.graphics.Color.parseColor("#F2D26B"));
        btnBack.setPadding(chatDp(ctx, 10), chatDp(ctx, 6), chatDp(ctx, 10), chatDp(ctx, 6));
        btnBack.setBackground(chatBoxBg(ctx, android.graphics.Color.parseColor("#0C291B"), android.graphics.Color.parseColor("#C99A2E"), 10, 1));
        btnBack.setOnClickListener(v -> renderAdminChatInbox(container));

        android.widget.TextView tvPeer = new android.widget.TextView(ctx);
        tvPeer.setText(phone.isEmpty() ? email : (email + "\n\u200E" + phone + "\u200E"));
        tvPeer.setTextSize(13);
        tvPeer.setTypeface(null, android.graphics.Typeface.BOLD);
        tvPeer.setTextColor(android.graphics.Color.WHITE);
        tvPeer.setPadding(chatDp(ctx, 10), 0, chatDp(ctx, 10), 0);
        tvPeer.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        android.widget.TextView btnReload = new android.widget.TextView(ctx);
        btnReload.setText("↻");
        btnReload.setTextSize(16);
        btnReload.setTypeface(null, android.graphics.Typeface.BOLD);
        btnReload.setTextColor(android.graphics.Color.parseColor("#F2D26B"));
        btnReload.setPadding(chatDp(ctx, 10), chatDp(ctx, 4), chatDp(ctx, 10), chatDp(ctx, 4));
        btnReload.setOnClickListener(v -> openAdminChatThread(container, email, phone));

        topBar.addView(btnBack);
        topBar.addView(tvPeer);
        topBar.addView(btnReload);
        container.addView(topBar);

        android.widget.ScrollView chatScroll = new android.widget.ScrollView(ctx);
        chatScroll.setFillViewport(true);
        chatScroll.setBackground(chatBoxBg(ctx, android.graphics.Color.parseColor("#EBF1ED"), android.graphics.Color.parseColor("#D5E0D9"), 14, 1));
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
        tvLoading.setTextColor(android.graphics.Color.parseColor("#74877D"));
        tvLoading.setGravity(android.view.Gravity.CENTER);
        msgsBox.addView(tvLoading);

        // Horizontal Reply Composer Bar
        LinearLayout composer = new LinearLayout(ctx);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        composer.setGravity(android.view.Gravity.CENTER_VERTICAL);
        composer.setPadding(chatDp(ctx, 8), chatDp(ctx, 8), chatDp(ctx, 8), chatDp(ctx, 8));
        composer.setBackground(chatBoxBg(ctx, android.graphics.Color.WHITE, android.graphics.Color.parseColor("#C99A2E"), 14, 1));

        EditText etReply = new EditText(ctx);
        etReply.setHint("اكتب رد الإدارة للعميل...");
        etReply.setTextColor(android.graphics.Color.parseColor("#122018"));
        etReply.setHintTextColor(android.graphics.Color.parseColor("#74877D"));
        etReply.setTextSize(14);
        etReply.setBackground(null);
        etReply.setPadding(chatDp(ctx, 8), chatDp(ctx, 6), chatDp(ctx, 8), chatDp(ctx, 6));
        etReply.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button bSend = new Button(ctx);
        bSend.setText("إرسال");
        bSend.setAllCaps(false);
        bSend.setTextSize(13);
        bSend.setTypeface(null, android.graphics.Typeface.BOLD);
        bSend.setTextColor(android.graphics.Color.parseColor("#122018"));
        bSend.setBackground(chatBoxBg(ctx, android.graphics.Color.parseColor("#D4AF37"), android.graphics.Color.parseColor("#946E18"), 12, 1));
        bSend.setPadding(chatDp(ctx, 16), chatDp(ctx, 8), chatDp(ctx, 16), chatDp(ctx, 8));
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, chatDp(ctx, 42));
        sendLp.setMarginStart(chatDp(ctx, 8));
        bSend.setLayoutParams(sendLp);

        composer.addView(etReply);
        composer.addView(bSend);
        container.addView(composer);

        // Load Messages for this Client
        FirebaseRepo.db().collection("chats").whereEqualTo("userEmail", email).limit(100).get()
            .addOnSuccessListener(snap -> {
                if (!isAdded()) return;
                msgsBox.removeAllViews();
                if (snap.isEmpty()) {
                    android.widget.TextView empty = new android.widget.TextView(requireContext());
                    empty.setText("لا توجد رسائل بعد. اكتب أول رد من الأسفل.");
                    empty.setTextColor(android.graphics.Color.parseColor("#74877D"));
                    empty.setGravity(android.view.Gravity.CENTER);
                    msgsBox.addView(empty);
                    return;
                }
                java.util.List<DocumentSnapshot> list = new java.util.ArrayList<>(snap.getDocuments());
                java.util.Collections.sort(list, (a, b) -> {
                    String ta = FirebaseRepo.str(a.get("createdAt"), FirebaseRepo.str(a.get("timestamp"), ""));
                    String tb = FirebaseRepo.str(b.get("createdAt"), FirebaseRepo.str(b.get("timestamp"), ""));
                    return ta.compareTo(tb);
                });

                android.content.Context c2 = requireContext();
                final int[] lim = {12};
                final Runnable[] draw = new Runnable[1];
                draw[0] = () -> {
                    msgsBox.removeAllViews();
                    int st = Math.max(0, list.size() - lim[0]);
                    if (st > 0) {
                        android.widget.TextView bo = new android.widget.TextView(c2);
                        bo.setText("↑ عرض الرسائل الأقدم (" + st + ")");
                        bo.setTextSize(12); bo.setTypeface(null, android.graphics.Typeface.BOLD);
                        bo.setTextColor(android.graphics.Color.parseColor("#14422C"));
                        bo.setPadding(chatDp(c2, 12), chatDp(c2, 6), chatDp(c2, 12), chatDp(c2, 6));
                        bo.setBackground(chatBoxBg(c2, android.graphics.Color.WHITE, android.graphics.Color.parseColor("#C99A2E"), 14, 1));
                        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                        olp.gravity = android.view.Gravity.CENTER_HORIZONTAL; olp.bottomMargin = chatDp(c2, 8);
                        bo.setLayoutParams(olp);
                        bo.setOnClickListener(v -> { lim[0] += 15; draw[0].run(); });
                        msgsBox.addView(bo);
                    }
                    for (int i = st; i < list.size(); i++) {
                        DocumentSnapshot m = list.get(i);
                    String sender = FirebaseRepo.str(m.get("sender"), "client");
                    String body = FirebaseRepo.str(m.get("message"), "");
                    String dt = FirebaseRepo.str(m.get("date"), "");
                    boolean isAdmin = "admin".equalsIgnoreCase(sender);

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
                        android.graphics.Color.parseColor(isAdmin ? "#14422C" : "#FFFFFF"),
                        android.graphics.Color.parseColor(isAdmin ? "#14422C" : "#D5E0D9"),
                        14,
                        isAdmin ? 0 : 1
                    ));

                    android.widget.TextView tvWho = new android.widget.TextView(c2);
                    tvWho.setText(isAdmin ? "الإدارة" : "العميل");
                    tvWho.setTextSize(10);
                    tvWho.setTypeface(null, android.graphics.Typeface.BOLD);
                    tvWho.setTextColor(android.graphics.Color.parseColor(isAdmin ? "#F2D26B" : "#14422C"));
                    bubble.addView(tvWho);

                    android.widget.TextView tvMsg = new android.widget.TextView(c2);
                    tvMsg.setText(body);
                    tvMsg.setTextSize(14);
                    tvMsg.setTextIsSelectable(true);
                    tvMsg.setTextColor(android.graphics.Color.parseColor(isAdmin ? "#FFFFFF" : "#122018"));
                    tvMsg.setPadding(0, chatDp(c2, 2), 0, chatDp(c2, 2));
                    bubble.addView(tvMsg);

                    if (!dt.isEmpty()) {
                        android.widget.TextView tvDt = new android.widget.TextView(c2);
                        tvDt.setText(dt);
                        tvDt.setTextSize(10);
                        tvDt.setTextColor(android.graphics.Color.parseColor(isAdmin ? "#C8DDD1" : "#74877D"));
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
                    if (lim[0] == 12) chatScroll.post(() -> chatScroll.fullScroll(android.view.View.FOCUS_DOWN));
                };
                draw[0].run();
            })
            .addOnFailureListener(err -> {
                if (!isAdded()) return;
                tvLoading.setText("تعذر تحميل الرسائل: " + err.getMessage());
            });

        // Send Reply Handler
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

            FirebaseRepo.db().collection("chats").add(msg).addOnSuccessListener(ref -> {
                FirebaseRepo.db().collection("chat_threads").document(email).set(th, SetOptions.merge())
                    .addOnSuccessListener(x -> {
                        if (!isAdded()) return;
                        android.content.Context c2 = requireContext();
                        bSend.setEnabled(true);
                        etReply.setText("");
                        if (msgsBox.getChildCount() == 1 && msgsBox.getChildAt(0) instanceof android.widget.TextView) msgsBox.removeAllViews();
                        LinearLayout row = new LinearLayout(c2);
                        row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(android.view.Gravity.START);
                        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                        rlp.bottomMargin = chatDp(c2, 8); row.setLayoutParams(rlp);
                        LinearLayout b = new LinearLayout(c2);
                        b.setOrientation(LinearLayout.VERTICAL); b.setPadding(chatDp(c2, 12), chatDp(c2, 8), chatDp(c2, 12), chatDp(c2, 8));
                        b.setBackground(chatBoxBg(c2, android.graphics.Color.parseColor("#14422C"), android.graphics.Color.parseColor("#14422C"), 14, 0));
                        android.widget.TextView w = new android.widget.TextView(c2);
                        w.setText("الإدارة"); w.setTextSize(10); w.setTypeface(null, android.graphics.Typeface.BOLD); w.setTextColor(android.graphics.Color.parseColor("#F2D26B")); b.addView(w);
                        android.widget.TextView m = new android.widget.TextView(c2);
                        m.setText(txt); m.setTextSize(14); m.setTextIsSelectable(true); m.setTextColor(android.graphics.Color.WHITE); m.setPadding(0, chatDp(c2, 2), 0, chatDp(c2, 2)); b.addView(m);
                        android.widget.TextView d = new android.widget.TextView(c2);
                        d.setText(tStr); d.setTextSize(10); d.setTextColor(android.graphics.Color.parseColor("#C8DDD1")); b.addView(d);
                        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                        blp.setMarginEnd(chatDp(c2, 42)); b.setLayoutParams(blp);
                        row.addView(b); msgsBox.addView(row);
                        chatScroll.post(() -> chatScroll.fullScroll(android.view.View.FOCUS_DOWN));
                        UiKit.toast(getContext(), "تم إرسال الرد");
                    })
                    .addOnFailureListener(err -> {
                        if (isAdded()) { bSend.setEnabled(true); UiKit.toast(getContext(), "خطأ في التحديث"); }
                    });
            }).addOnFailureListener(err -> {
                if (isAdded()) { bSend.setEnabled(true); UiKit.toast(getContext(), "فشل إرسال الرد"); }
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
            if (etPlate.getText().toString().trim().isEmpty()) return;
            Map<String, Object> m = new HashMap<>();
            m.put("plate", etPlate.getText().toString().trim());
            m.put("model", etModel.getText().toString().trim());
            m.put("driver", etDriver.getText().toString().trim());
            m.put("lat", 30.0444); m.put("lng", 31.2357);
            FirebaseRepo.db().collection("vehicles").add(m).addOnSuccessListener(x -> { UiKit.toast(getContext(), "تم تسجيل السيارة!"); renderCurrentTab(); });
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
                    bDel.setOnClickListener(x -> FirebaseRepo.db().collection("vehicles").document(v.id).delete().addOnSuccessListener(z -> renderCurrentTab()));
                    c.addView(bDel);
                    listBox.addView(c);
                }
            }
            @Override public void onError(String e) {}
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
            if (etTitle.getText().toString().trim().isEmpty()) return;
            Map<String, Object> m = new HashMap<>();
            m.put("title", etTitle.getText().toString().trim());
            m.put("body", etBody.getText().toString().trim());
            m.put("date", FirebaseRepo.todayDate());
            m.put("read", false);
            FirebaseRepo.db().collection("notifications").add(m).addOnSuccessListener(x -> {
                UiKit.toast(getContext(), "تم إرسال الإشعار بنجاح!");
                etTitle.setText(""); etBody.setText("");
            });
        });
    }

    // 11. Users & Roles Management (Admin Only)
    private void renderUsersAdmin() {
        LinearLayout listBox = new LinearLayout(requireContext());
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        String[] roles = {"customer", "driver", "employee", "accountant", "assistant_manager", "admin"};
        FirebaseRepo.db().collection("users").limit(150).get().addOnSuccessListener(snap -> {
            if (!isAdded()) return;
            for (DocumentSnapshot d : snap.getDocuments()) {
                String email = d.getId();
                String name = FirebaseRepo.str(d.get("name"), "مستخدم");
                String role = FirebaseRepo.str(d.get("role"), FirebaseRepo.str(d.get("rol"), "customer"));
                LinearLayout c = UiKit.card(requireContext());
                c.addView(UiKit.label(requireContext(), name + " • " + email));
                c.addView(UiKit.subtext(requireContext(), "الرتبة الحالية: " + role));
                Spinner spRole = UiKit.spinner(requireContext(), roles);
                for (int i = 0; i < roles.length; i++) if (roles[i].equals(role)) spRole.setSelection(i);
                c.addView(spRole);
                Button bUp = UiKit.emeraldButton(requireContext(), "تحديث الرتبة");
                bUp.setOnClickListener(v -> {
                    String nr = spRole.getSelectedItem().toString();
                    Map<String, Object> up = new HashMap<>();
                    up.put("role", nr); up.put("rol", nr); up.put("col", nr);
                    FirebaseRepo.db().collection("users").document(email).set(up, SetOptions.merge())
                            .addOnSuccessListener(x -> { UiKit.toast(getContext(), "تم تحديث الرتبة!"); renderCurrentTab(); });
                });
                c.addView(bUp);
                listBox.addView(c);
            }
        });
    }
}
