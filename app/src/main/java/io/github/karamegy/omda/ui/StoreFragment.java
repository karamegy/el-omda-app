package io.github.karamegy.omda.ui;

import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.karamegy.omda.R;
import io.github.karamegy.omda.data.FirebaseRepo;
import io.github.karamegy.omda.data.LocalCache;
import io.github.karamegy.omda.data.Models;
import io.github.karamegy.omda.ui.adapter.CategoryChipAdapter;
import io.github.karamegy.omda.ui.adapter.ProductAdapter;
import io.github.karamegy.omda.util.I18n;

public class StoreFragment extends Fragment {

    private static final String ARG_CAT = "cat";
    private SwipeRefreshLayout swipeRefresh;
    private RecyclerView rvChips, rvProducts;
    private View skeletonLoader, featuredCarouselCard, btnQuickExportHub, bentoExportHub;
    private ImageView ivCarouselThumb, ivHeroContainer;
    private TextView tvCarouselName, tvCarouselPrice, tvProductsCount, tvEmptyProducts, tvHeroMetricCatalog;
    private android.animation.ObjectAnimator heroFloatAnim;

    private CategoryChipAdapter chipAdapter;
    private ProductAdapter productAdapter;
    private List<Models.Product> allProducts = new ArrayList<>();
    private String activeCat = "all";
    private String searchQuery = "";
    private final Handler carouselHandler = new Handler(Looper.getMainLooper());
    private int carouselIndex = 0;

    public static StoreFragment newInstance(String initialCat) {
        StoreFragment f = new StoreFragment();
        Bundle b = new Bundle();
        b.putString(ARG_CAT, initialCat != null ? initialCat : "all");
        f.setArguments(b);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_store, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        if (getArguments() != null) activeCat = getArguments().getString(ARG_CAT, "all");

        swipeRefresh = v.findViewById(R.id.swipeRefreshStore);
        rvChips = v.findViewById(R.id.rvCategoryChips);
        rvProducts = v.findViewById(R.id.rvProducts);
        skeletonLoader = v.findViewById(R.id.skeletonLoader);
        featuredCarouselCard = v.findViewById(R.id.featuredCarouselCard);
        ivCarouselThumb = v.findViewById(R.id.ivCarouselThumb);
        ivHeroContainer = v.findViewById(R.id.ivHeroContainer);
        tvCarouselName = v.findViewById(R.id.tvCarouselName);
        tvCarouselPrice = v.findViewById(R.id.tvCarouselPrice);
        tvProductsCount = v.findViewById(R.id.tvProductsCount);
        tvEmptyProducts = v.findViewById(R.id.tvEmptyProducts);
        tvHeroMetricCatalog = v.findViewById(R.id.tvHeroMetricCatalog);
        btnQuickExportHub = v.findViewById(R.id.btnQuickExportHub);
        bentoExportHub = v.findViewById(R.id.bentoExportHub);

        v.findViewById(R.id.btnQuickBulkOrder).setOnClickListener(x -> openBulkOrderGridDialog());
        btnQuickExportHub.setOnClickListener(x -> {
            if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).navigateTo(MainActivity.SEC_EXPORT);
        });

