package com.shopims.app.ui.returns;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.shopims.app.R;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.data.local.entity.ReturnedGoodEntity;
import com.shopims.app.databinding.ItemReturnRowBinding;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Displays quarantined returned items with semantic color badges:
 * - Red: NOT WORKING / DEFECTIVE (never restocked)
 * - Green: RESTOCKED TO INVENTORY
 * - Amber: PENDING REVIEW (with one-tap Re-Add to Original Category button)
 */
public class ReturnAdapter extends RecyclerView.Adapter<ReturnAdapter.ReturnHolder> {

    public interface ReturnActionListener {
        void onReAddStockClick(ReportModels.ReturnDisplayRow row);
        void onSellReplacementClick(ReportModels.ReturnDisplayRow row);
    }

    private final List<ReportModels.ReturnDisplayRow> rows = new ArrayList<>();
    private final ReturnActionListener listener;
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault());

    public ReturnAdapter(ReturnActionListener listener) {
        this.listener = listener;
    }

    public void submitList(List<ReportModels.ReturnDisplayRow> newRows) {
        rows.clear();
        if (newRows != null) {
            rows.addAll(newRows);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ReturnHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemReturnRowBinding binding = ItemReturnRowBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new ReturnHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ReturnHolder holder, int position) {
        holder.bind(rows.get(position));
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    class ReturnHolder extends RecyclerView.ViewHolder {
        private final ItemReturnRowBinding binding;

        ReturnHolder(ItemReturnRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(ReportModels.ReturnDisplayRow row) {
            Context ctx = binding.getRoot().getContext();
            binding.tvReturnItemTitle.setText(String.format(
                    Locale.getDefault(),
                    "%s (Qty: %d)",
                    row.itemName,
                    row.quantity
            ));

            // Semantic status badge per HCI guidelines
            if (row.isFlaggedDefective) {
                binding.tvReturnStatusBadge.setText("NOT WORKING / DEFECTIVE");
                binding.tvReturnStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_red));
                binding.tvReturnStatusBadge.setBackgroundColor(ContextCompat.getColor(ctx, R.color.status_red_bg));
            } else if (row.restockedToInventory) {
                binding.tvReturnStatusBadge.setText("RESTOCKED");
                binding.tvReturnStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_green));
                binding.tvReturnStatusBadge.setBackgroundColor(ContextCompat.getColor(ctx, R.color.status_green_bg));
            } else {
                binding.tvReturnStatusBadge.setText("PENDING REVIEW");
                binding.tvReturnStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_amber));
                binding.tvReturnStatusBadge.setBackgroundColor(ContextCompat.getColor(ctx, R.color.status_amber_bg));
            }

            binding.tvReturnReasonDetail.setText(formatReason(row));

            String category = (row.groupName != null && !row.groupName.isEmpty())
                    ? row.groupName : "Uncategorized";
            String receipt = row.saleId != null ? " • Receipt #" + row.saleId : "";
            binding.tvReturnMeta.setText(String.format(
                    Locale.getDefault(),
                    "Processed by: %s • %s%s • %s",
                    row.processedByName,
                    category,
                    receipt,
                    dateFmt.format(new Date(row.returnedAt))
            ));

            // Only non-defective, un-restocked items can be re-added to active stock.
            boolean canRestock = !row.isFlaggedDefective && !row.restockedToInventory;
            binding.btnReAddStock.setVisibility(canRestock ? View.VISIBLE : View.GONE);
            binding.btnReAddStock.setOnClickListener(v -> listener.onReAddStockClick(row));

            boolean isExchange = ReturnedGoodEntity.REASON_EXCHANGE_OTHER_ITEM.equals(row.returnReasonCode);
            binding.btnSellReplacement.setVisibility(isExchange ? View.VISIBLE : View.GONE);
            binding.btnSellReplacement.setOnClickListener(v -> listener.onSellReplacementClick(row));
        }

        private String formatReason(ReportModels.ReturnDisplayRow row) {
            if (ReturnedGoodEntity.REASON_NON_FUNCTIONING.equals(row.returnReasonCode)) {
                return "Reason: Non-Functioning Product (Quarantined)";
            } else if (ReturnedGoodEntity.REASON_REFUND_NO_ISSUE.equals(row.returnReasonCode)) {
                return "Reason: No problem, just returned for a refund";
            } else if (ReturnedGoodEntity.REASON_EXCHANGE_OTHER_ITEM.equals(row.returnReasonCode)) {
                return "Reason: Bought this instead of a different item (Exchange)";
            } else {
                String custom = row.customReasonText != null ? row.customReasonText : "";
                return "Reason (Others): " + custom;
            }
        }
    }
}
