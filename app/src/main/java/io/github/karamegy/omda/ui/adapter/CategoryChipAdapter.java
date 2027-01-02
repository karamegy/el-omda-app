package io.github.karamegy.omda.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;
import io.github.karamegy.omda.R;
import io.github.karamegy.omda.data.Models;
import io.github.karamegy.omda.util.I18n;

public class CategoryChipAdapter extends RecyclerView.Adapter<CategoryChipAdapter.ChipVH> {
    public interface OnChipClick {
        void onSelected(String catId);
    }

    private final List<Models.Category> items = new ArrayList<>();
    private String selectedId = "all";
    private final OnChipClick listener;

    public CategoryChipAdapter(OnChipClick listener) {
        this.listener = listener;
    }

    public void submit(List<Models.Category> categories, String activeId) {
        items.clear();
        items.add(new Models.Category("all", "كل المنتجات", "All Products"));
        if (categories != null) items.addAll(categories);
        this.selectedId = activeId != null ? activeId : "all";
        notifyDataSetChanged();
    }

    public void setSelectedId(String id) {
        this.selectedId = id != null ? id : "all";
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ChipVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_category_chip, parent, false);
        return new ChipVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ChipVH holder, int position) {
        Models.Category c = items.get(position);
        String cid = (c != null && c.id != null) ? c.id : "";
        boolean active = cid.equals(selectedId);
        holder.tv.setText(c != null ? c.displayName(I18n.isEn()) : "");
        holder.tv.setBackgroundResource(active ? R.drawable.bg_chip_active : R.drawable.bg_chip_inactive);
        holder.tv.setTextColor(ContextCompat.getColor(holder.tv.getContext(), active ? R.color.royal_gold_bright : R.color.text_primary));
        holder.tv.setOnClickListener(v -> {
            selectedId = cid;
            notifyDataSetChanged();
            listener.onSelected(cid);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ChipVH extends RecyclerView.ViewHolder {
        final TextView tv;
        ChipVH(View v) {
            super(v);
            tv = v.findViewById(R.id.tvChipLabel);
        }
    }
}
