package io.github.karamegy.omda.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import io.github.karamegy.omda.ui.UiKit;
import java.util.Locale;
import java.util.Objects;
import io.github.karamegy.omda.R;
import io.github.karamegy.omda.data.Models;
import io.github.karamegy.omda.util.I18n;

public class ProductAdapter extends ListAdapter<Models.Product, ProductAdapter.ProdVH> {

    public interface OnProductAction {
        void onOpenDetail(Models.Product product);
        void onQuickAction(Models.Product product);
    }

    private final OnProductAction listener;

    private static final DiffUtil.ItemCallback<Models.Product> DIFF = new DiffUtil.ItemCallback<Models.Product>() {
        @Override
        public boolean areItemsTheSame(@NonNull Models.Product a, @NonNull Models.Product b) {
            return a.id != null && a.id.equals(b.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull Models.Product a, @NonNull Models.Product b) {
            return a.price == b.price
                    && a.wholesalePrice == b.wholesalePrice
                    && a.wholesaleMinQty == b.wholesaleMinQty
                    && a.isExport == b.isExport
                    && Objects.equals(a.name, b.name)
                    && Objects.equals(a.nameEn, b.nameEn)
                    && Objects.equals(a.category, b.category)
                    && Objects.equals(a.mediaType, b.mediaType)
                    && Objects.equals(a.minQty, b.minQty)
                    && Objects.equals(a.mediaUrl, b.mediaUrl);
        }
    };

    public ProductAdapter(OnProductAction listener) {
        super(DIFF);
        this.listener = listener;
    }

    @NonNull
    @Override
    public ProdVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_product_card, parent, false);
        return new ProdVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ProdVH h, int position) {
        Models.Product p = getItem(position);
        h.tvName.setText(p.displayName(I18n.isEn()));
        boolean isExp = p.isExportProduct();
        h.tvExportBadge.setVisibility(isExp ? View.VISIBLE : View.GONE);
        if (isExp) {
            h.tvPrice.setText(I18n.t("تسعير جملة B2B", "B2B Quote"));
            h.btnAction.setImageResource(R.drawable.ic_ship);
        } else {
            h.tvPrice.setText(String.format(Locale.US, "%,.0f %s", p.price, I18n.t("ج.م", "EGP")));
            h.btnAction.setImageResource(R.drawable.ic_add);
        }

        if (!"video".equals(p.mediaType)) {
            UiKit.loadImage(h.ivImage, p.mediaUrl);
        } else {
            h.ivImage.setImageResource(R.drawable.ic_wheat);
        }

        h.itemView.setOnClickListener(v -> listener.onOpenDetail(p));
        h.btnAction.setOnClickListener(v -> listener.onQuickAction(p));
    }

    static class ProdVH extends RecyclerView.ViewHolder {
        final ImageView ivImage;
        final TextView tvExportBadge, tvName, tvPrice;
        final ImageButton btnAction;

        ProdVH(View v) {
            super(v);
            ivImage = v.findViewById(R.id.ivProductImage);
            tvExportBadge = v.findViewById(R.id.tvExportBadge);
            tvName = v.findViewById(R.id.tvProductName);
            tvPrice = v.findViewById(R.id.tvProductPrice);
            btnAction = v.findViewById(R.id.btnQuickAction);
        }
    }
}
