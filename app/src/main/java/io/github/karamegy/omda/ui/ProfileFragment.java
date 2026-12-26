package io.github.karamegy.omda.ui;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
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

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.karamegy.omda.R;
import io.github.karamegy.omda.data.FirebaseRepo;
import io.github.karamegy.omda.data.FirebaseStorageHelper;
import io.github.karamegy.omda.data.LocalCache;
import io.github.karamegy.omda.data.Models;
import io.github.karamegy.omda.util.I18n;
import io.github.karamegy.omda.util.QrPdfHelper;

public class ProfileFragment extends Fragment {
    private SwipeRefreshLayout swipe;
    private LinearLayout root;
    private List<Models.Order> userOrders = new ArrayList<>();
    private List<Models.CreditPayment> userPayments = new ArrayList<>();
    private List<Models.RfqOrder> userRfqs = new ArrayList<>();
    private List<Models.ChatMessage> chatMessages = new ArrayList<>();

    private Uri pendingCreditReceiptUri = null;
    private TextView tvCreditReceiptStatus = null;
    private ActivityResultLauncher<String> pickCreditReceipt;
    private ActivityResultLauncher<String> requestLocationPerm;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pickCreditReceipt = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null) {
                pendingCreditReceiptUri = uri;
                if (tvCreditReceiptStatus != null) tvCreditReceiptStatus.setText("✓ تم اختيار صورة الإيصال");
            }
        });
        requestLocationPerm = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (granted) captureAndSaveGps();
            else UiKit.toast(getContext(), "يرجى تفعيل إذن الموقع (GPS)");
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
        swipe.setOnRefreshListener(this::loadAll);
        loadAll();
    }

    private void loadAll() {
        String email = FirebaseRepo.currentEmail();
        if (email.isEmpty()) return;
        swipe.setRefreshing(true);

        FirebaseRepo.fetchOrders(email, new FirebaseRepo.DataCallback<List<Models.Order>>() {
            @Override public void onSuccess(List<Models.Order> data) {
                userOrders = data;
                loadSecondary(email);
            }
            @Override public void onError(String error) {
                if (isAdded()) { swipe.setRefreshing(false); render(); }
            }
        });
    }

    private void loadSecondary(String email) {
        FirebaseRepo.fetchCreditPayments(email, new FirebaseRepo.DataCallback<List<Models.CreditPayment>>() {
            @Override public void onSuccess(List<Models.CreditPayment> p) {
                userPayments = p;
                FirebaseRepo.fetchRfqOrders(email, new FirebaseRepo.DataCallback<List<Models.RfqOrder>>() {
                    @Override public void onSuccess(List<Models.RfqOrder> r) {
                        userRfqs = r;
                        loadUserChat(email);
                    }
                    @Override public void onError(String e) { loadUserChat(email); }
                });
            }
            @Override public void onError(String e) { loadUserChat(email); }
        });
    }

    private void loadUserChat(String email) {
        FirebaseRepo.db().collection("chats").whereEqualTo("userEmail", email).limit(50).get()
                .addOnSuccessListener(snap -> {
                    chatMessages.clear();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        Models.ChatMessage cm = new Models.ChatMessage();
                        cm.id = d.getId();
                        cm.userEmail = email;
                        cm.sender = FirebaseRepo.str(d.get("sender"), "client");
                        cm.message = FirebaseRepo.str(d.get("message"), "");
                        cm.date = FirebaseRepo.str(d.get("date"), "");
                        cm.createdAt = FirebaseRepo.str(d.get("createdAt"), FirebaseRepo.str(d.get("timestamp"), ""));
                        chatMessages.add(cm);
                    }
                    Collections.sort(chatMessages, (a, b) -> a.createdAt.compareTo(b.createdAt));
                    if (isAdded()) { swipe.setRefreshing(false); render(); }
                })
                .addOnFailureListener(e -> { if (isAdded()) { swipe.setRefreshing(false); render(); } });
    }

    private void render() {
        root.removeAllViews();
        String email = FirebaseRepo.currentEmail();

        // 1. Account Card + Credit Summary
        LinearLayout infoCard = UiKit.heroCard(requireContext());
        infoCard.addView(UiKit.heading(requireContext(), I18n.t("حسابي الشخصي وتتبع الشحنات", "My Account & Tracking")));
        infoCard.addView(UiKit.subtext(requireContext(),
                I18n.t("البريد: ", "Email: ") + email
                        + "\n" + I18n.t("الهاتف: ", "Phone: ") + (FirebaseRepo.currentPhone.isEmpty() ? "-" : FirebaseRepo.currentPhone)
                        + " | " + I18n.t("الرتبة: ", "Role: ") + FirebaseRepo.currentRole));

        double creditDebit = 0;
        for (Models.Order o : userOrders) {
            if (o.isCreditOrder()) creditDebit += o.total;
        }
        double creditPaid = 0;
        for (Models.CreditPayment cp : userPayments) creditPaid += cp.amount;
        double remaining = Math.max(0, creditDebit - creditPaid);

        if (creditDebit > 0 || creditPaid > 0) {
            infoCard.addView(UiKit.divider(requireContext()));
            infoCard.addView(UiKit.label(requireContext(), String.format(Locale.US,
                    "كشف الآجل • إجمالي: %,.0f | مسدد: %,.0f | المتبقي: %,.0f ج.م", creditDebit, creditPaid, remaining)));
            Button btnPayCredit = UiKit.goldButton(requireContext(), I18n.t("سداد دفعة من الآجل (إنستا باي / كاش)", "Pay Credit Balance (InstaPay / Cash)"));
            btnPayCredit.setOnClickListener(v -> openCreditRepaymentDialog(remaining));
            infoCard.addView(btnPayCredit);
        }

        // Feed Depletion Smart Alert from last order
        if (!userOrders.isEmpty()) {
            Models.Order latest = userOrders.get(0);
            int bags = latest.items != null ? latest.items.size() : 1;
            Button btnQuickReorder = UiKit.emeraldButton(requireContext(),
                    I18n.t("إعادة طلب آخر دفعة فوراً (" + bags + " وحدة)", "Quick Reorder Last Batch (" + bags + " items)"));
            btnQuickReorder.setOnClickListener(v -> reorderOrder(latest));
            infoCard.addView(btnQuickReorder);
        }
        root.addView(infoCard);

        // 2. Shipment Tracker by Invoice #
        LinearLayout trackCard = UiKit.card(requireContext());
        trackCard.addView(UiKit.heading(requireContext(), I18n.t("تتبع شحنتك برقم الفاتورة", "Track Shipment by Invoice #")));
        EditText etTrack = UiKit.textInput(requireContext(), I18n.t("أدخل رقم الفاتورة", "Enter invoice #"));
        Button btnTrack = UiKit.goldButton(requireContext(), I18n.t("تتبع الشحنة", "Track Shipment"));
        LinearLayout trackRes = new LinearLayout(requireContext());
        trackRes.setOrientation(LinearLayout.VERTICAL);
        trackCard.addView(etTrack); trackCard.addView(btnTrack); trackCard.addView(trackRes);
        root.addView(trackCard);

        btnTrack.setOnClickListener(v -> {
            String q = etTrack.getText().toString().trim().replace("#", "").toLowerCase(Locale.ROOT);
            if (q.isEmpty()) return;
            trackRes.removeAllViews();
            for (Models.Order o : userOrders) {
                if (o.id.toLowerCase(Locale.ROOT).startsWith(q)) {
                    trackRes.addView(UiKit.label(requireContext(), "فاتورة #" + o.id.substring(0, Math.min(6, o.id.length())) + " • " + o.status));
                    trackRes.addView(UiKit.badge(requireContext(), o.paymentBadgeText(), paymentBadgeColor(o), 0xFFFFFFFF));
                    if (o.isRejectedPayment() && !o.rejectionReason.isEmpty()) {
                        trackRes.addView(UiKit.subtext(requireContext(), "سبب الرفض: " + o.rejectionReason));
                    }
                    trackRes.addView(UiKit.subtext(requireContext(), "سيارة التوصيل: " + o.assignedVehicle + " | الإجمالي: " + String.format(Locale.US, "%,.0f ج.م", o.total)));
                    Button bInv = UiKit.emeraldButton(requireContext(), I18n.t("فتح ومشاركة الفاتورة (QR + PDF)", "Open Invoice (QR + PDF)"));
                    bInv.setOnClickListener(x -> showInvoicePreviewDialog(o));
                    trackRes.addView(bInv);
                    return;
                }
            }
            trackRes.addView(UiKit.subtext(requireContext(), I18n.t("لم يتم العثور على شحنة بهذا الرقم.", "Shipment not found.")));
        });

        // 3. Past Invoices + Reorder + Quality Rating
        LinearLayout invCard = UiKit.card(requireContext());
        invCard.addView(UiKit.heading(requireContext(), I18n.t("فواتيري وطلباتي السابقة (" + userOrders.size() + ")", "My Past Invoices")));
        if (userOrders.isEmpty() && userRfqs.isEmpty()) {
            invCard.addView(UiKit.subtext(requireContext(), I18n.t("لا توجد فواتير أو طلبات تصدير سابقة.", "No past orders yet.")));
        }
        for (Models.Order o : userOrders) {
            LinearLayout item = UiKit.card(requireContext());
            String sid = o.id.length() > 6 ? o.id.substring(0, 6) : o.id;
            item.addView(UiKit.label(requireContext(), "#" + sid + " • " + String.format(Locale.US, "%,.0f %s", o.total, I18n.t("ج.م", "EGP"))));
            item.addView(UiKit.subtext(requireContext(), o.status + " | " + o.paymentType + " | سيارة: " + o.assignedVehicle));
            item.addView(UiKit.badge(requireContext(), o.paymentBadgeText(), paymentBadgeColor(o), 0xFFFFFFFF));
            if (o.isRejectedPayment() && !o.rejectionReason.isEmpty()) {
                item.addView(UiKit.subtext(requireContext(), "سبب الرفض: " + o.rejectionReason));
            }
            LinearLayout btns = UiKit.row(requireContext());
            Button bPrev = UiKit.coloredButton(requireContext(), I18n.t("الفاتورة QR", "Invoice"), 0xFF173627, 0xFFD4AF37);
            Button bRe = UiKit.coloredButton(requireContext(), I18n.t("إعادة طلب", "Reorder"), 0xFFD4AF37, 0xFF000000);
            bPrev.setOnClickListener(v -> showInvoicePreviewDialog(o));
            bRe.setOnClickListener(v -> reorderOrder(o));
            btns.addView(bPrev);
            btns.addView(bRe);
            if (o.status != null && o.status.contains("تم التسليم")) {
                Button bRate = UiKit.coloredButton(requireContext(), "★ تقييم", 0xFF15803D, 0xFFFFFFFF);
                bRate.setOnClickListener(v -> openOrderRatingDialog(o.id));
                btns.addView(bRate);
            }
            item.addView(btns);
            invCard.addView(item);
        }
        for (Models.RfqOrder r : userRfqs) {
            LinearLayout rc = UiKit.card(requireContext());
            rc.addView(UiKit.badge(requireContext(), "SAMPLE".equals(r.incoterm) ? "عينة فحص" : "تصدير B2B", 0xFF173627, 0xFFD4AF37));
            rc.addView(UiKit.label(requireContext(), r.productTitle + " (" + r.quantity + ")"));
            rc.addView(UiKit.subtext(requireContext(), r.destination + " • " + r.status));
            invCard.addView(rc);
        }
        root.addView(invCard);

        // 4. Delivery GPS Location Card
        LinearLayout locCard = UiKit.card(requireContext());
        locCard.addView(UiKit.heading(requireContext(), I18n.t("موقع التوصيل الخاص بك (GPS)", "My Delivery Location (GPS)")));
        locCard.addView(UiKit.subtext(requireContext(), String.format(Locale.US, "الإحداثيات المحفوظة: (%.4f, %.4f)",
                LocalCache.getSavedLat(requireContext()), LocalCache.getSavedLng(requireContext()))));
        Button btnGps = UiKit.goldButton(requireContext(), I18n.t("تحديث وحفظ موقعي الحالي تلقائياً (GPS)", "Detect & Save My GPS Location"));
        btnGps.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                captureAndSaveGps();
            } else {
                requestLocationPerm.launch(Manifest.permission.ACCESS_FINE_LOCATION);
            }
        });
        locCard.addView(btnGps);
        root.addView(locCard);

        // 5. FCR Calculator Card
        LinearLayout fcrCard = UiKit.card(requireContext());
        fcrCard.addView(UiKit.heading(requireContext(), I18n.t("حاسبة معامل التحويل الغذائي (FCR)", "Feed Conversion Ratio (FCR) Calculator")));
        Spinner spSpecies = UiKit.spinner(requireContext(), new String[]{"دواجن تسمين (قياسي 1.55)", "أسماك بلطي (قياسي 1.35)", "تسمين عجول (قياسي 6.20)", "أغنام وماعز (قياسي 4.80)"});
        double[] targets = {1.55, 1.35, 6.20, 4.80};
        EditText etFeedKg = UiKit.numberInput(requireContext(), I18n.t("إجمالي العلف المستهلك (كجم)", "Total Feed Consumed (kg)"));
        EditText etGainKg = UiKit.numberInput(requireContext(), I18n.t("إجمالي الوزن الحي الناتج (كجم)", "Total Live Weight Gain (kg)"));
        Button btnFcr = UiKit.emeraldButton(requireContext(), I18n.t("احسب معامل التحويل (FCR)", "Calculate FCR"));
        TextView tvFcrRes = UiKit.label(requireContext(), "");
        fcrCard.addView(spSpecies); fcrCard.addView(etFeedKg); fcrCard.addView(etGainKg); fcrCard.addView(btnFcr); fcrCard.addView(tvFcrRes);
        root.addView(fcrCard);
        btnFcr.setOnClickListener(v -> {
            double feed = FirebaseRepo.num(etFeedKg.getText().toString(), 0);
            double gain = FirebaseRepo.num(etGainKg.getText().toString(), 0);
            if (feed <= 0 || gain <= 0) { UiKit.toast(getContext(), "أدخل القيم بشكل صحيح"); return; }
            double fcr = feed / gain;
            double tgt = targets[spSpecies.getSelectedItemPosition()];
            String verdict = fcr <= tgt ? "ممتاز! أعلى كفاءة تحويل" : (fcr <= tgt * 1.12 ? "جيد جداً ضمن المعدل الطبيعي" : "مرتفع — يُنصح بمراجعة التهوية والتغذية");
            tvFcrRes.setText(String.format(Locale.US, "معامل التحويل: %.2f (القياسي: %.2f)\n%s", fcr, tgt, verdict));
        });

        // 6. Live Support Chat with Management
        LinearLayout chatCard = UiKit.card(requireContext());
        chatCard.addView(UiKit.heading(requireContext(), I18n.t("المحادثة المباشرة مع إدارة المنصة", "Live Chat with Management")));
        if (chatMessages.isEmpty()) {
            chatCard.addView(UiKit.subtext(requireContext(), I18n.t("اكتب رسالتك هنا لبدء المحادثة مع الإدارة.", "Write a message to start chatting.")));
        } else {
            for (Models.ChatMessage cm : chatMessages) {
                boolean mine = "client".equals(cm.sender);
                LinearLayout bubble = UiKit.row(requireContext());
                TextView tv = UiKit.badge(requireContext(), (mine ? "أنت: " : "الإدارة: ") + cm.message + " (" + cm.date + ")",
                        mine ? 0xFF173627 : 0xFF1F2937, mine ? 0xFFD4AF37 : 0xFFFFFFFF);
                bubble.addView(tv);
                chatCard.addView(bubble);
            }

        }
        EditText etChat = UiKit.textInput(requireContext(), I18n.t("اكتب رسالتك للإدارة...", "Type your message..."));
        Button btnSendChat = UiKit.goldButton(requireContext(), I18n.t("إرسال الرسالة", "Send Message"));
        chatCard.addView(etChat);
        chatCard.addView(btnSendChat);
        root.addView(chatCard);

        btnSendChat.setOnClickListener(v -> {
            String msg = etChat.getText().toString().trim();
            if (msg.isEmpty()) return;
            btnSendChat.setEnabled(false);
            String nowIso = FirebaseRepo.nowIso();
            String tStr = FirebaseRepo.nowTime();
            Map<String, Object> cMap = new HashMap<>();
            cMap.put("userEmail", email);
            cMap.put("userPhone", FirebaseRepo.currentPhone);
            cMap.put("sender", "client");
            cMap.put("message", msg);
            cMap.put("timestamp", nowIso);
            cMap.put("createdAt", nowIso);
            cMap.put("date", tStr);

            Map<String, Object> thMap = new HashMap<>();
            thMap.put("userEmail", email);
            thMap.put("userPhone", FirebaseRepo.currentPhone);
            thMap.put("lastMsg", msg);
            thMap.put("lastSender", "client");
            thMap.put("lastDateLabel", tStr);
            thMap.put("updatedAt", nowIso);
            thMap.put("unreadAdmin", true);

            FirebaseRepo.db().collection("chats").add(cMap);
            FirebaseRepo.db().collection("chat_threads").document(email).set(thMap, SetOptions.merge())
                    .addOnSuccessListener(x -> loadAll());
        });
    }

    private int paymentBadgeColor(Models.Order order) {
        if (order.isVerifiedPaid()) return 0xFF15803D;
        if (order.isPendingReview()) return 0xFF7C3AED;
        if (order.isRejectedPayment()) return 0xFFDC2626;
        return 0xFFB45309;
    }

    private void captureAndSaveGps() {
        try {
            FusedLocationProviderClient client = LocationServices.getFusedLocationProviderClient(requireActivity());
            client.getLastLocation().addOnSuccessListener(loc -> {
                if (loc == null) {
                    UiKit.toast(getContext(), "تأكد من تشغيل GPS وحاول مجدداً");
                    return;
                }
                LocalCache.saveLocation(requireContext(), loc.getLatitude(), loc.getLongitude());
                Map<String, Object> u = new HashMap<>();
                u.put("lat", loc.getLatitude());
                u.put("lng", loc.getLongitude());
                u.put("locationUpdated", FirebaseRepo.nowIso());
                FirebaseRepo.db().collection("users").document(FirebaseRepo.currentEmail()).set(u, SetOptions.merge());
                UiKit.toast(getContext(), "تم حفظ موقع التوصيل بنجاح!");
                render();
            });
        } catch (SecurityException ignored) {}
    }

    private void reorderOrder(Models.Order o) {
        if (o.items == null || o.items.isEmpty()) return;
        for (Models.OrderItem it : o.items) {
            Models.Product p = new Models.Product();
            p.id = it.id; p.name = it.name; p.price = it.price;
            LocalCache.addToCart(requireContext(), p, 1);
        }
        if (getActivity() instanceof MainActivity) {
            MainActivity ma = (MainActivity) getActivity();
            ma.refreshCartBadge();
            ma.openCartSheet();
        }
    }

    private void showInvoicePreviewDialog(Models.Order o) {
        Bitmap bmpA4 = QrPdfHelper.renderInvoiceBitmap(o, false);
        ScrollView sv = new ScrollView(requireContext());
        sv.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.black_room_card));
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        int p = UiKit.dp(requireContext(), 12);
        box.setPadding(p, p, p, p);

        ImageView iv = new ImageView(requireContext());
        iv.setImageBitmap(bmpA4);
        iv.setAdjustViewBounds(true);
        box.addView(iv);

        Button bPng = UiKit.goldButton(requireContext(), "مشاركة / حفظ كصورة PNG (A4)");
        Button bPdfA4 = UiKit.emeraldButton(requireContext(), "مشاركة / حفظ ملف PDF (A4)");
        Button bPdfA5 = UiKit.emeraldButton(requireContext(), "مشاركة / حفظ ملف PDF (A5)");
        String fname = "Omda_Invoice_" + o.id.substring(0, Math.min(6, o.id.length()));
        bPng.setOnClickListener(v -> QrPdfHelper.shareBitmapAsPng(requireContext(), bmpA4, fname, "فاتورة مؤسسة الإخلاص"));
        bPdfA4.setOnClickListener(v -> QrPdfHelper.shareBitmapAsPdf(requireContext(), bmpA4, fname + "_A4", "فاتورة A4", false));
        bPdfA5.setOnClickListener(v -> QrPdfHelper.shareBitmapAsPdf(requireContext(), QrPdfHelper.renderInvoiceBitmap(o, true), fname + "_A5", "فاتورة A5", true));

        box.addView(bPng); box.addView(bPdfA4); box.addView(bPdfA5);
        sv.addView(box);
        new AlertDialog.Builder(requireContext()).setView(sv).setPositiveButton("إغلاق", null).show();
    }

    private void openOrderRatingDialog(String orderId) {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.black_room_card));
        int p = UiKit.dp(requireContext(), 16);
        box.setPadding(p, p, p, p);
        box.addView(UiKit.heading(requireContext(), "تقييم جودة العلف والتوصيل"));
        Spinner spStars = UiKit.spinner(requireContext(), new String[]{"5 نجوم (ممتاز)", "4 نجوم (جيد جداً)", "3 نجوم (جيد)", "2 نجمة", "1 نجمة"});
        EditText etNote = UiKit.textInput(requireContext(), "ملاحظاتك حول الجودة والسائق (اختياري)");
        Button btnSubmit = UiKit.goldButton(requireContext(), "إرسال التقييم");
        box.addView(spStars); box.addView(etNote); box.addView(btnSubmit);

        AlertDialog dlg = new AlertDialog.Builder(requireContext()).setView(box).create();
        btnSubmit.setOnClickListener(v -> {
            int stars = 5 - spStars.getSelectedItemPosition();
            Map<String, Object> r = new HashMap<>();
            r.put("orderId", orderId);
            r.put("userEmail", FirebaseRepo.currentEmail());
            r.put("stars", stars);
            r.put("note", etNote.getText().toString().trim());
            r.put("createdAt", FirebaseRepo.nowIso());
            FirebaseRepo.db().collection("order_ratings").add(r);
            FirebaseRepo.db().collection("orders").document(orderId).update("customerRating", stars);
            UiKit.toast(getContext(), "شكراً لك! تم تسجيل تقييمك بنجاح");
            dlg.dismiss();
        });
        dlg.show();
    }

    private void openCreditRepaymentDialog(double suggestedAmt) {
        pendingCreditReceiptUri = null;
        ScrollView sv = new ScrollView(requireContext());
        sv.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.black_room_card));
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        int p = UiKit.dp(requireContext(), 16);
        box.setPadding(p, p, p, p);

        Models.PaymentConfig cfg = FirebaseRepo.paymentConfig;
        box.addView(UiKit.heading(requireContext(), "سداد دفعة من حساب الآجل"));
        box.addView(UiKit.subtext(requireContext(), "InstaPay: " + cfg.instapayIpa + "\nمحافظ كاش: " + cfg.walletNumbers));
        Spinner spMethod = UiKit.spinner(requireContext(), new String[]{"تحويل إنستا باي (InstaPay)", "محفظة إلكترونية (كاش)"});
        EditText etAmt = UiKit.numberInput(requireContext(), "المبلغ المُحوّل (ج.م)");
        if (suggestedAmt > 0) etAmt.setText(String.valueOf((int) suggestedAmt));
        EditText etRef = UiKit.textInput(requireContext(), "رقم مرجع العملية");
        Button btnPick = UiKit.emeraldButton(requireContext(), "إرفاق صورة إشعار التحويل (ضغط وحفظ فوري)");
        tvCreditReceiptStatus = UiKit.subtext(requireContext(), "لم يتم اختيار صورة بعد");
        Button btnSend = UiKit.goldButton(requireContext(), "إرسال إشعار السداد للمحاسب");
        btnPick.setOnClickListener(v -> pickCreditReceipt.launch("image/*"));

        box.addView(spMethod); box.addView(etAmt); box.addView(etRef);
        box.addView(btnPick); box.addView(tvCreditReceiptStatus); box.addView(btnSend);
        sv.addView(box);

        AlertDialog dlg = new AlertDialog.Builder(requireContext()).setView(sv).create();
        btnSend.setOnClickListener(v -> {
            double amt = FirebaseRepo.num(etAmt.getText().toString(), 0);
            String ref = etRef.getText().toString().trim();
            if (amt <= 0 || (ref.isEmpty() && pendingCreditReceiptUri == null)) {
                UiKit.toast(getContext(), "أدخل المبلغ ورقم المرجع أو صورة الإيصال");
                return;
            }
            btnSend.setEnabled(false);
            String methodKey = spMethod.getSelectedItemPosition() == 0 ? "instapay" : "wallet";
            String methodLbl = spMethod.getSelectedItem().toString();

            if (pendingCreditReceiptUri != null) {
                btnSend.setText("جاري ضغط ورفع الإيصال...");
                FirebaseStorageHelper.uploadCompressedImage(requireContext(), pendingCreditReceiptUri, "receipts", new FirebaseStorageHelper.UploadCallback() {
                    @Override public void onProgress(int percent) { btnSend.setText("رفع (" + percent + "%)..."); }
                    @Override public void onSuccess(String url) { submitCreditTransfer(amt, ref, url, methodKey, methodLbl, dlg); }
                    @Override public void onError(String message) { btnSend.setEnabled(true); UiKit.toast(getContext(), message); }
                });
            } else {
                submitCreditTransfer(amt, ref, "", methodKey, methodLbl, dlg);
            }
        });
        dlg.show();
    }

    private void submitCreditTransfer(double amt, String ref, String receiptUrl, String methodKey, String methodLbl, AlertDialog dlg) {
        Map<String, Object> m = new HashMap<>();
        m.put("purpose", "credit_repayment");
        m.put("orderId", "");
        m.put("clientEmail", FirebaseRepo.currentEmail());
        m.put("phone", FirebaseRepo.currentPhone);
        m.put("method", methodKey);
        m.put("methodLabel", methodLbl);
        m.put("amount", amt);
        m.put("transferRef", ref);
        m.put("receiptUrl", receiptUrl);
        m.put("status", "pending");
        m.put("date", FirebaseRepo.todayDate());
        m.put("createdAt", FirebaseRepo.nowIso());
        FirebaseRepo.db().collection("payment_transfers").add(m)
                .addOnSuccessListener(x -> {
                    dlg.dismiss();
                    UiKit.toast(getContext(), "تم إرسال إشعار السداد للمراجعة والخصم!");
                });
    }
}
