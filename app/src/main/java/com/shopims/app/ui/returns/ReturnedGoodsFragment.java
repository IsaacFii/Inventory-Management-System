package com.shopims.app.ui.returns;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.shopims.app.R;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.data.repository.ReturnRepository;
import com.shopims.app.databinding.FragmentReturnedGoodsBinding;
import com.shopims.app.ui.sales.QuickSellHasteActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * Returned Goods Quarantine & History screen:
 * - Prominent button to Log a Return
 * - Filter chips: All, Defective, Pending Review, Restocked
 * - One-tap 'Re-Add to Original Category' and 'Sell Replacement Item' shortcuts
 */
public class ReturnedGoodsFragment extends Fragment {

    private FragmentReturnedGoodsBinding binding;
    private ReturnViewModel viewModel;
    private ReturnAdapter adapter;
    private final List<ReportModels.ReturnDisplayRow> fullList = new ArrayList<>();
    private int currentFilterChipId = R.id.chipReturnAll;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentReturnedGoodsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(ReturnViewModel.class);

        adapter = new ReturnAdapter(new ReturnAdapter.ReturnActionListener() {
            @Override
            public void onReAddStockClick(ReportModels.ReturnDisplayRow row) {
                viewModel.getRepository().restockQuarantinedReturn(
                        row.returnId,
                        row.itemId,
                        row.quantity,
                        new ReturnRepository.ReturnCallback() {
                            @Override
                            public void onSuccess(long returnId, boolean restocked) {
                                if (!isAdded()) return;
                                requireActivity().runOnUiThread(() -> Toast.makeText(
                                        requireContext(),
                                        "Re-added " + row.quantity + " unit(s) back to original category stock.",
                                        Toast.LENGTH_SHORT
                                ).show());
                            }

                            @Override
                            public void onError(String message) {
                                if (!isAdded()) return;
                                requireActivity().runOnUiThread(() ->
                                        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show());
                            }
                        }
                );
            }

            @Override
            public void onSellReplacementClick(ReportModels.ReturnDisplayRow row) {
                startActivity(new Intent(requireContext(), QuickSellHasteActivity.class));
            }
        });

        binding.rvReturns.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvReturns.setAdapter(adapter);

        binding.btnLogReturn.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), LogReturnActivity.class)));

        binding.chipGroupReturnFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                currentFilterChipId = checkedIds.get(0);
                applyFilter();
            }
        });

        viewModel.getAllReturns().observe(getViewLifecycleOwner(), rows -> {
            fullList.clear();
            if (rows != null) fullList.addAll(rows);
            applyFilter();
        });
    }

    private void applyFilter() {
        List<ReportModels.ReturnDisplayRow> filtered = new ArrayList<>();
        for (ReportModels.ReturnDisplayRow row : fullList) {
            if (currentFilterChipId == R.id.chipReturnDefective) {
                if (row.isFlaggedDefective) filtered.add(row);
            } else if (currentFilterChipId == R.id.chipReturnPending) {
                if (!row.isFlaggedDefective && !row.restockedToInventory) filtered.add(row);
            } else if (currentFilterChipId == R.id.chipReturnRestocked) {
                if (row.restockedToInventory) filtered.add(row);
            } else {
                filtered.add(row);
            }
        }
        adapter.submitList(filtered);
        binding.tvEmptyReturns.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
