package io.github.karamegy.omda.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import java.util.List;
import io.github.karamegy.omda.R;
import io.github.karamegy.omda.data.FirebaseRepo;
import io.github.karamegy.omda.data.LocalCache;
import io.github.karamegy.omda.data.Models;
import io.github.karamegy.omda.util.I18n;

public class CategoriesFragment extends Fragment {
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
        render(LocalCache.getCategories(requireContext()));
        load();
    }

    private void load() {
        swipe.setRefreshing(true);
        FirebaseRepo.fetchCategories(new FirebaseRepo.DataCallback<List<Models.Category>>() {
            @Override public void onSuccess(List<Models.Category> data) {
                if (!isAdded()) return;
                swipe.setRefreshing(false);
                LocalCache.saveCategories(requireContext(), data);
                render(data);
            }
            @Override public void onError(String error) {
                if (!isAdded()) return;
                swipe.setRefreshing(false);
            }
        });
    }

    private void render(List<Models.Category> cats) {
        root.removeAllViews();
        LinearLayout hero = UiKit.heroCard(requireContext());
        hero.addView(UiKit.heading(requireContext(), I18n.t("تصفح حسب أقسام الأعلاف والحبوب", "Browse Feed & Grain Categories")));
        hero.addView(UiKit.subtext(requireContext(), I18n.t("اختر القسم للانتقال الفوري لمنتجاته", "Tap any category to open its products")));
        root.addView(hero);

        for (Models.Category c : cats) {
            LinearLayout card = UiKit.card(requireContext());
            card.addView(UiKit.heading(requireContext(), c.displayName(I18n.isEn())));
            card.addView(UiKit.subtext(requireContext(), I18n.t("اضغط لعرض منتجات القسم", "Tap to view products")));
            card.setOnClickListener(v -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openCategoryInStore(c.id);
                }
            });
            root.addView(card);
        }
    }
}
