package com.shopims.app.ui.inventory;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.shopims.app.R;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.databinding.ItemInventoryRowBinding;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * RecyclerView adapter displaying inventory items with reference thumbnail,
 * category/uncategorized label, standard price, stock count, and Look-Alike badge.
 */
public class InventoryAdapter extends RecyclerView.Adapter<InventoryAdapter.ItemViewHolder> {

    public interface ItemClickListener {
        void onItemClick(ReportModels.ItemDisplayRow row);
        void onQuickSellClick(ReportModels.ItemDisplayRow row);
        void onDeleteClick(ReportModels.ItemDisplayRow row);
    }

    private final List<ReportModels.ItemDisplayRow> items = new ArrayList<>();
    private final ItemClickListener listener;

    public InventoryAdapter(ItemClickListener listener) {
        this.listener = listener;
    }

    public void submitList(List<ReportModels.ItemDisplayRow> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ItemViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemInventoryRowBinding binding = ItemInventoryRowBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new ItemViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ItemViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    class ItemViewHolder extends RecyclerView.ViewHolder {
        private final ItemInventoryRowBinding binding;

        ItemViewHolder(ItemInventoryRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(ReportModels.ItemDisplayRow row) {
            binding.tvItemName.setText(row.itemName);

            String categoryLabel;
            if (row.groupName == null || row.groupName.isEmpty()) {
                categoryLabel = "Uncategorized";
            } else if (row.modelName != null && !row.modelName.isEmpty()) {
                categoryLabel = row.groupName + " / " + row.modelName;
            } else {
                categoryLabel = row.groupName;
            }
            binding.tvCategorySku.setText(categoryLabel + "  •  SKU: " + row.skuCode);

            binding.tvPriceStock.setText(String.format(
                    Locale.getDefault(),
                    "$%.2f  •  In Stock: %d",
                    row.standardPrice,
                    row.stockQuantity
            ));

            // Highlight look-alike items with an amber badge and distinguishing clue.
            if (row.lookAlikeGroupTag != null && !row.lookAlikeGroupTag.trim().isEmpty()) {
                String badgeText = "LOOK-ALIKE: " + row.lookAlikeGroupTag;
                if (row.distinguishingNote != null && !row.distinguishingNote.trim().isEmpty()) {
                    badgeText += " (" + row.distinguishingNote + ")";
                }
                binding.tvLookAlikeBadge.setText(badgeText);
                binding.tvLookAlikeBadge.setVisibility(View.VISIBLE);
            } else {
                binding.tvLookAlikeBadge.setVisibility(View.GONE);
            }

            // Load local reference thumbnail safely with Glide.
            if (row.imagePath != null && !row.imagePath.isEmpty()) {
                Object source = row.imagePath.startsWith("content://")
                        ? android.net.Uri.parse(row.imagePath)
                        : new File(row.imagePath);
                Glide.with(binding.ivItemThumb)
                        .load(source)
                        .placeholder(R.drawable.ic_inventory)
                        .error(R.drawable.ic_inventory)
                        .centerCrop()
                        .into(binding.ivItemThumb);
            } else {
                binding.ivItemThumb.setImageResource(R.drawable.ic_inventory);
            }

            binding.getRoot().setOnClickListener(v -> listener.onItemClick(row));
            binding.btnQuickSellRow.setOnClickListener(v -> listener.onQuickSellClick(row));
            binding.btnDeleteRow.setOnClickListener(v -> listener.onDeleteClick(row));
        }
    }
}