        View bentoLocal = v.findViewById(R.id.bentoLocalWholesale);
        if (bentoLocal != null) bentoLocal.setOnClickListener(x -> openBulkOrderGridDialog());
        if (bentoExportHub != null) bentoExportHub.setOnClickListener(x -> {
            if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).navigateTo(MainActivity.SEC_EXPORT);
        });
        View bentoMarket = v.findViewById(R.id.bentoMarketPrices);
        if (bentoMarket != null) bentoMarket.setOnClickListener(x -> {
            if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).navigateTo(MainActivity.SEC_MARKET);
        });
        View bentoQuality = v.findViewById(R.id.bentoQualityDocs);
        if (bentoQuality != null) bentoQuality.setOnClickListener(x -> {
            if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).navigateTo(MainActivity.SEC_QUALITY);
        });

        if (ivHeroContainer != null) {
            heroFloatAnim = android.animation.ObjectAnimator.ofFloat(ivHeroContainer, "translationY", 0f, -UiKit.dp(requireContext(), 4), 0f);
            heroFloatAnim.setDuration(4200);
            heroFloatAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            heroFloatAnim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            heroFloatAnim.start();
        }
        syncExportBannerVisibility();

        chipAdapter = new CategoryChipAdapter(catId -> {
            activeCat = catId;
            filterAndDisplay();
        });
        rvChips.setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        rvChips.setAdapter(chipAdapter);

        productAdapter = new ProductAdapter(new ProductAdapter.OnProductAction() {
            @Override public void onOpenDetail(Models.Product product) { openProductDetailDialog(product); }
            @Override public void onQuickAction(Models.Product product) {
                if (!isAdded()) return;
                if (product.isExportProduct()) {
                    openExportRfqDialog(product.displayName(I18n.isEn()), product.minQty, 24);
                } else {
                    LocalCache.addToCart(requireContext(), product, 1);
                    if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).refreshCartBadge();
                    UiKit.toast(getContext(), I18n.t("تمت الإضافة للسلة", "Added to cart"));
                }
            }
        });
        rvProducts.setLayoutManager(new GridLayoutManager(getContext(), 2));
        rvProducts.setAdapter(productAdapter);

        swipeRefresh.setOnRefreshListener(() -> syncFromCloud(true));

        List<Models.Category> cachedCats = LocalCache.getCategories(requireContext());
        chipAdapter.submit(cachedCats, activeCat);
        allProducts = LocalCache.getProducts(requireContext());
        if (!allProducts.isEmpty()) {
            filterAndDisplay();
            startCarousel();
        } else {
            skeletonLoader.setVisibility(View.VISIBLE);
        }

        syncFromCloud(false);
    }

    public void syncExportBannerVisibility() {
        int vis = FirebaseRepo.exportSettings.enabled ? View.VISIBLE : View.GONE;
        if (btnQuickExportHub != null) btnQuickExportHub.setVisibility(vis);
        if (bentoExportHub != null) bentoExportHub.setVisibility(vis);
    }

    private void syncFromCloud(boolean userTriggered) {
        if (userTriggered && swipeRefresh != null) swipeRefresh.setRefreshing(true);
        FirebaseRepo.fetchCategories(new FirebaseRepo.DataCallback<List<Models.Category>>() {
            @Override
            public void onSuccess(List<Models.Category> cats) {
                if (!isAdded()) return;
                LocalCache.saveCategories(requireContext(), cats);
                chipAdapter.submit(cats, activeCat);
            }
            @Override public void onError(String error) {}
        });

        FirebaseRepo.fetchProducts(new FirebaseRepo.DataCallback<List<Models.Product>>() {
            @Override
            public void onSuccess(List<Models.Product> prods) {
                if (!isAdded()) return;
                if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
                if (skeletonLoader != null) skeletonLoader.setVisibility(View.GONE);
                allProducts = prods;
                LocalCache.saveProducts(requireContext(), prods);
                filterAndDisplay();
                startCarousel();
            }
            @Override
            public void onError(String error) {
                if (!isAdded()) return;
                if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
                if (skeletonLoader != null) skeletonLoader.setVisibility(View.GONE);
                if (allProducts.isEmpty() && tvEmptyProducts != null) {
                    tvEmptyProducts.setVisibility(View.VISIBLE);
                    tvEmptyProducts.setText(I18n.t("تعذر تحميل المنتجات: ", "Failed to load products: ") + error);
                }
                if (userTriggered) UiKit.toast(getContext(), error);
            }
        });
    }

    public void applySearch(String q) {
        this.searchQuery = q != null ? q.trim().toLowerCase(Locale.ROOT) : "";
        filterAndDisplay();
    }

    private void filterAndDisplay() {
        if (!isAdded() || productAdapter == null || tvProductsCount == null || tvEmptyProducts == null) return;
        List<Models.Product> filtered = new ArrayList<>();
        for (Models.Product p : allProducts) {
            boolean catOk = "all".equals(activeCat) || activeCat.equals(p.category);
            boolean searchOk = searchQuery.isEmpty()
                    || (p.name != null && p.name.toLowerCase(Locale.ROOT).contains(searchQuery))
                    || (p.nameEn != null && p.nameEn.toLowerCase(Locale.ROOT).contains(searchQuery));
            if (catOk && searchOk) filtered.add(p);
        }
        productAdapter.submitList(filtered);
        tvProductsCount.setText(filtered.size() + " " + I18n.t("منتج", "items"));
        if (tvHeroMetricCatalog != null) {
            tvHeroMetricCatalog.setText(allProducts.size() + " " + I18n.t("صنف", "SKUs"));
        }
        tvEmptyProducts.setText(I18n.t("لا توجد منتجات مطابقة لخيارات البحث الحالية.", "No products match your filter."));
        tvEmptyProducts.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private final Runnable carouselTick = new Runnable() {
        @Override
        public void run() {
            if (!isAdded() || allProducts.isEmpty() || featuredCarouselCard == null) return;
            featuredCarouselCard.setVisibility(View.VISIBLE);
            Models.Product p = allProducts.get(carouselIndex % allProducts.size());
            tvCarouselName.setText(p.displayName(I18n.isEn()));
            tvCarouselPrice.setText(p.isExportProduct()
                    ? I18n.t("قسم التصدير والجملة B2B", "Export & Wholesale B2B")
                    : String.format(Locale.US, "%s %,.0f %s", I18n.t("السعر المميز:", "Special Price:"), p.price, I18n.t("ج.م", "EGP")));
            if (!"video".equals(p.mediaType)) {
                UiKit.loadImage(ivCarouselThumb, p.mediaUrl);
            } else {
                ivCarouselThumb.setImageResource(R.drawable.ic_wheat);
            }
            featuredCarouselCard.setOnClickListener(v -> openProductDetailDialog(p));
            carouselIndex++;
            carouselHandler.postDelayed(this, 3600);
        }
    };

    private void startCarousel() {
        carouselHandler.removeCallbacks(carouselTick);
        if (!allProducts.isEmpty()) carouselHandler.post(carouselTick);
    }

    @Override
    public void onDestroyView() {
        carouselHandler.removeCallbacks(carouselTick);
        if (heroFloatAnim != null) {
            heroFloatAnim.cancel();
            heroFloatAnim = null;
        }
        swipeRefresh = null;
        rvChips = null;
        rvProducts = null;
        skeletonLoader = null;
        featuredCarouselCard = null;
        btnQuickExportHub = null;
        bentoExportHub = null;
        ivCarouselThumb = null;
        ivHeroContainer = null;
        tvCarouselName = null;
        tvCarouselPrice = null;
        tvProductsCount = null;
        tvEmptyProducts = null;
        tvHeroMetricCatalog = null;
        super.onDestroyView();
    }

    private void openProductDetailDialog(Models.Product p) {
        if (!isAdded()) return;
        ScrollView sv = new ScrollView(requireContext());
        sv.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.black_room_card));
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(requireContext(), 16);
        box.setPadding(pad, pad, pad, pad);

        ImageView img = new ImageView(requireContext());
        img.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(requireContext(), 200)));
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (!"video".equals(p.mediaType)) {
            UiKit.loadImage(img, p.mediaUrl);
        } else {
            img.setImageResource(R.drawable.ic_wheat);
        }
        box.addView(img);
        box.addView(UiKit.heading(requireContext(), p.displayName(I18n.isEn())));

        AlertDialog dlg = new AlertDialog.Builder(requireContext()).setView(sv).create();

        if (p.isExportProduct()) {
            box.addView(UiKit.subtext(requireContext(), I18n.t("مخصص للتصدير والكميات الكبيرة (B2B) • الحد الأدنى: ", "Dedicated for B2B Export • MOQ: ") + p.minQty));
            Button btnRfq = UiKit.goldButton(requireContext(), I18n.t("طلب عرض سعر جملة (RFQ)", "Request Bulk Quote (RFQ)"));
            Button btnSample = UiKit.emeraldButton(requireContext(), I18n.t("طلب عينة فحص معملي", "Request Lab Sample"));
            btnRfq.setOnClickListener(v -> {
                if (dlg.isShowing()) dlg.dismiss();
                openExportRfqDialog(p.displayName(I18n.isEn()), p.minQty, 25);
            });
            btnSample.setOnClickListener(v -> {
                if (dlg.isShowing()) dlg.dismiss();
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openQualitySampleWithProduct(p.displayName(I18n.isEn()));
                }
            });
            box.addView(btnRfq);
            box.addView(btnSample);
        } else {
            box.addView(UiKit.subtext(requireContext(), String.format(Locale.US, "%s %,.0f %s", I18n.t("السعر للوحدة:", "Unit Price:"), p.price, I18n.t("ج.م", "EGP"))));
            if (p.wholesalePrice > 0) {
                box.addView(UiKit.subtext(requireContext(), String.format(Locale.US, "%s %,.0f %s", I18n.t("سعر الجملة (" + Math.max(1, p.wholesaleMinQty) + "+ شكارة):", "Wholesale:"), p.wholesalePrice, I18n.t("ج.م", "EGP"))));
            }
            box.addView(UiKit.label(requireContext(), I18n.t("الكمية المطلوبة (عدد صحيح):", "Quantity:")));
            EditText etQty = UiKit.input(requireContext(), "1", InputType.TYPE_CLASS_NUMBER);
            etQty.setText("1");
            box.addView(etQty);
            Button btnAdd = UiKit.goldButton(requireContext(), I18n.t("إضافة للسلة وحجز الكمية", "Add to Cart & Reserve"));
            btnAdd.setOnClickListener(v -> {
                int qty = 1;
                try { qty = Math.max(1, Math.min(500, Integer.parseInt(etQty.getText().toString().trim()))); } catch (Exception ignored) {}
                LocalCache.addToCart(requireContext(), p, qty);
                if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).refreshCartBadge();
                UiKit.toast(getContext(), I18n.t("تمت إضافة (" + qty + ") للسلة بنجاح!", "Added (" + qty + ") to cart!"));
                if (dlg.isShowing()) dlg.dismiss();
            });
            box.addView(btnAdd);
        }

        sv.addView(box);
        dlg.show();
    }

    public void openExportRfqDialog(String prodTitle, String minQty, int defaultTons) {
        if (!isAdded()) return;
        ScrollView sv = new ScrollView(requireContext());
        sv.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.black_room_card));
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(requireContext(), 16);
        box.setPadding(pad, pad, pad, pad);

        box.addView(UiKit.heading(requireContext(), I18n.t("طلب عرض سعر تصدير (B2B)", "Export RFQ (B2B)")));
        box.addView(UiKit.subtext(requireContext(), prodTitle + " • " + minQty));

        LinearLayout contactRow = UiKit.row(requireContext());
        Button btnWa = UiKit.coloredButton(requireContext(), I18n.t("واتساب التصدير", "WhatsApp"), 0xFF25D366, 0xFFFFFFFF);
        Button btnCall = UiKit.coloredButton(requireContext(), I18n.t("اتصال مباشر", "Call"), 0xFF0284C7, 0xFFFFFFFF);
        btnWa.setOnClickListener(v -> UiKit.openWhatsApp(requireContext(), FirebaseRepo.exportSettings.waPhone, "استفسار عرض سعر B2B لمنتج: " + prodTitle));
        btnCall.setOnClickListener(v -> UiKit.openDialer(requireContext(), FirebaseRepo.exportSettings.directPhone));
        contactRow.addView(btnWa);
        contactRow.addView(btnCall);
        box.addView(contactRow);

        EditText etCompany = UiKit.textInput(requireContext(), I18n.t("اسم الشركة / الجهة المستوردة", "Company / Importer Name"));
        EditText etDest = UiKit.textInput(requireContext(), I18n.t("دولة وميناء الوصول المستهدف", "Destination Country & Port"));
        EditText etTons = UiKit.numberInput(requireContext(), I18n.t("الكمية المطلوبة (بالطن)", "Quantity (Tons)"));
        etTons.setText(String.valueOf(defaultTons));
        Spinner spInco = UiKit.spinner(requireContext(), new String[]{"FOB", "CIF", "EXW"});
        EditText etPhone = UiKit.textInput(requireContext(), I18n.t("رقم هاتف التواصل بالكود الدولي", "Phone with Country Code"));
        etPhone.setText(FirebaseRepo.currentPhone);

        box.addView(etCompany);
        box.addView(etDest);
        box.addView(etTons);
        box.addView(spInco);
        box.addView(etPhone);

        Button btnSubmit = UiKit.goldButton(requireContext(), I18n.t("إرسال طلب عرض السعر الآن", "Submit Export RFQ"));
        box.addView(btnSubmit);
        sv.addView(box);

        AlertDialog dlg = new AlertDialog.Builder(requireContext()).setView(sv).create();
        btnSubmit.setOnClickListener(v -> {
            String comp = etCompany.getText().toString().trim();
            String dest = etDest.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
            double tons = FirebaseRepo.num(etTons.getText().toString(), 0);
            if (comp.length() < 2 || phone.length() < 6 || tons <= 0) {
                UiKit.toast(getContext(), I18n.t("أكمل بيانات الشركة والكمية والهاتف", "Complete all required fields"));
                return;
            }
            btnSubmit.setEnabled(false);
            String incoStr = String.valueOf(spInco.getSelectedItem());
            Map<String, Object> map = new HashMap<>();
            map.put("companyName", comp);
            map.put("destination", dest);
            map.put("quantity", tons);
            map.put("incoterm", incoStr);
            map.put("phone", phone);
            map.put("productTitle", prodTitle);
            map.put("userEmail", FirebaseRepo.currentEmail().isEmpty() ? "زائر / مستورد دولي" : FirebaseRepo.currentEmail());
            map.put("date", FirebaseRepo.todayDate());
            map.put("createdAt", FirebaseRepo.nowIso());
            map.put("status", "جديد - طلب تسعير B2B");
            map.put("exportStageStep", 1);

            FirebaseRepo.db().collection("rfq_orders").add(map)
                    .addOnSuccessListener(ref -> {
                        if (!isAdded()) return;
                        if (dlg.isShowing()) dlg.dismiss();
                        UiKit.toast(getContext(), I18n.t("تم إرسال طلب التسعير بنجاح!", "RFQ Submitted!"));
                        String waMsg = "طلب عرض سعر B2B\nالشركة: " + comp + "\nالمنتج: " + prodTitle + "\nالكمية: " + tons + " طن (" + incoStr + ")\nالوجهة: " + dest + "\nالهاتف: " + phone;
                        UiKit.openWhatsApp(requireContext(), FirebaseRepo.exportSettings.waPhone, waMsg);
                    })
                    .addOnFailureListener(e -> {
                        if (!isAdded()) return;
                        btnSubmit.setEnabled(true);
                        UiKit.toast(getContext(), FirebaseRepo.errMsg(e));
                    });
        });
        dlg.show();
    }

    private void openBulkOrderGridDialog() {
        if (!isAdded()) return;
        if (allProducts.isEmpty()) {
            UiKit.toast(getContext(), I18n.t("لا توجد منتجات متاحة حالياً", "No products loaded yet"));
            return;
        }
        ScrollView sv = new ScrollView(requireContext());
        sv.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.black_room_bg));
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(requireContext(), 14);
        box.setPadding(pad, pad, pad, pad);

        box.addView(UiKit.heading(requireContext(), I18n.t("جدول الطلب السريع للجملة والمزارع", "Quick Wholesale Bulk Order")));
        box.addView(UiKit.subtext(requireContext(), I18n.t("حدد الكميات بسرعة (+1 أو +20 شكارة = 1 طن) مع حساب خصم الجملة تلقائياً", "Set quantities fast (+1 or +20 bags = 1 ton) with automatic wholesale discount")));

        Map<String, Integer> qtyMap = new HashMap<>();
        TextView tvSummary = UiKit.heading(requireContext(), "0 " + I18n.t("شكارة • 0 ج.م", "bags • 0 EGP"));

        Runnable refreshTotals = () -> {
            int totalBags = 0;
            double totalMoney = 0;
            for (Models.Product p : allProducts) {
                int q = qtyMap.containsKey(p.id) ? qtyMap.get(p.id) : 0;
                if (q <= 0) continue;
                totalBags += q;
                double unit = p.price;
                if (q >= Math.max(1, p.wholesaleMinQty)) {
                    unit = (p.wholesalePrice > 0 && p.wholesalePrice < p.price)
                            ? p.wholesalePrice : Math.round(p.price * 0.97);
                }
                totalMoney += q * unit;
            }
            double tons = (totalBags * 50.0) / 1000.0;
            tvSummary.setText(String.format(Locale.US, "%d %s (%.2f %s) • %,.0f %s",
                    totalBags, I18n.t("شكارة", "bags"), tons, I18n.t("طن", "Ton"), totalMoney, I18n.t("ج.م", "EGP")));
        };

        for (Models.Product p : allProducts) {
            if (p.isExportProduct() || p.price <= 0) continue;
            LinearLayout card = UiKit.card(requireContext());
            card.addView(UiKit.label(requireContext(), p.displayName(I18n.isEn()) + " — " + String.format(Locale.US, "%,.0f", p.price)));
            LinearLayout r = UiKit.row(requireContext());
            TextView tvQ = UiKit.badge(requireContext(), "0", 0xFF173627, 0xFFD4AF37);
            Button bMinus = UiKit.coloredButton(requireContext(), "-", 0xFF334155, 0xFFFFFFFF);
            Button bPlus = UiKit.coloredButton(requireContext(), "+1", 0xFF173627, 0xFFFFFFFF);
            Button bTon = UiKit.coloredButton(requireContext(), "+20 (طن)", 0xFFD4AF37, 0xFF000000);

            bMinus.setOnClickListener(v -> {
                int cur = qtyMap.containsKey(p.id) ? qtyMap.get(p.id) : 0;
                int n = Math.max(0, cur - 1);
                qtyMap.put(p.id, n);
                tvQ.setText(String.valueOf(n));
                refreshTotals.run();
            });
            bPlus.setOnClickListener(v -> {
                int cur = qtyMap.containsKey(p.id) ? qtyMap.get(p.id) : 0;
                int n = Math.min(500, cur + 1);
                qtyMap.put(p.id, n);
                tvQ.setText(String.valueOf(n));
                refreshTotals.run();
            });
            bTon.setOnClickListener(v -> {
                int cur = qtyMap.containsKey(p.id) ? qtyMap.get(p.id) : 0;
                int n = Math.min(500, cur + 20);
                qtyMap.put(p.id, n);
                tvQ.setText(String.valueOf(n));
                refreshTotals.run();
            });

            r.addView(bMinus);
            r.addView(tvQ);
            r.addView(bPlus);
            r.addView(bTon);
            card.addView(r);
            box.addView(card);
        }

        box.addView(tvSummary);
        Button btnConfirm = UiKit.goldButton(requireContext(), I18n.t("إضافة الكميات للسلة دفعة واحدة", "Add All to Cart"));
        box.addView(btnConfirm);
        sv.addView(box);

        AlertDialog dlg = new AlertDialog.Builder(requireContext()).setView(sv).create();
        btnConfirm.setOnClickListener(v -> {
            int added = 0;
            for (Models.Product p : allProducts) {
                int q = qtyMap.containsKey(p.id) ? qtyMap.get(p.id) : 0;
                if (q > 0) {
                    LocalCache.addToCart(requireContext(), p, q);
                    added += q;
                }
            }
            if (added == 0) {
                UiKit.toast(getContext(), I18n.t("حدد كمية لمنتج واحد على الأقل", "Select at least 1 item"));
                return;
            }
            if (dlg.isShowing()) dlg.dismiss();
            if (getActivity() instanceof MainActivity) {
                MainActivity ma = (MainActivity) getActivity();
                ma.refreshCartBadge();
                ma.openCartSheet();
            }
        });
        dlg.show();
    }
}
