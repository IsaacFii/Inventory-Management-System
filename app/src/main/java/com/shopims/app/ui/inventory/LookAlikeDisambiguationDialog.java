package com.shopims.app.ui.inventory;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.shopims.app.R;
import com.shopims.app.data.local.entity.ItemEntity;
import com.shopims.app.databinding.DialogLookAlikeDisambiguationBinding;
import com.shopims.app.databinding.ItemLookAlikeCardBinding;

import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * Visual card picker shown whenever OCR or search matches an item tagged with look-alikes
 * (or multiple close matches). Displays Exact Name, Distinguishing Note, Thumbnail, and Standard Price.
 */
public final class LookAlikeDisambiguationDialog {

    public interface OnCandidateSelected {
        void onSelected(ItemEntity item);
    }

    private LookAlikeDisambiguationDialog() {
    }

    public static void show(Context context, List<ItemEntity> candidates, OnCandidateSelected listener) {
        DialogLookAlikeDisambiguationBinding binding =
                DialogLookAlikeDisambiguationBinding.inflate(LayoutInflater.from(context));

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setView(binding.getRoot())
                .setNegativeButton("Cancel", null)
                .create();

        binding.rvLookAlikeCandidates.setLayoutManager(new LinearLayoutManager(context));
        binding.rvLookAlikeCandidates.setAdapter(new CandidateAdapter(candidates, item -> {
            dialog.dismiss();
            listener.onSelected(item);
        }));

        dialog.show();
    }

    private static class CandidateAdapter extends RecyclerView.Adapter<CandidateAdapter.Holder> {
        private final List<ItemEntity> candidates;
        private final OnCandidateSelected listener;

        CandidateAdapter(List<ItemEntity> candidates, OnCandidateSelected listener) {
            this.candidates = candidates;
            this.listener = listener;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemLookAlikeCardBinding cardBinding = ItemLookAlikeCardBinding.inflate(
                    LayoutInflater.from(parent.getContext()),
                    parent,
                    false
            );
            return new Holder(cardBinding);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ItemEntity item = candidates.get(position);
            holder.binding.tvCandidateName.setText(item.itemName);

            String note = (item.distinguishingNote != null && !item.distinguishingNote.isEmpty())
                    ? "Note: " + item.distinguishingNote
                    : "SKU: " + item.skuCode;
            holder.binding.tvCandidateNote.setText(note);

            holder.binding.tvCandidatePriceStock.setText(String.format(
                    Locale.getDefault(),
                    "Standard Price: $%.2f  •  In Stock: %d",
                    item.standardPrice,
                    item.stockQuantity
            ));

            if (item.imagePath != null && !item.imagePath.isEmpty()) {
                Glide.with(holder.binding.ivCandidateThumb)
                        .load(new File(item.imagePath))
                        .placeholder(R.drawable.ic_inventory)
                        .centerCrop()
                        .into(holder.binding.ivCandidateThumb);
            } else {
                holder.binding.ivCandidateThumb.setImageResource(R.drawable.ic_inventory);
            }

            holder.binding.getRoot().setOnClickListener(v -> listener.onSelected(item));
        }

        @Override
        public int getItemCount() {
            return candidates.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            final ItemLookAlikeCardBinding binding;

            Holder(ItemLookAlikeCardBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }
    }
}
