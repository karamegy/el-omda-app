package io.github.karamegy.omda.ui;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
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

public class CartBottomSheet extends BottomSheetDialogFragment {

    private LinearLayout root;
    private String activeCouponCode = "";
    private double activeCouponPercent = 0;
    private double activeCouponFixed = 0;
    private double activeCouponMin = 0;
    private Uri selectedReceiptUri = null;
    private TextView tvSelectedFile;
    private ActivityResultLauncher<String> pickImageLauncher;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pickImageLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null) {
                selectedReceiptUri = uri;
                if (tvSelectedFile != null) tvSelectedFile.setText(I18n.t("✓ تم اختيار صورة الإيصال (سيتم ضغطها وحفظها في Firestore)", "✓ Receipt selected"));
            }
        });
    }

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        ScrollView sv = new ScrollView(requireContext());
        sv.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.black_room_surface));
        root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(requireContext(), 16);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);
        render();
        return sv;
    }

    private void render() {
        root.removeAllViews();
        List<Models.CartItem> cart = LocalCache.getCart(requireContext());
        root.addView(UiKit.heading(requireContext(), I18n.t("سلة المشتريات", "Shopping Cart") + " (" + LocalCache.getTotalCartCount(requireContext()) + ")"));

        if (cart.isEmpty()) {
            root.addView(UiKit.subtext(requireContext(), I18n.t("سلة المشتريات فارغة حالياً.", "Your shopping cart is empty.")));
            return;
        }

        double subtotal = 0;
        double wholesaleSavings = 0;

        for (int i = 0; i < cart.size(); i++) {
            final int idx = i;
            Models.CartItem item = cart.get(i);
            double line = item.price * item.qty;
            subtotal += line;
            if (item.qty >= Math.max(1, item.wholesaleMinQty)) {
                double ws = (item.wholesalePrice > 0 && item.wholesalePrice < item.price)
                        ? item.wholesalePrice : Math.round(item.price * 0.97);
                wholesaleSavings += Math.max(0, (item.price - ws) * item.qty);
            }

            LinearLayout card = UiKit.card(requireContext());
            card.addView(UiKit.label(requireContext(), item.name + " — " + String.format(Locale.US, "%,.0f %s", item.price, I18n.t("ج.م", "EGP"))));
            LinearLayout r = UiKit.row(requireContext());
            Button bMinus = UiKit.coloredButton(requireContext(), "-", 0xFF334155, 0xFFFFFFFF);
            TextView tvQ = UiKit.badge(requireContext(), String.valueOf(item.qty), 0xFF173627, 0xFFD4AF37);
            Button bPlus = UiKit.coloredButton(requireContext(), "+", 0xFF173627, 0xFFFFFFFF);
            Button bDel = UiKit.coloredButton(requireContext(), I18n.t("حذف", "Del"), 0xFFDC2626, 0xFFFFFFFF);

            bMinus.setOnClickListener(v -> {
                if (item.qty > 1) item.qty--; else cart.remove(idx);
                LocalCache.saveCart(requireContext(), cart);
                notifyMain();
                render();
            });
            bPlus.setOnClickListener(v -> {
                item.qty = Math.min(500, item.qty + 1);
                LocalCache.saveCart(requireContext(), cart);
                notifyMain();
                render();
            });
            bDel.setOnClickListener(v -> {
                cart.remove(idx);
                LocalCache.saveCart(requireContext(), cart);
                notifyMain();
                render();
            });
            r.addView(bMinus); r.addView(tvQ); r.addView(bPlus); r.addView(bDel);
            card.addView(r);
            root.addView(card);
        }

        double afterWs = Math.max(0, subtotal - wholesaleSavings);
        double couponDiscount = 0;
        if (!activeCouponCode.isEmpty() && afterWs >= activeCouponMin) {
            couponDiscount = activeCouponPercent > 0
                    ? Math.round(afterWs * (activeCouponPercent / 100.0))
                    : Math.min(afterWs, activeCouponFixed);
        }
        final double netTotal = Math.max(0, afterWs - couponDiscount);
        final double finalSubtotal = subtotal;
        final double finalWsSavings = wholesaleSavings;
        final double finalCouponDiscount = couponDiscount;

        // Coupon Row
        LinearLayout cpCard = UiKit.card(requireContext());
        EditText etCoupon = UiKit.textInput(requireContext(), I18n.t("كود الخصم (مثال: OMDA10 أو FARM5)", "Promo Code (e.g. OMDA10)"));
        etCoupon.setText(activeCouponCode);
        Button btnApplyCoupon = UiKit.emeraldButton(requireContext(), I18n.t("تطبيق كود الخصم", "Apply Coupon"));
        btnApplyCoupon.setOnClickListener(v -> applyCoupon(etCoupon.getText().toString().trim().toUpperCase(Locale.US)));
        cpCard.addView(etCoupon);
        cpCard.addView(btnApplyCoupon);
        root.addView(cpCard);

        // Totals Summary
        LinearLayout sumCard = UiKit.heroCard(requireContext());
        sumCard.addView(UiKit.subtext(requireContext(), String.format(Locale.US, "%s %,.0f %s", I18n.t("المجموع الفرعي:", "Subtotal:"), subtotal, I18n.t("ج.م", "EGP"))));
        if (wholesaleSavings > 0) {
            sumCard.addView(UiKit.subtext(requireContext(), String.format(Locale.US, "%s -%,.0f %s", I18n.t("خصم الجملة (20+ شكارة):", "Wholesale Discount:"), wholesaleSavings, I18n.t("ج.م", "EGP"))));
        }
        if (couponDiscount > 0) {
            sumCard.addView(UiKit.subtext(requireContext(), String.format(Locale.US, "%s (%s): -%,.0f %s", I18n.t("خصم الكوبون", "Coupon"), activeCouponCode, couponDiscount, I18n.t("ج.م", "EGP"))));
        }
        sumCard.addView(UiKit.heading(requireContext(), String.format(Locale.US, "%s %,.0f %s", I18n.t("الإجمالي الصافي:", "Net Total:"), netTotal, I18n.t("ج.م", "EGP"))));
        root.addView(sumCard);

        // Phone + Payment Method
        EditText etPhone = UiKit.textInput(requireContext(), I18n.t("رقم الهاتف للتواصل والشحن (مطلوب)", "Contact Phone (Required)"));
        etPhone.setText(FirebaseRepo.currentPhone);
        root.addView(UiKit.label(requireContext(), I18n.t("رقم الهاتف:", "Phone:")));
        root.addView(etPhone);

        String[] methods = {
                "الدفع نقداً عند الاستلام (غير مسدد)",
                "تحويل إنستا باي (InstaPay)",
                "محفظة إلكترونية (كاش)",
                "آجل (حساب ائتماني)"
        };
        Spinner spMethod = UiKit.spinner(requireContext(), methods);
        root.addView(UiKit.label(requireContext(), I18n.t("طريقة الدفع:", "Payment Method:")));
        root.addView(spMethod);

        // Dynamic Transfer Details Container (InstaPay / Cash Wallet)
        LinearLayout transferBox = UiKit.card(requireContext());
        transferBox.setVisibility(View.GONE);
        TextView tvAccountDetails = UiKit.label(requireContext(), "");
        Button btnCopyAcc = UiKit.emeraldButton(requireContext(), I18n.t("نسخ حساب التحويل", "Copy Account"));
        EditText etRef = UiKit.textInput(requireContext(), I18n.t("رقم مرجع التحويل (Ref)", "Transfer Reference #"));
        Button btnPickReceipt = UiKit.emeraldButton(requireContext(), I18n.t("إرفاق صورة إشعار التحويل (ضغط وحفظ فوري)", "Attach Transfer Receipt Image"));
        tvSelectedFile = UiKit.subtext(requireContext(), I18n.t("لم يتم اختيار صورة بعد", "No image selected"));
        btnPickReceipt.setOnClickListener(v -> pickImageLauncher.launch("image/*"));

        transferBox.addView(tvAccountDetails);
        transferBox.addView(btnCopyAcc);
        transferBox.addView(etRef);
        transferBox.addView(btnPickReceipt);
        transferBox.addView(tvSelectedFile);
        root.addView(transferBox);

        spMethod.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                Models.PaymentConfig cfg = FirebaseRepo.paymentConfig;
                if (pos == 1) {
                    transferBox.setVisibility(View.VISIBLE);
                    tvAccountDetails.setText("InstaPay IPA: " + cfg.instapayIpa + "\nالمستفيد: " + cfg.beneficiaryName + "\n" + cfg.transferNotes);
                    btnCopyAcc.setOnClickListener(x -> UiKit.copyToClipboard(requireContext(), "InstaPay", cfg.instapayIpa));
                } else if (pos == 2) {
                    transferBox.setVisibility(View.VISIBLE);
                    tvAccountDetails.setText(cfg.walletProviders + ": " + cfg.walletNumbers + "\nالمستفيد: " + cfg.beneficiaryName + "\n" + cfg.transferNotes);
                    btnCopyAcc.setOnClickListener(x -> UiKit.copyToClipboard(requireContext(), "Wallet", cfg.walletNumbers));
                } else {
                    transferBox.setVisibility(View.GONE);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        Button btnCheckout = UiKit.goldButton(requireContext(), I18n.t("إتمام الطلب وإصدار الفاتورة", "Complete Order & Issue Invoice"));
        root.addView(btnCheckout);

        btnCheckout.setOnClickListener(v -> {
            if (FirebaseRepo.currentUser() == null) {
                dismiss();
                if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).showAuthDialog();
                return;
            }
            String phone = etPhone.getText().toString().trim();
            if (phone.length() < 6) {
                UiKit.toast(getContext(), I18n.t("أدخل رقم هاتف صحيح للتواصل والشحن", "Enter a valid phone number"));
                return;
            }
            int mPos = spMethod.getSelectedItemPosition();
            boolean isTransfer = (mPos == 1 || mPos == 2);
            String refCode = etRef.getText().toString().trim();
            if (isTransfer && refCode.isEmpty() && selectedReceiptUri == null) {
                UiKit.toast(getContext(), I18n.t("أدخل رقم مرجع التحويل أو أرفق صورة الإيصال", "Enter reference or attach receipt"));
                return;
            }

            btnCheckout.setEnabled(false);
            if (isTransfer && selectedReceiptUri != null) {
                btnCheckout.setText(I18n.t("جاري ضغط ورفع الإيصال...", "Compressing & uploading receipt..."));
                FirebaseStorageHelper.uploadCompressedImage(requireContext(), selectedReceiptUri, "receipts", new FirebaseStorageHelper.UploadCallback() {
                    @Override public void onProgress(int percent) { btnCheckout.setText("رفع الإيصال (" + percent + "%)..."); }
                    @Override public void onSuccess(String downloadUrl) {
                        submitOrderToFirestore(cart, phone, methods[mPos], mPos, refCode, downloadUrl, finalSubtotal, finalWsSavings, finalCouponDiscount, netTotal, btnCheckout);
                    }
                    @Override public void onError(String message) {
                        btnCheckout.setEnabled(true);
                        btnCheckout.setText(I18n.t("إتمام الطلب وإصدار الفاتورة", "Complete Order"));
                        UiKit.toast(getContext(), message);
                    }
                });
            } else {
                submitOrderToFirestore(cart, phone, methods[mPos], mPos, refCode, "", finalSubtotal, finalWsSavings, finalCouponDiscount, netTotal, btnCheckout);
            }
        });
    }

    private void submitOrderToFirestore(List<Models.CartItem> cart, String phone, String methodLabel, int mPos,
                                        String refCode, String receiptUrl, double subtotal, double wsSavings,
                                        double couponDisc, double netTotal, Button btnCheckout) {
        String email = FirebaseRepo.currentEmail();
        FirebaseRepo.currentPhone = phone;
        Map<String, Object> uUpdate = new HashMap<>();
        uUpdate.put("phone", phone);
        FirebaseRepo.db().collection("users").document(email).set(uUpdate, SetOptions.merge());

        List<Map<String, Object>> flatItems = new ArrayList<>();
        for (Models.CartItem ci : cart) {
            for (int k = 0; k < ci.qty; k++) {
                if (flatItems.size() >= 500) break;
                Map<String, Object> im = new HashMap<>();
                im.put("id", ci.id != null ? ci.id : "");
                im.put("name", ci.name != null ? ci.name : "");
                im.put("price", ci.price);
                flatItems.add(im);
            }
            if (flatItems.size() >= 500) break;
        }

        boolean isTransfer = (mPos == 1 || mPos == 2);
        String nowIso = FirebaseRepo.nowIso();
        String today = FirebaseRepo.todayDate();
        String paymentMethod = mPos == 1 ? "instapay" : (mPos == 2 ? "wallet" : (mPos == 3 ? "credit" : "cod"));
        String paymentStatus = isTransfer ? "pending_verification" : (mPos == 3 ? "credit_unpaid" : "unpaid_cod");
        String orderStatus = isTransfer ? "بانتظار مراجعة وإثبات التحويل"
                : (mPos == 3 ? "طلب آجل - بانتظار موافقة الإدارة" : "طلب جديد - دفع عند الاستلام (غير مسدد)");

        Map<String, Object> order = new HashMap<>();
        order.put("userEmail", email);
        order.put("phone", phone);
        order.put("items", flatItems);
        order.put("subtotal", subtotal);
        order.put("wholesaleDiscount", wsSavings);
        order.put("couponCode", activeCouponCode);
        order.put("couponDiscount", couponDisc);
        order.put("total", netTotal);
        order.put("status", orderStatus);
        order.put("paymentType", methodLabel);
        order.put("paymentMethod", paymentMethod);
        order.put("paymentStatus", paymentStatus);
        if (isTransfer) {
            order.put("transferRef", refCode);
            order.put("receiptUrl", receiptUrl);
        }
        order.put("lat", LocalCache.getSavedLat(requireContext()));
        order.put("lng", LocalCache.getSavedLng(requireContext()));
        order.put("assignedVehicle", "غير محدد");
        order.put("assignedDriver", "غير محدد");
        order.put("date", today);
        order.put("createdAt", nowIso);

        FirebaseRepo.db().collection("orders").add(order)
                .addOnSuccessListener(orderRef -> {
                    if (isTransfer) {
                        Map<String, Object> tr = new HashMap<>();
                        tr.put("purpose", "order");
                        tr.put("orderId", orderRef.getId());
                        tr.put("clientEmail", email);
                        tr.put("phone", phone);
                        tr.put("method", mPos == 1 ? "instapay" : "wallet");
                        tr.put("methodLabel", methodLabel);
                        tr.put("amount", netTotal);
                        tr.put("transferRef", refCode);
                        tr.put("receiptUrl", receiptUrl);
                        tr.put("status", "pending");
                        tr.put("date", today);
                        tr.put("createdAt", nowIso);
                        FirebaseRepo.db().collection("payment_transfers").add(tr)
                                .addOnFailureListener(e -> UiKit.toast(getContext(), "تم إنشاء الطلب لكن تعذر تسجيل التحويل للمراجعة: " + e.getMessage()));
                    }
                    selectedReceiptUri = null;
                    LocalCache.saveCart(requireContext(), new ArrayList<>());
                    notifyMain();
                    UiKit.toast(getContext(), I18n.t("تم إصدار الفاتورة بنجاح! رقم: #" + orderRef.getId().substring(0, 6), "Invoice issued!"));
                    dismiss();
                })
                .addOnFailureListener(e -> {
                    btnCheckout.setEnabled(true);
                    UiKit.toast(getContext(), e.getMessage());
                });
    }

    private void applyCoupon(String code) {
        if (code.isEmpty()) return;
        if (FirebaseRepo.currentUser() == null) {
            if ("OMDA10".equals(code)) {
                activeCouponCode = "OMDA10"; activeCouponPercent = 10; activeCouponFixed = 0; activeCouponMin = 2000;
                UiKit.toast(getContext(), "OMDA10 (10%) ✓"); render(); return;
            } else if ("FARM5".equals(code)) {
                activeCouponCode = "FARM5"; activeCouponPercent = 5; activeCouponFixed = 0; activeCouponMin = 500;
                UiKit.toast(getContext(), "FARM5 (5%) ✓"); render(); return;
            }
            UiKit.toast(getContext(), I18n.t("سجّل الدخول أولاً لاستخدام كوبونات الخصم", "Sign in first to apply coupons"));
            return;
        }
        FirebaseRepo.db().collection("coupons").whereEqualTo("code", code).limit(1).get()
                .addOnSuccessListener(snap -> {
                    if (!snap.isEmpty()) {
                        DocumentSnapshot d = snap.getDocuments().get(0);
                        activeCouponCode = code;
                        String type = FirebaseRepo.str(d.get("type"), "percent");
                        double val = FirebaseRepo.num(d.get("value"), 0);
                        activeCouponMin = FirebaseRepo.num(d.get("minOrder"), 0);
                        activeCouponPercent = "percent".equals(type) ? val : 0;
                        activeCouponFixed = "percent".equals(type) ? 0 : val;
                        UiKit.toast(getContext(), I18n.t("تم تطبيق الكوبون!", "Coupon applied!"));
                        render();
                    } else if ("OMDA10".equals(code)) {
                        activeCouponCode = "OMDA10"; activeCouponPercent = 10; activeCouponFixed = 0; activeCouponMin = 2000;
                        UiKit.toast(getContext(), "OMDA10 (10%) ✓");
                        render();
                    } else if ("FARM5".equals(code)) {
                        activeCouponCode = "FARM5"; activeCouponPercent = 5; activeCouponFixed = 0; activeCouponMin = 500;
                        UiKit.toast(getContext(), "FARM5 (5%) ✓");
                        render();
                    } else {
                        UiKit.toast(getContext(), I18n.t("كود الخصم غير صالح", "Invalid coupon"));
                    }
                });
    }

    private void notifyMain() {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).refreshCartBadge();
        }
    }
}
