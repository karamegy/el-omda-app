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
import java.util.List;
import java.util.Locale;
import io.github.karamegy.omda.R;
import io.github.karamegy.omda.data.FirebaseRepo;
import io.github.karamegy.omda.data.LocalCache;
import io.github.karamegy.omda.data.Models;
import io.github.karamegy.omda.util.I18n;

public class CalculatorFragment extends Fragment {
    private LinearLayout root;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_dynamic_scroll, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        SwipeRefreshLayout swipe = v.findViewById(R.id.swipeRefreshDynamic);
        swipe.setEnabled(false);
        root = v.findViewById(R.id.dynamicContentRoot);
        // Refresh live market prices silently in the background so Ration Mixer uses fresh prices
        FirebaseRepo.fetchMarketPrices(new FirebaseRepo.DataCallback<List<Models.MarketPrice>>() {
            @Override public void onSuccess(List<Models.MarketPrice> data) {
                if (isAdded() && data != null && !data.isEmpty()) {
                    LocalCache.saveMarketPrices(requireContext(), data);
                }
            }
            @Override public void onError(String error) {}
        });
        buildUI();
    }

    @Override
    public void onDestroyView() {
        root = null;
        super.onDestroyView();
    }

    private void buildUI() {
        if (!isAdded() || root == null) return;
        root.removeAllViews();

        // 1. Smart Livestock Feed Calculator
        LinearLayout feedCard = UiKit.heroCard(requireContext());
        feedCard.addView(UiKit.heading(requireContext(), I18n.t("حاسبة الأعلاف والتغذية الذكية للمزارع", "Smart Farm Feed Calculator")));
        feedCard.addView(UiKit.subtext(requireContext(), I18n.t("احسب احتياج مزرعتك اليومي والشهري والتكلفة التقديرية وأضف الكمية للسلة", "Calculate daily & cycle feed requirements and add to cart")));

        String[] species = {
                I18n.t("دواجن تسمين (بادي/نامي/ناهي)", "Broiler Poultry"),
                I18n.t("دواجن بياض إنتاجي", "Layer Poultry"),
                I18n.t("تسمين عجول وماشية", "Beef Cattle"),
                I18n.t("أبقار وجاموس حلاب", "Dairy Cows"),
                I18n.t("أغنام وماعز", "Sheep & Goats"),
                I18n.t("أسماك بلطي وبوري (طافي)", "Floating Fish Feed")
        };
        String[] speciesKeywords = {"تسمين", "بياض", "عجول", "حلاب", "أغنام", "أسماك"};
        double[] dailyRates = {0.11, 0.115, 6.5, 8.0, 1.2, 0.035};
        double[] defaultBagPrices = {1070, 960, 820, 880, 790, 1150};

        Spinner spType = UiKit.spinner(requireContext(), species);
        EditText etHeads = UiKit.numberInput(requireContext(), I18n.t("عدد الرؤوس / الطيور", "Heads / Birds"));
        etHeads.setText("500");
        EditText etDays = UiKit.numberInput(requireContext(), I18n.t("مدة الدورة (أيام)", "Cycle Days"));
        etDays.setText("35");
        Spinner spBag = UiKit.spinner(requireContext(), new String[]{"50 كجم", "25 كجم"});
        Button btnCalc = UiKit.goldButton(requireContext(), I18n.t("احسب الاحتياج والتكلفة الآن", "Calculate Requirement"));
        LinearLayout resBox = new LinearLayout(requireContext());
        resBox.setOrientation(LinearLayout.VERTICAL);

        feedCard.addView(UiKit.label(requireContext(), I18n.t("نوع القطيع:", "Flock Type:")));
        feedCard.addView(spType);
        feedCard.addView(UiKit.label(requireContext(), I18n.t("عدد الرؤوس:", "Count:")));
        feedCard.addView(etHeads);
        feedCard.addView(UiKit.label(requireContext(), I18n.t("مدة الدورة (بالأيام):", "Days:")));
        feedCard.addView(etDays);
        feedCard.addView(UiKit.label(requireContext(), I18n.t("وزن الشكارة:", "Bag Weight:")));
        feedCard.addView(spBag);
        feedCard.addView(btnCalc);
        feedCard.addView(resBox);
        root.addView(feedCard);

        btnCalc.setOnClickListener(v -> {
            if (!isAdded()) return;
            int idx = Math.max(0, Math.min(species.length - 1, spType.getSelectedItemPosition()));
            double heads = Math.max(1, Math.min(1_000_000, FirebaseRepo.num(etHeads.getText().toString(), 1)));
            double days = Math.max(1, Math.min(365, FirebaseRepo.num(etDays.getText().toString(), 1)));
            int bagKg = spBag.getSelectedItemPosition() == 1 ? 25 : 50;

            double dailyKg = heads * dailyRates[idx];
            double totalKg = dailyKg * days;
            double tons = totalKg / 1000.0;
            long rawBags = (long) Math.ceil(totalKg / bagKg);
            int cartBags = (int) Math.min(500L, Math.max(1L, rawBags));

            // Prefer live catalog product price if a matching product exists in store
            Models.Product matchedLive = findMatchingStoreProduct(speciesKeywords[idx]);
            double baseBag50Price = (matchedLive != null && matchedLive.price > 0) ? matchedLive.price : defaultBagPrices[idx];
            double unitPrice = bagKg == 25 ? Math.round(baseBag50Price / 2.0) : baseBag50Price;
            double estCost = rawBags * unitPrice;

            resBox.removeAllViews();
            resBox.addView(UiKit.divider(requireContext()));
            resBox.addView(UiKit.label(requireContext(), String.format(Locale.US, "%s %.1f كجم/يوم | %s %.2f طن",
                    I18n.t("الاستهلاك اليومي:", "Daily:"), dailyKg, I18n.t("إجمالي الدورة:", "Total:"), tons)));
            resBox.addView(UiKit.heading(requireContext(), String.format(Locale.US, "%,d %s • %,.0f %s",
                    rawBags, I18n.t("شكارة", "Bags"), estCost, I18n.t("ج.م", "EGP"))));
            if (matchedLive == null) {
                resBox.addView(UiKit.subtext(requireContext(), I18n.t("* السعر تقديري استرشادي وقد يختلف حسب آخر تحديث للمتجر.", "* Estimated price; check store catalog for latest pricing.")));
            }

            String addLabel = rawBags > 500
                    ? I18n.t("إضافة (500) شكارة للسلة (الحد الأقصى للطلب الواحد)", "Add (500) Bags to Cart (Max per order)")
                    : I18n.t("إضافة (" + cartBags + ") شكارة للسلة فوراً", "Add (" + cartBags + ") Bags to Cart");
            Button btnAdd = UiKit.emeraldButton(requireContext(), addLabel);
            btnAdd.setOnClickListener(x -> {
                Models.Product p;
                if (matchedLive != null && bagKg == 50) {
                    p = matchedLive;
                } else {
                    p = new Models.Product();
                    p.id = "calc_" + idx + "_" + bagKg;
                    p.name = species[idx] + " (" + bagKg + " كجم)";
                    p.price = unitPrice;
                }
                LocalCache.addToCart(requireContext(), p, cartBags);
                if (getActivity() instanceof MainActivity) {
                    MainActivity ma = (MainActivity) getActivity();
                    ma.refreshCartBadge();
                    ma.openCartSheet();
                }
            });
            resBox.addView(btnAdd);
        });

        // 2. Ration Mixer (Protein Balancer linked to Live Market Prices)
        LinearLayout mixCard = UiKit.card(requireContext());
        mixCard.addView(UiKit.heading(requireContext(), I18n.t("حاسبة تركيب العليقة وموازنة البروتين (Ration Mixer)", "Smart Ration Mixer & Protein Balancer")));
        mixCard.addView(UiKit.subtext(requireContext(), I18n.t("حساب نسب الذرة والصويا والردة والمركزات بالطن بتسعير البورصة الحية", "Exact kg ratios of Corn, Soya, Bran & Concentrates at live prices")));

        String[] formulas = {
                "23% بروتين (بادي تسمين سوبر)",
                "21% بروتين (نامي تسمين)",
                "19% بروتين (ناهي تسمين)",
                "18% بروتين (بياض إنتاجي)",
                "16% بروتين (تسمين عجول)",
                "14% بروتين (أبقار حلاب)"
        };
        int[][] ratios = {
                {550, 360, 40, 50},
                {600, 310, 40, 50},
                {650, 260, 40, 50},
                {620, 230, 70, 80},
                {540, 180, 240, 40},
                {480, 140, 340, 40}
        };

        Spinner spFormula = UiKit.spinner(requireContext(), formulas);
        spFormula.setSelection(1);
        EditText etTons = UiKit.numberInput(requireContext(), I18n.t("وزن الخلطة (بالطن)", "Batch Tons"));
        etTons.setText("1");
        Button btnMix = UiKit.goldButton(requireContext(), I18n.t("حساب مكونات وتكلفة الخلطة", "Calculate Mix & Cost"));
        LinearLayout mixOut = new LinearLayout(requireContext());
        mixOut.setOrientation(LinearLayout.VERTICAL);

        mixCard.addView(spFormula);
        mixCard.addView(etTons);
        mixCard.addView(btnMix);
        mixCard.addView(mixOut);
        root.addView(mixCard);

        btnMix.setOnClickListener(v -> {
            if (!isAdded()) return;
            int fIdx = Math.max(0, Math.min(ratios.length - 1, spFormula.getSelectedItemPosition()));
            double tons = Math.max(0.5, Math.min(500, FirebaseRepo.num(etTons.getText().toString(), 1)));
            List<Models.MarketPrice> mp = LocalCache.getMarketPrices(requireContext());
            if (mp.isEmpty()) mp = FirebaseRepo.defaultMarketPrices();

            double cornTon = findPrice(mp, "ذرة", "corn", 14200);
            double soyaTon = findPrice(mp, "صويا", "soya", 22800);
            double branTon = findPrice(mp, "ردة", "bran", 11500);
            double concTon = findPrice(mp, "مركز", "conc", 28000);

            int cornKg = (int) Math.round(ratios[fIdx][0] * tons);
            int soyaKg = (int) Math.round(ratios[fIdx][1] * tons);
            int branKg = (int) Math.round(ratios[fIdx][2] * tons);
            int concKg = (int) Math.round(ratios[fIdx][3] * tons);

            double cornCost = Math.round((cornKg / 1000.0) * cornTon);
            double soyaCost = Math.round((soyaKg / 1000.0) * soyaTon);
            double branCost = Math.round((branKg / 1000.0) * branTon);
            double concCost = Math.round((concKg / 1000.0) * concTon);
            double total = cornCost + soyaCost + branCost + concCost;

            mixOut.removeAllViews();
            mixOut.addView(UiKit.divider(requireContext()));
            mixOut.addView(UiKit.subtext(requireContext(),
                    String.format(Locale.US, "• ذرة صفراء: %d كجم (%,.0f ج.م)\n• كسب صويا 46%%: %d كجم (%,.0f ج.م)\n• ردة خشنة: %d كجم (%,.0f ج.م)\n• مركزات وإضافات: %d كجم (%,.0f ج.م)",
                            cornKg, cornCost, soyaKg, soyaCost, branKg, branCost, concKg, concCost)));
            mixOut.addView(UiKit.heading(requireContext(), String.format(Locale.US, "%s %,.0f %s", I18n.t("إجمالي تكلفة الخلطة:", "Total Mix Cost:"), total, I18n.t("ج.م", "EGP"))));

            Button btnAddMix = UiKit.emeraldButton(requireContext(), I18n.t("إضافة خامات الخلطة الأربعة للسلة", "Add All 4 Mix Materials to Cart"));
            btnAddMix.setOnClickListener(x -> {
                addMixItem("mix_corn_" + cornKg, "ذرة صفراء للخلطة (" + cornKg + " كجم)", cornCost);
                addMixItem("mix_soya_" + soyaKg, "كسب صويا للخلطة (" + soyaKg + " كجم)", soyaCost);
                addMixItem("mix_bran_" + branKg, "ردة خشنة للخلطة (" + branKg + " كجم)", branCost);
                addMixItem("mix_conc_" + concKg, "مركزات وأملاح (" + concKg + " كجم)", concCost);
                if (getActivity() instanceof MainActivity) {
                    MainActivity ma = (MainActivity) getActivity();
                    ma.refreshCartBadge();
                    ma.openCartSheet();
                }
            });
            mixOut.addView(btnAddMix);
        });
    }

    private Models.Product findMatchingStoreProduct(String keyword) {
        if (!isAdded() || keyword == null || keyword.isEmpty()) return null;
        for (Models.Product p : LocalCache.getProducts(requireContext())) {
            if (!p.isExportProduct() && p.price > 0 && p.name != null && p.name.contains(keyword)) {
                return p;
            }
        }
        return null;
    }

    private void addMixItem(String id, String name, double cost) {
        Models.Product p = new Models.Product();
        p.id = id; p.name = name; p.price = cost;
        LocalCache.addToCart(requireContext(), p, 1);
    }

    private double findPrice(List<Models.MarketPrice> list, String kwAr, String kwEn, double fallback) {
        for (Models.MarketPrice m : list) {
            if ((m.nameAr != null && m.nameAr.contains(kwAr)) || (m.nameEn != null && m.nameEn.toLowerCase(Locale.ROOT).contains(kwEn))) {
                if (m.price > 0) return m.price;
            }
        }
        return fallback;
    }
}
