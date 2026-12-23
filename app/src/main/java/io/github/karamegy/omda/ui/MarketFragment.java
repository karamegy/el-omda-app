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

    private void load() {
        swipe.setRefreshing(true);
        FirebaseRepo.fetchMarketPrices(new FirebaseRepo.DataCallback<List<Models.MarketPrice>>() {
            @Override public void onSuccess(List<Models.MarketPrice> data) {
                if (!isAdded()) return;
                swipe.setRefreshing(false);
                LocalCache.saveMarketPrices(requireContext(), data);
                render(data);
            }
            @Override public void onError(String error) {
                if (!isAdded()) return;
                swipe.setRefreshing(false);
            }
        });
    }

    private void render(List<Models.MarketPrice> items) {
        root.removeAllViews();
        LinearLayout hero = UiKit.heroCard(requireContext());
        hero.addView(UiKit.heading(requireContext(), I18n.t("بورصة الأسعار اليومية للخامات والحبوب", "Daily Commodity Market Prices")));
        hero.addView(UiKit.subtext(requireContext(), I18n.t("تحديث يومي مباشر للذرة الصفراء، كسب الصويا، الردة، والأعلاف المركزة للطن", "Daily updates on Corn, Soybean Meal, Bran & Feeds per Ton")));
        root.addView(hero);

        // Check Target Price Alerts
        List<Models.PriceAlert> alerts = LocalCache.getPriceAlerts(requireContext());
        for (Models.PriceAlert a : alerts) {
            for (Models.MarketPrice m : items) {
                String n = (m.nameAr + " " + m.nameEn).toLowerCase(Locale.ROOT);
                if (n.contains(a.commodity.toLowerCase(Locale.ROOT)) && m.price <= a.targetPrice) {
                    LinearLayout hit = UiKit.card(requireContext());
                    hit.addView(UiKit.badge(requireContext(), I18n.t("فرصة شراء! وصل السعر لهدفك", "Target Price Hit!"), 0xFF15803D, 0xFFFFFFFF));
                    hit.addView(UiKit.label(requireContext(), m.nameAr + " — " + String.format(Locale.US, "%,.0f ج.م", m.price)));
                    root.addView(hit);
                }
            }
        }

        for (Models.MarketPrice m : items) {
            LinearLayout card = UiKit.card(requireContext());
            String title = I18n.isEn() && !m.nameEn.isEmpty() ? m.nameEn : m.nameAr;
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

        // Price Alert Setup Card
        LinearLayout alertCard = UiKit.card(requireContext());
        alertCard.addView(UiKit.heading(requireContext(), I18n.t("منبّه أسعار البورصة المستهدفة", "Target Price Alert")));
        EditText etItem = UiKit.textInput(requireContext(), I18n.t("اسم الخامة (مثال: ذرة أو صويا)", "Commodity (e.g. Corn)"));
        EditText etTarget = UiKit.numberInput(requireContext(), I18n.t("السعر المستهدف للطن (ج.م)", "Target Price / Ton (EGP)"));
        Button btnSave = UiKit.goldButton(requireContext(), I18n.t("تفعيل تنبيه السعر", "Set Price Alert"));
        alertCard.addView(etItem);
        alertCard.addView(etTarget);
        alertCard.addView(btnSave);
        root.addView(alertCard);

        btnSave.setOnClickListener(v -> {
            String item = etItem.getText().toString().trim();
            double price = FirebaseRepo.num(etTarget.getText().toString(), 0);
            if (item.isEmpty() || price <= 0) {
                UiKit.toast(getContext(), I18n.t("أدخل اسم الخامة والسعر المستهدف", "Enter commodity and target price"));
                return;
            }
            Models.PriceAlert pa = new Models.PriceAlert();
            pa.commodity = item;
            pa.targetPrice = price;
            List<Models.PriceAlert> cur = LocalCache.getPriceAlerts(requireContext());
            cur.add(pa);
            LocalCache.savePriceAlerts(requireContext(), cur);
            if (!FirebaseRepo.currentEmail().isEmpty()) {
                Map<String, Object> m = new HashMap<>();
                m.put("userEmail", FirebaseRepo.currentEmail());
                m.put("commodity", item);
                m.put("targetPrice", price);
                m.put("createdAt", FirebaseRepo.nowIso());
                FirebaseRepo.db().collection("price_alerts").add(m);
            }
            UiKit.toast(getContext(), I18n.t("تم تفعيل منبّه السعر بنجاح!", "Price alert saved!"));
            render(items);
        });
    }
}
