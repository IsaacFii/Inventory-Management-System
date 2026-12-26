package com.shopims.app.ui.sales;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.shopims.app.R;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.databinding.ItemSaleFeedRowBinding;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Displays completed sales rows with standard vs. overridden price details
 * and the attending staff member's name (transparent to all shop users).
 */
public class SalesAdapter extends RecyclerView.Adapter<SalesAdapter.SaleHolder> {

    private final List<ReportModels.SaleFeedRow> rows = new ArrayList<>();
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault());

    public void submitList(List<ReportModels.SaleFeedRow> newRows) {
        rows.clear();
        if (newRows != null) {
            rows.addAll(newRows);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public SaleHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemSaleFeedRowBinding binding = ItemSaleFeedRowBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new SaleHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull SaleHolder holder, int position) {
        holder.bind(rows.get(position));
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    class SaleHolder extends RecyclerView.ViewHolder {
        private final ItemSaleFeedRowBinding binding;

        SaleHolder(ItemSaleFeedRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(ReportModels.SaleFeedRow row) {
            binding.tvSaleItemTitle.setText(String.format(
                    Locale.getDefault(),
                    "%s  ×%d  (#%d)",
                    row.itemNameSnapshot,
                    row.quantity,
                    row.saleId
            ));

            binding.tvSaleTotal.setText(String.format(Locale.getDefault(), "$%.2f", row.lineTotal));

            if (row.isStandardPrice) {
                binding.tvSalePriceDetail.setText(String.format(
                        Locale.getDefault(),
                        "Standard Price: $%.2f each",
                        row.standardUnitPrice
                ));
                binding.tvSalePriceDetail.setTextColor(
                        ContextCompat.getColor(binding.getRoot().getContext(), R.color.text_secondary)
                );
            } else {
                // Amber semantic cue for price override / discount
                binding.tvSalePriceDetail.setText(String.format(
                        Locale.getDefault(),
                        "Price Override: Sold at $%.2f (Standard $%.2f)",
                        row.actualSoldUnitPrice,
                        row.standardUnitPrice
                ));
                binding.tvSalePriceDetail.setTextColor(
                        ContextCompat.getColor(binding.getRoot().getContext(), R.color.status_amber)
                );
            }

            String modeLabel = "CAMERA_HASTE".equals(row.captureMode) ? "Camera Haste" : "Manual";
            binding.tvSaleAttendant.setText(String.format(
                    Locale.getDefault(),
                    "Attended by: %s  •  %s  •  %s",
                    row.attendantName,
                    timeFmt.format(new Date(row.saleTimestamp)),
                    modeLabel
            ));
        }
    }
}
