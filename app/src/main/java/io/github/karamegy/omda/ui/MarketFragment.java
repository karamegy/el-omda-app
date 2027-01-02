package io.github.karamegy.omda.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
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
import androidx.core.content.ContextCompat;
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
        Context ctx = requireContext();

        // Obsidian Harvest Commodity Spotlight Hero Card (inspired by Stitch Screen 3)
        LinearLayout hero = UiKit.heroCard(ctx);
        LinearLayout heroTop = UiKit.row(ctx);
        TextView tvEyebrow = new TextView(ctx);
        tvEyebrow.setText(I18n.t("بورصة السوق والأعلاف المباشرة", "Live Commodity Exchange"));
        tvEyebrow.setTextColor(ContextCompat.getColor(ctx, R.color.royal_gold));
        tvEyebrow.setTextSize(12f);
        tvEyebrow.setTypeface(Typeface.DEFAULT_BOLD);
        tvEyebrow.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView livePill = UiKit.badge(ctx, I18n.t("● بورصة حية", "● LIVE"), 0xFF072319, 0xFF4EDEA3);
        heroTop.addView(tvEyebrow);
        heroTop.addView(livePill);
        hero.addView(heroTop);

        if (items != null && !items.isEmpty()) {
            Models.MarketPrice lead = items.get(0);
            String leadName = I18n.isEn() && lead.nameEn != null && !lead.nameEn.isEmpty() ? lead.nameEn : lead.nameAr;
            TextView tvLeadName = new TextView(ctx);
            tvLeadName.setText(leadName);
            tvLeadName.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
            tvLeadName.setTextSize(13f);
            tvLeadName.setPadding(0, UiKit.dp(ctx, 8), 0, 0);
            hero.addView(tvLeadName);

            LinearLayout priceRow = UiKit.row(ctx);
            TextView tvBigPrice = new TextView(ctx);
            tvBigPrice.setText(String.format(Locale.US, "%,.0f %s", lead.price, I18n.t("ج.م", "EGP")));
            tvBigPrice.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
            tvBigPrice.setTextSize(26f);
            tvBigPrice.setTypeface(Typeface.DEFAULT_BOLD);
            tvBigPrice.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            priceRow.addView(tvBigPrice);

            int leadBg = "down".equals(lead.trend) ? 0xFF2A0F12 : 0xFF072319;
            int leadFg = "down".equals(lead.trend) ? 0xFFFF5449 : 0xFF4EDEA3;
            priceRow.addView(UiKit.badge(ctx, lead.change.isEmpty() ? I18n.t("مباشر", "Live") : lead.change, leadBg, leadFg));
            hero.addView(priceRow);

            if (lead.unit != null && !lead.unit.isEmpty()) {
                hero.addView(UiKit.subtext(ctx, lead.unit));
            }
        }

        // Smooth Gold-to-Emerald Sparkline Chart
        SparklineChartView chart = new SparklineChartView(ctx);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(ctx, 92));
        clp.topMargin = UiKit.dp(ctx, 8);
        clp.bottomMargin = UiKit.dp(ctx, 4);
        chart.setLayoutParams(clp);
        hero.addView(chart);
        root.addView(hero);

        // Check Target Price Alerts (null-safe & ignore price <= 0)
        List<Models.PriceAlert> alerts = LocalCache.getPriceAlerts(ctx);
        for (Models.PriceAlert a : alerts) {
            if (a == null || a.commodity == null || a.commodity.trim().isEmpty() || a.targetPrice <= 0) continue;
            String needle = a.commodity.trim().toLowerCase(Locale.ROOT);
            for (Models.MarketPrice m : items) {
                if (m == null || m.price <= 0) continue;
                String n = ((m.nameAr != null ? m.nameAr : "") + " " + (m.nameEn != null ? m.nameEn : "")).toLowerCase(Locale.ROOT);
                if (n.contains(needle) && m.price <= a.targetPrice) {
                    LinearLayout hit = UiKit.bentoCard(ctx, true);
                    hit.addView(UiKit.badge(ctx, I18n.t("● فرصة شراء! وصل السعر لهدفك", "● Target Price Hit!"), 0xFF072319, 0xFF4EDEA3));
                    hit.addView(UiKit.label(ctx, m.nameAr + " — " + String.format(Locale.US, "%,.0f ج.م", m.price)));
                    root.addView(hit);
                }
            }
        }

        // 2-Column Obsidian Bento Commodity Grid
        for (int i = 0; i < items.size(); i += 2) {
            LinearLayout gridRow = new LinearLayout(ctx);
            gridRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = UiKit.dp(ctx, 10);
            gridRow.setLayoutParams(rlp);

            for (int col = 0; col < 2; col++) {
                int idx = i + col;
                if (idx >= items.size()) {
                    View spacer = new View(ctx);
                    spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                    gridRow.addView(spacer);
                    continue;
                }
                Models.MarketPrice m = items.get(idx);
                boolean emeraldAccent = "up".equals(m.trend) || idx % 3 == 0;
                LinearLayout tile = UiKit.bentoCard(ctx, emeraldAccent);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (col == 0) tlp.setMarginEnd(UiKit.dp(ctx, 5));
                else tlp.setMarginStart(UiKit.dp(ctx, 5));
                tile.setLayoutParams(tlp);

                int badgeBg = "down".equals(m.trend) ? 0xFF2A0F12 : ("up".equals(m.trend) ? 0xFF072319 : 0xFF1E1810);
                int badgeFg = "down".equals(m.trend) ? 0xFFFF5449 : ("up".equals(m.trend) ? 0xFF4EDEA3 : 0xFFE2C195);
                tile.addView(UiKit.badge(ctx, m.change.isEmpty() ? m.trend : m.change, badgeBg, badgeFg));

                String title = I18n.isEn() && m.nameEn != null && !m.nameEn.isEmpty() ? m.nameEn : m.nameAr;
                TextView tvName = UiKit.label(ctx, title);
                tvName.setMaxLines(2);
                tile.addView(tvName);

                TextView tvVal = new TextView(ctx);
                tvVal.setText(String.format(Locale.US, "%,.0f %s", m.price, I18n.t("ج.م", "EGP")));
                tvVal.setTextColor(ContextCompat.getColor(ctx, R.color.royal_gold_bright));
                tvVal.setTextSize(16.5f);
                tvVal.setTypeface(Typeface.DEFAULT_BOLD);
                tile.addView(tvVal);

                tile.addView(UiKit.subtext(ctx, m.unit));
                gridRow.addView(tile);
            }
            root.addView(gridRow);
        }

        // Price Alert Setup & Management Card
        LinearLayout alertCard = UiKit.bentoCard(ctx, false);
        alertCard.addView(UiKit.heading(ctx, I18n.t("منبّه أسعار البورصة المستهدفة", "Target Price Alert")));
        EditText etItem = UiKit.textInput(ctx, I18n.t("اسم الخامة (مثال: ذرة أو صويا)", "Commodity (e.g. Corn)"));
        etItem.setText(draftItem);
        activeItemInput = etItem;
        EditText etTarget = UiKit.numberInput(ctx, I18n.t("السعر المستهدف للطن (ج.م)", "Target Price / Ton (EGP)"));
        etTarget.setText(draftTarget);
        activeTargetInput = etTarget;
        Button btnSave = UiKit.goldButton(ctx, I18n.t("تفعيل تنبيه السعر", "Set Price Alert"));
        alertCard.addView(etItem);
        alertCard.addView(etTarget);
        alertCard.addView(btnSave);

        if (!alerts.isEmpty()) {
            alertCard.addView(UiKit.divider(ctx));
            alertCard.addView(UiKit.label(ctx, I18n.t("تنبيهاتك النشطة (" + alerts.size() + "):", "Active Alerts (" + alerts.size() + "):")));
            for (int i = 0; i < alerts.size(); i++) {
                final int alertIdx = i;
                Models.PriceAlert a = alerts.get(i);
                if (a == null || a.commodity == null) continue;
                LinearLayout row = UiKit.row(ctx);
                TextView tvA = UiKit.subtext(ctx, String.format(Locale.US, "• %s <= %,.0f ج.م", a.commodity, a.targetPrice));
                tvA.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                Button bDel = UiKit.coloredButton(ctx, I18n.t("حذف", "Del"), 0xFFDC2626, 0xFFFFFFFF);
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

    /** Lightweight native Canvas sparkline matching Obsidian Harvest champagne-gold to emerald curve. */
    private static class SparklineChartView extends View {
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path curve = new Path();
        private final Path area = new Path();

        SparklineChartView(Context ctx) {
            super(ctx);
            float d = ctx.getResources().getDisplayMetrics().density;
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(2.6f * d);
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            fillPaint.setStyle(Paint.Style.FILL);
            gridPaint.setColor(0x22F4F1EA);
            gridPaint.setStrokeWidth(1f);
            dotPaint.setColor(0xFF10B981);
            dotPaint.setStyle(Paint.Style.FILL);
            glowPaint.setColor(0x4410B981);
            glowPaint.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth();
            float h = getHeight();
            if (w <= 10 || h <= 10) return;
            float padX = 12f;
            float padY = 14f;
            float usableW = w - padX * 2f;
            float usableH = h - padY * 2f;

            // Subtle horizontal reference guides
            c.drawLine(padX, padY + usableH * 0.25f, w - padX, padY + usableH * 0.25f, gridPaint);
            c.drawLine(padX, padY + usableH * 0.65f, w - padX, padY + usableH * 0.65f, gridPaint);

            float[] norm = {0.72f, 0.56f, 0.60f, 0.44f, 0.36f, 0.24f, 0.12f};
            float step = usableW / (norm.length - 1);

            curve.reset();
            area.reset();
            float startX = padX;
            float startY = padY + usableH * norm[0];
            curve.moveTo(startX, startY);
            area.moveTo(startX, h - padY);
            area.lineTo(startX, startY);

            float lastX = startX;
            float lastY = startY;
            for (int i = 1; i < norm.length; i++) {
                float x = padX + step * i;
                float y = padY + usableH * norm[i];
                float midX = (lastX + x) * 0.5f;
                curve.cubicTo(midX, lastY, midX, y, x, y);
                area.cubicTo(midX, lastY, midX, y, x, y);
                lastX = x;
                lastY = y;
            }
            area.lineTo(lastX, h - padY);
            area.close();

            linePaint.setShader(new LinearGradient(padX, 0, w - padX, 0,
                    Color.parseColor("#C8A97E"), Color.parseColor("#10B981"), Shader.TileMode.CLAMP));
            fillPaint.setShader(new LinearGradient(0, padY, 0, h - padY,
                    0x4010B981, 0x0010B981, Shader.TileMode.CLAMP));

            c.drawPath(area, fillPaint);
            c.drawPath(curve, linePaint);
            float d = getResources().getDisplayMetrics().density;
            c.drawCircle(lastX, lastY, 9f * d, glowPaint);
            c.drawCircle(lastX, lastY, 4.5f * d, dotPaint);
        }
    }
}
