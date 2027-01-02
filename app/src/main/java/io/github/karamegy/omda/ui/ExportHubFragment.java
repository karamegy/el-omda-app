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
import com.google.firebase.firestore.DocumentSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import io.github.karamegy.omda.R;
import io.github.karamegy.omda.data.FirebaseRepo;
import io.github.karamegy.omda.data.Models;
import io.github.karamegy.omda.util.I18n;

public class ExportHubFragment extends Fragment {
    private SwipeRefreshLayout swipe;
    private LinearLayout root;
    private String activeTab = "calc";
    private List<Models.ExportSpec> specs = new ArrayList<>();
    private List<Models.ExportDoc> docs = new ArrayList<>();

    private static final String[] STAGE_NAMES = {
            "1. اعتماد طلب التسعير والفاتورة المبدئية",
            "2. التصنيع والتعبئة بالمواصفات القياسية",
            "3. الفحص المعملي والحجر الزراعي",
            "4. التخليص الجمركي بميناء الشحن",
            "5. تم التحميل على الباخرة (في البحر)",
            "6. وصلت ميناء الوصول المستهدف"
    };

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_dynamic_scroll, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        swipe = v.findViewById(R.id.swipeRefreshDynamic);
        root = v.findViewById(R.id.dynamicContentRoot);
        specs = FirebaseRepo.defaultExportSpecs();
        docs = FirebaseRepo.defaultExportDocs();
        swipe.setOnRefreshListener(() -> loadCloud(true));
        render();
        loadCloud(false);
    }

    @Override
    public void onDestroyView() {
        root = null;
        swipe = null;
        super.onDestroyView();
    }

    private void loadCloud(boolean forceRerender) {
        if (!isAdded() || swipe == null) return;
        swipe.setRefreshing(true);
        FirebaseRepo.db().collection("export_specs").limit(40).get().addOnSuccessListener(snap -> {
            if (!isAdded()) return;
            boolean changed = false;
            if (!snap.isEmpty()) {
                List<Models.ExportSpec> loaded = new ArrayList<>();
                for (DocumentSnapshot d : snap.getDocuments()) {
                    Models.ExportSpec s = new Models.ExportSpec();
                    s.id = d.getId();
                    s.nameAr = FirebaseRepo.str(d.get("nameAr"), "");
                    s.nameEn = FirebaseRepo.str(d.get("nameEn"), "");
                    s.hsCode = FirebaseRepo.str(d.get("hsCode"), "");
                    s.protein = FirebaseRepo.str(d.get("protein"), "");
                    s.moisture = FirebaseRepo.str(d.get("moisture"), "");
                    s.packagingAr = FirebaseRepo.str(d.get("packagingAr"), "");
                    s.packagingEn = FirebaseRepo.str(d.get("packagingEn"), "");
                    s.portsAr = FirebaseRepo.str(d.get("portsAr"), "");
                    s.portsEn = FirebaseRepo.str(d.get("portsEn"), "");
                    s.minOrderTons = (int) FirebaseRepo.num(d.get("minOrderTons"), 24);
                    s.baseFobUsd = FirebaseRepo.num(d.get("baseFobUsd"), 400);
                    loaded.add(s);
                }
                specs = loaded;
                changed = true;
            }
            if (swipe != null) swipe.setRefreshing(false);
            if (changed || forceRerender) render();
        }).addOnFailureListener(e -> { if (isAdded() && swipe != null) swipe.setRefreshing(false); });

        FirebaseRepo.db().collection("export_docs").limit(30).get().addOnSuccessListener(snap -> {
            if (!isAdded()) return;
            if (!snap.isEmpty()) {
                List<Models.ExportDoc> loaded = new ArrayList<>();
                for (DocumentSnapshot d : snap.getDocuments()) {
                    Models.ExportDoc x = new Models.ExportDoc();
                    x.id = d.getId();
                    x.code = FirebaseRepo.str(d.get("code"), "");
                    x.titleAr = FirebaseRepo.str(d.get("titleAr"), "");
                    x.titleEn = FirebaseRepo.str(d.get("titleEn"), "");
                    x.descAr = FirebaseRepo.str(d.get("descAr"), "");
                    x.descEn = FirebaseRepo.str(d.get("descEn"), "");
                    loaded.add(x);
                }
                docs = loaded;
                if ("docs".equals(activeTab)) render();
            }
        });
    }

    private void render() {
        if (!isAdded() || root == null) return;
        root.removeAllViews();
        Models.ExportSettings cfg = FirebaseRepo.exportSettings;
        LinearLayout hero = UiKit.heroCard(requireContext());
        hero.addView(UiKit.badge(requireContext(), "AL-EKHLAS GLOBAL EXPORT B2B", 0xFFD4AF37, 0xFF000000));
        hero.addView(UiKit.heading(requireContext(), I18n.isEn() ? cfg.heroTitleEn : cfg.heroTitleAr));
        hero.addView(UiKit.subtext(requireContext(), I18n.isEn() ? cfg.heroDescEn : cfg.heroDescAr));
        hero.addView(UiKit.subtext(requireContext(), "FOB / CIF / EXW • GAFTA / EUR.1 • " + (I18n.isEn() ? cfg.portsBannerEn : cfg.portsBannerAr)));

        LinearLayout actions = UiKit.row(requireContext());
        Button bWa = UiKit.coloredButton(requireContext(), I18n.t("واتساب التصدير", "Export WhatsApp"), 0xFF25D366, 0xFFFFFFFF);
        bWa.setOnClickListener(v -> UiKit.openWhatsApp(requireContext(), cfg.waPhone, "استفسار تصدير دولي B2B - مؤسسة الإخلاص"));
        actions.addView(bWa);
        hero.addView(actions);
        root.addView(hero);

        LinearLayout tabRow = UiKit.row(requireContext());
        addTabBtn(tabRow, "calc", I18n.t("الحاويات", "Calc"));
        addTabBtn(tabRow, "specs", I18n.t("HS Codes", "Specs"));
        addTabBtn(tabRow, "docs", I18n.t("المستندات", "Docs"));
        addTabBtn(tabRow, "track", I18n.t("تتبع B/L", "Track"));
        root.addView(tabRow);

        if ("calc".equals(activeTab)) renderCalcTab();
        else if ("specs".equals(activeTab)) renderSpecsTab();
        else if ("docs".equals(activeTab)) renderDocsTab();
        else renderTrackTab();
    }

    private void addTabBtn(LinearLayout row, String key, String label) {
        boolean active = key.equals(activeTab);
        Button b = UiKit.coloredButton(requireContext(), label, active ? 0xFFD4AF37 : 0xFF173627, active ? 0xFF000000 : 0xFFFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UiKit.dp(requireContext(), 38), 1f);
        lp.setMarginEnd(UiKit.dp(requireContext(), 4));
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> { activeTab = key; render(); });
        row.addView(b);
    }

    private void renderCalcTab() {
        Models.ExportSettings cfg = FirebaseRepo.exportSettings;
        LinearLayout card = UiKit.card(requireContext());
        card.addView(UiKit.heading(requireContext(), I18n.t("حاسبة الحاويات والتكلفة التقديرية (USD / EGP)", "Container & Freight Cost Estimator")));

        if (specs.isEmpty()) specs = FirebaseRepo.defaultExportSpecs();
        String[] names = new String[specs.size()];
        for (int i = 0; i < specs.size(); i++) {
            Models.ExportSpec s = specs.get(i);
            names[i] = (I18n.isEn() ? s.nameEn : s.nameAr) + " (~$" + (int) s.baseFobUsd + "/T)";
        }
        Spinner spProd = UiKit.spinner(requireContext(), names);
        Spinner spCont = UiKit.spinner(requireContext(), new String[]{
                "حاوية 20 قدم (" + cfg.cap20ft + " طن)",
                "حاوية 40 قدم HC (" + cfg.cap40hc + " طن)",
                "شحن صب بالسفن (Bulk)"
        });
        Spinner spPack = UiKit.spinner(requireContext(), new String[]{"شكاير 50 كجم", "شكاير 25 كجم", "جامبو باج 1000 كجم", "بالات مكبوسة 425 كجم"});
        EditText etTons = UiKit.numberInput(requireContext(), I18n.t("الكمية بالطن", "Tons"));
        etTons.setText(String.valueOf(cfg.cap20ft * 2));
        Spinner spInco = UiKit.spinner(requireContext(), new String[]{"FOB", "CIF", "EXW"});
        EditText etRate = UiKit.numberInput(requireContext(), I18n.t("سعر الدولار (ج.م)", "USD Rate"));
        etRate.setText(String.valueOf(cfg.defaultUsdRate));

        Button btnRun = UiKit.goldButton(requireContext(), I18n.t("احسب الحاويات والتكلفة الآن", "Calculate Containers & Cost"));
        LinearLayout out = new LinearLayout(requireContext());
        out.setOrientation(LinearLayout.VERTICAL);

        card.addView(spProd); card.addView(spCont); card.addView(spPack);
        card.addView(etTons); card.addView(spInco); card.addView(etRate);
        card.addView(btnRun); card.addView(out);
        root.addView(card);

        int[] packKgs = {50, 25, 1000, 425};
        btnRun.setOnClickListener(v -> {
            if (!isAdded() || specs.isEmpty()) return;
            int prodPos = Math.max(0, Math.min(specs.size() - 1, spProd.getSelectedItemPosition()));
            int packPos = Math.max(0, Math.min(packKgs.length - 1, spPack.getSelectedItemPosition()));
            Models.ExportSpec s = specs.get(prodPos);
            double tons = Math.max(10, Math.min(100000, FirebaseRepo.num(etTons.getText().toString(), cfg.cap20ft)));
            double rate = Math.max(1, FirebaseRepo.num(etRate.getText().toString(), cfg.defaultUsdRate));
            int cType = spCont.getSelectedItemPosition();
            int cap = cType == 0 ? Math.max(1, cfg.cap20ft) : (cType == 1 ? Math.max(1, cfg.cap40hc) : 0);
            int containers = cap > 0 ? (int) Math.ceil(tons / cap) : 0;
            int unitKg = packKgs[packPos];
            long totalUnits = (long) Math.ceil((tons * 1000.0) / unitKg);
            String inco = String.valueOf(spInco.getSelectedItem());
            double priceTon = s.baseFobUsd + ("CIF".equals(inco) ? 55 : ("EXW".equals(inco) ? -22 : 0));
            double totalUsd = tons * priceTon;
            double totalEgp = totalUsd * rate;

            out.removeAllViews();
            out.addView(UiKit.divider(requireContext()));
            out.addView(UiKit.label(requireContext(),
                    (cap > 0 ? "عدد الحاويات: " + containers : "شحن صب (Bulk)") + " | الوحدات: " + totalUnits + " (" + unitKg + " كجم)"));
            out.addView(UiKit.heading(requireContext(), String.format(Locale.US, "$%,.0f USD (%s) ≈ %,.0f EGP", totalUsd, inco, totalEgp)));
        });
    }

    private void renderSpecsTab() {
        for (Models.ExportSpec s : specs) {
            LinearLayout card = UiKit.card(requireContext());
            card.addView(UiKit.badge(requireContext(), "HS: " + s.hsCode + " • FOB ~$" + (int) s.baseFobUsd + "/T", 0xFF173627, 0xFFD4AF37));
            card.addView(UiKit.label(requireContext(), I18n.isEn() ? s.nameEn : s.nameAr));
            card.addView(UiKit.subtext(requireContext(),
                    "البروتين: " + s.protein + " | الرطوبة: " + s.moisture
                            + "\nالتعبئة: " + (I18n.isEn() ? s.packagingEn : s.packagingAr)
                            + "\nالموانئ: " + (I18n.isEn() ? s.portsEn : s.portsAr)
                            + "\nالحد الأدنى: " + s.minOrderTons + " طن"));
            Button bWa = UiKit.emeraldButton(requireContext(), I18n.t("طلب عرض سعر واتساب", "Request Quote via WhatsApp"));
            bWa.setOnClickListener(v -> UiKit.openWhatsApp(requireContext(), FirebaseRepo.exportSettings.waPhone,
                    "طلب عرض سعر تصدير: " + s.nameAr + " (HS: " + s.hsCode + ")"));
            card.addView(bWa);
            root.addView(card);
        }
    }

    private void renderDocsTab() {
        for (Models.ExportDoc d : docs) {
            LinearLayout card = UiKit.card(requireContext());
            card.addView(UiKit.badge(requireContext(), d.code, 0xFFD4AF37, 0xFF000000));
            card.addView(UiKit.label(requireContext(), I18n.isEn() ? d.titleEn : d.titleAr));
            card.addView(UiKit.subtext(requireContext(), I18n.isEn() ? d.descEn : d.descAr));
            root.addView(card);
        }
    }

    private void renderTrackTab() {
        LinearLayout card = UiKit.card(requireContext());
        card.addView(UiKit.heading(requireContext(), I18n.t("تتبع شحنة التصدير أو رقم الحاوية / B/L", "Track Export Shipment / Container")));
        EditText etQuery = UiKit.textInput(requireContext(), I18n.t("رقم الطلب أو رقم الحاوية أو الهاتف (3 أحرف على الأقل)", "RFQ ID, Container #, or Phone (min 3 chars)"));
        Button btnSearch = UiKit.goldButton(requireContext(), I18n.t("تتبع الشحنة الآن", "Track Now"));
        LinearLayout resBox = new LinearLayout(requireContext());
        resBox.setOrientation(LinearLayout.VERTICAL);
        card.addView(etQuery);
        card.addView(btnSearch);
        card.addView(resBox);
        root.addView(card);

        btnSearch.setOnClickListener(v -> {
            String raw = etQuery.getText().toString().trim().replace("#", "").toLowerCase(Locale.ROOT);
            if (raw.length() < 3) {
                UiKit.toast(getContext(), I18n.t("أدخل 3 أحرف أو أرقام على الأقل للبحث", "Enter at least 3 characters"));
                return;
            }
            resBox.removeAllViews();
            if (!FirebaseRepo.isStaff() && FirebaseRepo.currentUser() == null) {
                resBox.addView(UiKit.subtext(requireContext(), I18n.t("يرجى تسجيل الدخول أولاً لتتبع طلبات التصدير الخاصة بك.", "Please sign in first to track your export orders.")));
                return;
            }
            resBox.addView(UiKit.subtext(requireContext(), I18n.t("جاري البحث...", "Searching...")));
            String scopeEmail = FirebaseRepo.isStaff() ? null : FirebaseRepo.currentEmail();
            FirebaseRepo.fetchRfqOrders(scopeEmail, new FirebaseRepo.DataCallback<List<Models.RfqOrder>>() {
                @Override
                public void onSuccess(List<Models.RfqOrder> list) {
                    if (!isAdded()) return;
                    resBox.removeAllViews();
                    List<Models.RfqOrder> matches = new ArrayList<>();
                    String cleanQ = raw.replace(" ", "");
                    for (Models.RfqOrder r : list) {
                        if (r.id.toLowerCase(Locale.ROOT).startsWith(raw)
                                || (!r.containerNo.isEmpty() && r.containerNo.toLowerCase(Locale.ROOT).contains(raw))
                                || (!r.phone.isEmpty() && r.phone.replace(" ", "").contains(cleanQ))) {
                            matches.add(r);
                            if (matches.size() >= 10) break;
                        }
                    }
                    if (matches.isEmpty()) {
                        resBox.addView(UiKit.subtext(requireContext(), I18n.t("لم يتم العثور على شحنة مطابقة.", "No matching export shipment found.")));
                        return;
                    }
                    for (Models.RfqOrder match : matches) {
                        LinearLayout itemCard = UiKit.card(requireContext());
                        itemCard.addView(UiKit.heading(requireContext(), match.companyName + " (#" + match.id.substring(0, Math.min(6, match.id.length())) + ")"));
                        itemCard.addView(UiKit.subtext(requireContext(), match.productTitle + " • " + match.quantity + " • " + match.destination
                                + (match.containerNo.isEmpty() ? "" : "\nContainer/B/L: " + match.containerNo)));
                        for (int i = 0; i < STAGE_NAMES.length; i++) {
                            int step = i + 1;
                            int bg = step < match.exportStageStep ? 0xFF173627 : (step == match.exportStageStep ? 0xFFD4AF37 : 0xFF1E293B);
                            int fg = step == match.exportStageStep ? 0xFF000000 : 0xFFFFFFFF;
                            LinearLayout row = UiKit.row(requireContext());
                            row.addView(UiKit.badge(requireContext(), (step <= match.exportStageStep ? "✓ " : "○ ") + STAGE_NAMES[i], bg, fg));
                            itemCard.addView(row);
                        }
                        resBox.addView(itemCard);
                    }
                }
                @Override public void onError(String error) {
                    if (!isAdded()) return;
                    resBox.removeAllViews();
                    resBox.addView(UiKit.subtext(requireContext(), error));
                }
            });
        });
    }
}
