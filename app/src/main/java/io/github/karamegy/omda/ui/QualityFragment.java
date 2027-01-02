package io.github.karamegy.omda.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.github.karamegy.omda.R;
import io.github.karamegy.omda.data.FirebaseRepo;
import io.github.karamegy.omda.data.LocalCache;
import io.github.karamegy.omda.data.Models;
import io.github.karamegy.omda.util.I18n;

public class QualityFragment extends Fragment {
    private static final String ARG_PREFILL = "prefill";
    private SwipeRefreshLayout swipe;
    private LinearLayout root;
    private EditText etSampleProd, etCompanyRef, etPhoneRef, etAddressRef;
    private String prefillProd = "";
    private String draftComp = "";
    private String draftPhone = null;
    private String draftAddr = "";

    public static QualityFragment newInstance(String prod) {
        QualityFragment f = new QualityFragment();
        Bundle b = new Bundle();
        b.putString(ARG_PREFILL, prod != null ? prod : "");
        f.setArguments(b);
        return f;
    }

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_dynamic_scroll, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        if (getArguments() != null) prefillProd = getArguments().getString(ARG_PREFILL, "");
        swipe = v.findViewById(R.id.swipeRefreshDynamic);
        root = v.findViewById(R.id.dynamicContentRoot);
        swipe.setOnRefreshListener(this::load);
        List<Models.QualityCert> cached = LocalCache.getQualityCerts(requireContext());
        render(cached.isEmpty() ? FirebaseRepo.defaultQualityCerts() : cached);
        load();
    }

    @Override
    public void onDestroyView() {
        captureDrafts();
        etSampleProd = null;
        etCompanyRef = null;
        etPhoneRef = null;
        etAddressRef = null;
        root = null;
        swipe = null;
        super.onDestroyView();
    }

    private void captureDrafts() {
        if (etSampleProd != null) prefillProd = etSampleProd.getText().toString();
        if (etCompanyRef != null) draftComp = etCompanyRef.getText().toString();
        if (etPhoneRef != null) draftPhone = etPhoneRef.getText().toString();
        if (etAddressRef != null) draftAddr = etAddressRef.getText().toString();
    }

    private void load() {
        if (!isAdded() || swipe == null) return;
        swipe.setRefreshing(true);
        FirebaseRepo.fetchQualityCerts(new FirebaseRepo.DataCallback<List<Models.QualityCert>>() {
            @Override public void onSuccess(List<Models.QualityCert> data) {
                if (!isAdded()) return;
                if (swipe != null) swipe.setRefreshing(false);
                LocalCache.saveQualityCerts(requireContext(), data);
                render(data);
            }
            @Override public void onError(String error) {
                if (!isAdded()) return;
                if (swipe != null) swipe.setRefreshing(false);
            }
        });
    }

    private void render(List<Models.QualityCert> certs) {
        if (!isAdded() || root == null) return;
        captureDrafts();
        root.removeAllViews();
        LinearLayout hero = UiKit.heroCard(requireContext());
        hero.addView(UiKit.heading(requireContext(), I18n.t("شهادات الجودة والتحاليل المعملية", "Quality Certificates & Lab Analysis")));
        hero.addView(UiKit.subtext(requireContext(), I18n.t("مواصفات معتمدة ونسب البروتين والطاقة والسموم، مع طلب عينة فحص B2B والمزارع", "Certified specs, protein & energy ratios, with lab sample requests")));
        root.addView(hero);

        for (Models.QualityCert c : certs) {
            LinearLayout card = UiKit.card(requireContext());
            card.addView(UiKit.badge(requireContext(), c.certNo + " • " + I18n.t("معتمد معملياً", "Lab Certified"), 0xFF173627, 0xFFD4AF37));
            String title = I18n.isEn() && c.titleEn != null && !c.titleEn.isEmpty() ? c.titleEn : c.title;
            card.addView(UiKit.label(requireContext(), title));
            String specs = I18n.t("البروتين: ", "Protein: ") + c.protein
                    + " | " + I18n.t("الرطوبة: ", "Moisture: ") + c.moisture
                    + "\n" + I18n.t("الطاقة: ", "Energy: ") + c.energy
                    + " | " + I18n.t("السموم: ", "Aflatoxin: ") + c.aflatoxin;
            if (!c.fiber.isEmpty()) specs += "\nالألياف: " + c.fiber;
            if (!c.ash.isEmpty()) specs += " | الرماد: " + c.ash;
            if (!c.fat.isEmpty()) specs += " | الدهون: " + c.fat;
            card.addView(UiKit.subtext(requireContext(), specs));

            Button btnReq = UiKit.emeraldButton(requireContext(), I18n.t("طلب عينة فحص لهذا المنتج", "Request Sample"));
            btnReq.setOnClickListener(x -> {
                prefillProd = title;
                if (etSampleProd != null) {
                    etSampleProd.setText(title);
                    etSampleProd.requestFocus();
                }
            });
            card.addView(btnReq);
            root.addView(card);
        }

        // Inspection Sample Form
        LinearLayout formCard = UiKit.card(requireContext());
        formCard.addView(UiKit.heading(requireContext(), I18n.t("طلب عينة فحص معملي / تجريبية (B2B & مزارع)", "Request Lab / Trial Sample")));
        etSampleProd = UiKit.textInput(requireContext(), I18n.t("المنتج المطلوب فحص عينته", "Product Name"));
        etSampleProd.setText(prefillProd);
        EditText etCompany = UiKit.textInput(requireContext(), I18n.t("اسم المزرعة / الشركة", "Farm / Company Name"));
        etCompany.setText(draftComp);
        etCompanyRef = etCompany;
        Spinner spWeight = UiKit.spinner(requireContext(), new String[]{"1 كجم (عينة تحليل معملي)", "5 كجم (عينة تشغيل تجريبي)", "25 كجم (شيكارة فحص)"});
        EditText etPhone = UiKit.textInput(requireContext(), I18n.t("رقم الهاتف / الواتساب", "Phone / WhatsApp"));
        etPhone.setText(draftPhone != null ? draftPhone : FirebaseRepo.currentPhone);
        etPhoneRef = etPhone;
        EditText etAddress = UiKit.textInput(requireContext(), I18n.t("عنوان استلام العينة (مطلوب)", "Delivery Address (Required)"));
        etAddress.setText(draftAddr);
        etAddressRef = etAddress;
        Button btnSubmit = UiKit.goldButton(requireContext(), I18n.t("إرسال طلب العينة الآن", "Submit Sample Request"));

        formCard.addView(etSampleProd);
        formCard.addView(etCompany);
        formCard.addView(spWeight);
        formCard.addView(etPhone);
        formCard.addView(etAddress);
        formCard.addView(btnSubmit);
        root.addView(formCard);

        btnSubmit.setOnClickListener(v -> {
            String prod = etSampleProd.getText().toString().trim();
            String comp = etCompany.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
            String addr = etAddress.getText().toString().trim();
            if (prod.isEmpty() || comp.length() < 2 || phone.length() < 6 || addr.length() < 3) {
                UiKit.toast(getContext(), I18n.t("يرجى استكمال بيانات العينة والهاتف والعنوان", "Complete sample details, phone, and address"));
                return;
            }
            btnSubmit.setEnabled(false);
            String weightStr = String.valueOf(spWeight.getSelectedItem());
            Map<String, Object> m = new HashMap<>();
            m.put("type", "sample_request");
            m.put("companyName", comp);
            m.put("destination", addr);
            m.put("quantity", weightStr);
            m.put("incoterm", "SAMPLE");
            m.put("phone", phone);
            m.put("productTitle", "[طلب عينة فحص] " + prod);
            m.put("userEmail", FirebaseRepo.currentEmail().isEmpty() ? "زائر / مزرعة" : FirebaseRepo.currentEmail());
            m.put("date", FirebaseRepo.todayDate());
            m.put("createdAt", FirebaseRepo.nowIso());
            m.put("status", "طلب عينة فحص معملي");

            FirebaseRepo.db().collection("rfq_orders").add(m)
                    .addOnSuccessListener(r -> {
                        if (!isAdded()) return;
                        btnSubmit.setEnabled(true);
                        prefillProd = "";
                        draftComp = "";
                        draftAddr = "";
                        if (etSampleProd != null) etSampleProd.setText("");
                        if (etCompanyRef != null) etCompanyRef.setText("");
                        if (etAddressRef != null) etAddressRef.setText("");
                        UiKit.toast(getContext(), I18n.t("تم تسجيل طلب العينة بنجاح!", "Sample request submitted!"));
                        String waPhone = (FirebaseRepo.exportSettings != null && !FirebaseRepo.exportSettings.waPhone.isEmpty())
                                ? FirebaseRepo.exportSettings.waPhone : FirebaseRepo.EXPORT_WHATSAPP;
                        String wa = "طلب عينة فحص معملي\nالمنتج: " + prod + "\nالحجم: " + weightStr + "\nالجهة: " + comp + "\nالعنوان: " + addr + "\nالهاتف: " + phone;
                        UiKit.openWhatsApp(requireContext(), waPhone, wa);
                    })
                    .addOnFailureListener(e -> {
                        if (!isAdded()) return;
                        btnSubmit.setEnabled(true);
                        UiKit.toast(getContext(), FirebaseRepo.errMsg(e));
                    });
        });
    }
}
