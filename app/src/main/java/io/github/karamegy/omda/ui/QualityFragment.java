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
    private EditText etSampleProd;
    private String prefillProd = "";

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

    private void load() {
        swipe.setRefreshing(true);
        FirebaseRepo.fetchQualityCerts(new FirebaseRepo.DataCallback<List<Models.QualityCert>>() {
            @Override public void onSuccess(List<Models.QualityCert> data) {
                if (!isAdded()) return;
                swipe.setRefreshing(false);
                LocalCache.saveQualityCerts(requireContext(), data);
                render(data);
            }
            @Override public void onError(String error) {
                if (!isAdded()) return;
                swipe.setRefreshing(false);
            }
        });
    }

    private void render(List<Models.QualityCert> certs) {
        root.removeAllViews();
        LinearLayout hero = UiKit.heroCard(requireContext());
        hero.addView(UiKit.heading(requireContext(), I18n.t("شهادات الجودة والتحاليل المعملية", "Quality Certificates & Lab Analysis")));
        hero.addView(UiKit.subtext(requireContext(), I18n.t("مواصفات معتمدة ونسب البروتين والطاقة والسموم، مع طلب عينة فحص B2B والمزارع", "Certified specs, protein & energy ratios, with lab sample requests")));
        root.addView(hero);

        for (Models.QualityCert c : certs) {
            LinearLayout card = UiKit.card(requireContext());
            card.addView(UiKit.badge(requireContext(), c.certNo + " • " + I18n.t("معتمد معملياً", "Lab Certified"), 0xFF173627, 0xFFD4AF37));
            String title = I18n.isEn() && !c.titleEn.isEmpty() ? c.titleEn : c.title;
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
        Spinner spWeight = UiKit.spinner(requireContext(), new String[]{"1 كجم (عينة تحليل معملي)", "5 كجم (عينة تشغيل تجريبي)", "25 كجم (شيكارة فحص)"});
        EditText etPhone = UiKit.textInput(requireContext(), I18n.t("رقم الهاتف / الواتساب", "Phone / WhatsApp"));
        etPhone.setText(FirebaseRepo.currentPhone);
        EditText etAddress = UiKit.textInput(requireContext(), I18n.t("عنوان استلام العينة", "Delivery Address"));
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
            if (prod.isEmpty() || comp.length() < 2 || phone.length() < 6) {
                UiKit.toast(getContext(), I18n.t("يرجى استكمال بيانات العينة والهاتف", "Complete sample details & phone"));
                return;
            }
            btnSubmit.setEnabled(false);
            Map<String, Object> m = new HashMap<>();
            m.put("type", "sample_request");
            m.put("companyName", comp);
            m.put("destination", addr);
            m.put("quantity", spWeight.getSelectedItem().toString());
            m.put("incoterm", "SAMPLE");
            m.put("phone", phone);
            m.put("productTitle", "[طلب عينة فحص] " + prod);
            m.put("userEmail", FirebaseRepo.currentEmail().isEmpty() ? "زائر / مزرعة" : FirebaseRepo.currentEmail());
            m.put("date", FirebaseRepo.todayDate());
            m.put("createdAt", FirebaseRepo.nowIso());
            m.put("status", "طلب عينة فحص معملي");

            FirebaseRepo.db().collection("rfq_orders").add(m)
                    .addOnSuccessListener(r -> {
                        btnSubmit.setEnabled(true);
                        UiKit.toast(getContext(), I18n.t("تم تسجيل طلب العينة بنجاح!", "Sample request submitted!"));
                        String wa = "طلب عينة فحص معملي\nالمنتج: " + prod + "\nالحجم: " + spWeight.getSelectedItem() + "\nالجهة: " + comp + "\nالعنوان: " + addr + "\nالهاتف: " + phone;
                        UiKit.openWhatsApp(requireContext(), FirebaseRepo.EXPORT_WHATSAPP, wa);
                    })
                    .addOnFailureListener(e -> {
                        btnSubmit.setEnabled(true);
                        UiKit.toast(getContext(), e.getMessage());
                    });
        });
    }
}
