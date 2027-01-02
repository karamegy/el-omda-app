package io.github.karamegy.omda.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import io.github.karamegy.omda.R;
import io.github.karamegy.omda.data.FirebaseRepo;
import io.github.karamegy.omda.data.LocalCache;
import io.github.karamegy.omda.data.Models;
import io.github.karamegy.omda.util.I18n;

public class MarketFragment extends Fragment {
    private SwipeRefreshLayout swipe;
    private LinearLayout root;
    private String draftItem = "";
    private String draftTarget = "";
    private EditText activeItemInput;
    private EditText activeTargetInput;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_dynamic_scroll, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        swipe = v.findViewById(R.id.swipeRefreshDynamic);
        root = v.findViewById(R.id.dynamicContentRoot);
        swipe.setOnRefreshListener(this::load);
        List<Models.MarketPrice> cached = LocalCache.getMarketPrices(requireContext());
        render(cached.isEmpty() ? FirebaseRepo.defaultMarketPrices() : cached);
        load();
    }

    @Override
    public void onDestroyView() {
        captureDraft();
        activeItemInput = null;
        activeTargetInput = null;
        root = null;
        swipe = null;
        super.onDestroyView();
    }

    private void captureDraft() {
        if (activeItemInput != null) draftItem = activeItemInput.getText().toString();
        if (activeTargetInput != null) draftTarget = activeTargetInput.getText().toString();
    }

    private void load() {
        if (!isAdded() || swipe == null) return;
        swipe.setRefreshing(true);
        FirebaseRepo.fetchMarketPrices(new FirebaseRepo.DataCallback<List<Models.MarketPrice>>() {
            @Override public void onSuccess(List<Models.MarketPrice> data) {
                if (!isAdded()) return;
                if (swipe != null) swipe.setRefreshing(false);
                LocalCache.saveMarketPrices(requireContext(), data);
                render(data);
            }
            @Override public void onError(String error) {
                if (!isAdded()) return;
                if (swipe != null) swipe.setRefreshing(false);
            }
        });
    }

    private void render(List<Models.MarketPrice> items) {
        if (!isAdded() || root == null) return;
        captureDraft();
        root.removeAllViews();
        LinearLayout hero = UiKit.heroCard(requireContext());
        hero.addView(UiKit.heading(requireContext(), I18n.t("بورصة الأسعار اليومية للخامات والحبوب", "Daily Commodity Market Prices")));
        hero.addView(UiKit.subtext(requireContext(), I18n.t("تحديث يومي مباشر للذرة الصفراء، كسب الصويا، الردة، والأعلاف المركزة للطن", "Daily updates on Corn, Soybean Meal, Bran & Feeds per Ton")));
        root.addView(hero);

        // Check Target Price Alerts (null-safe & ignore price <= 0)
        List<Models.PriceAlert> alerts = LocalCache.getPriceAlerts(requireContext());
        for (Models.PriceAlert a : alerts) {
            if (a == null || a.commodity == null || a.commodity.trim().isEmpty() || a.targetPrice <= 0) continue;
            String needle = a.commodity.trim().toLowerCase(Locale.ROOT);
            for (Models.MarketPrice m : items) {
                if (m == null || m.price <= 0) continue;
                String n = ((m.nameAr != null ? m.nameAr : "") + " " + (m.nameEn != null ? m.nameEn : "")).toLowerCase(Locale.ROOT);
                if (n.contains(needle) && m.price <= a.targetPrice) {
                    LinearLayout hit = UiKit.card(requireContext());
                    hit.addView(UiKit.badge(requireContext(), I18n.t("فرصة شراء! وصل السعر لهدفك", "Target Price Hit!"), 0xFF15803D, 0xFFFFFFFF));
                    hit.addView(UiKit.label(requireContext(), m.nameAr + " — " + String.format(Locale.US, "%,.0f ج.م", m.price)));
                    root.addView(hit);
                }
            }
        }

        for (Models.MarketPrice m : items) {
            LinearLayout card = UiKit.card(requireContext());
            String title = I18n.isEn() && m.nameEn != null && !m.nameEn.isEmpty() ? m.nameEn : m.nameAr;
            LinearLayout top = UiKit.row(requireContext());
            TextView tvTitle = UiKit.label(requireContext(), title);
            tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            int badgeBg = "up".equals(m.trend) ? 0xFFDC2626 : ("down".equals(m.trend) ? 0xFF16A34A : 0xFF334155);
            TextView tvTrend = UiKit.badge(requireContext(), m.change.isEmpty() ? m.trend : m.change, badgeBg, 0xFFFFFFFF);
            top.addView(tvTitle);
            top.addView(tvTrend);
            card.addView(top);

            card.addView(UiKit.heading(requireContext(), String.format(Locale.US, "%,.0f %s", m.price, I18n.t("ج.م", "EGP"))));
            card.addView(UiKit.subtext(requireContext(), m.unit));
            root.addView(card);
        }

        // Price Alert Setup & Management Card
        LinearLayout alertCard = UiKit.card(requireContext());
        alertCard.addView(UiKit.heading(requireContext(), I18n.t("منبّه أسعار البورصة المستهدفة", "Target Price Alert")));
        EditText etItem = UiKit.textInput(requireContext(), I18n.t("اسم الخامة (مثال: ذرة أو صويا)", "Commodity (e.g. Corn)"));
        etItem.setText(draftItem);
        activeItemInput = etItem;
        EditText etTarget = UiKit.numberInput(requireContext(), I18n.t("السعر المستهدف للطن (ج.م)", "Target Price / Ton (EGP)"));
        etTarget.setText(draftTarget);
        activeTargetInput = etTarget;
        Button btnSave = UiKit.goldButton(requireContext(), I18n.t("تفعيل تنبيه السعر", "Set Price Alert"));
        alertCard.addView(etItem);
        alertCard.addView(etTarget);
        alertCard.addView(btnSave);

        if (!alerts.isEmpty()) {
            alertCard.addView(UiKit.divider(requireContext()));
            alertCard.addView(UiKit.label(requireContext(), I18n.t("تنبيهاتك النشطة (" + alerts.size() + "):", "Active Alerts (" + alerts.size() + "):")));
            for (int i = 0; i < alerts.size(); i++) {
                final int alertIdx = i;
                Models.PriceAlert a = alerts.get(i);
                if (a == null || a.commodity == null) continue;
                LinearLayout row = UiKit.row(requireContext());
                TextView tvA = UiKit.subtext(requireContext(), String.format(Locale.US, "• %s <= %,.0f ج.م", a.commodity, a.targetPrice));
                tvA.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                Button bDel = UiKit.coloredButton(requireContext(), I18n.t("حذف", "Del"), 0xFFDC2626, 0xFFFFFFFF);
                bDel.setOnClickListener(x -> {
                    List<Models.PriceAlert> cur = LocalCache.getPriceAlerts(requireContext());
                    if (alertIdx >= 0 && alertIdx < cur.size()) {
                        cur.remove(alertIdx);
                        LocalCache.savePriceAlerts(requireContext(), cur);
                        render(items);
                    }
                });
                row.addView(tvA);
                row.addView(bDel);
                alertCard.addView(row);
            }
        }
        root.addView(alertCard);

        btnSave.setOnClickListener(v -> {
            String item = etItem.getText().toString().trim();
            double price = FirebaseRepo.num(etTarget.getText().toString(), 0);
            if (item.isEmpty() || price <= 0) {
                UiKit.toast(getContext(), I18n.t("أدخل اسم الخامة والسعر المستهدف", "Enter commodity and target price"));
                return;
            }
            List<Models.PriceAlert> cur = LocalCache.getPriceAlerts(requireContext());
            boolean updatedExisting = false;
            for (Models.PriceAlert existing : cur) {
                if (existing != null && item.equalsIgnoreCase(existing.commodity)) {
                    existing.targetPrice = price;
                    updatedExisting = true;
                    break;
                }
            }
            if (!updatedExisting) {
                Models.PriceAlert pa = new Models.PriceAlert();
                pa.commodity = item;
                pa.targetPrice = price;
                cur.add(pa);
            }
            LocalCache.savePriceAlerts(requireContext(), cur);
            if (!FirebaseRepo.currentEmail().isEmpty()) {
                Map<String, Object> m = new HashMap<>();
                m.put("userEmail", FirebaseRepo.currentEmail());
                m.put("commodity", item);
                m.put("targetPrice", price);
                m.put("createdAt", FirebaseRepo.nowIso());
                FirebaseRepo.db().collection("price_alerts").add(m);
            }
            draftItem = "";
            draftTarget = "";
            UiKit.toast(getContext(), I18n.t("تم تفعيل منبّه السعر بنجاح!", "Price alert saved!"));
            render(items);
        });
    }
}
