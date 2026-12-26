package com.shopims.app.ui.inventory;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.shopims.app.data.local.entity.ItemEntity;
import com.shopims.app.data.local.entity.ItemGroupEntity;
import com.shopims.app.data.local.entity.ItemModelEntity;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.data.local.entity.SaleEntity;
import com.shopims.app.data.repository.InventoryRepository;
import com.shopims.app.databinding.FragmentInventoryBinding;
import com.shopims.app.ui.sales.CheckoutBottomSheet;

import java.util.ArrayList;
import java.util.List;

/**
 * Inventory catalog screen filterable by All, Uncategorized, Group, or Model.
 * Tapping an item edits it; tapping "Sell" launches checkout (with look-alike protection).
 */
public class InventoryFragment extends Fragment {

    private FragmentInventoryBinding binding;
    private InventoryViewModel viewModel;
    private InventoryAdapter adapter;

    private final List<ItemGroupEntity> allGroups = new ArrayList<>();
    private final List<ItemModelEntity> allModels = new ArrayList<>();
    private final List<ItemModelEntity> visibleModels = new ArrayList<>();

    private long selectedGroupFilter = InventoryViewModel.FILTER_ALL;
    private Long selectedModelId = null;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentInventoryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(InventoryViewModel.class);

        adapter = new InventoryAdapter(new InventoryAdapter.ItemClickListener() {
            @Override
            public void onItemClick(ReportModels.ItemDisplayRow row) {
                Intent intent = new Intent(requireContext(), AddEditItemActivity.class);
                intent.putExtra(AddEditItemActivity.EXTRA_ITEM_ID, row.itemId);
                startActivity(intent);
            }

            @Override
            public void onQuickSellClick(ReportModels.ItemDisplayRow row) {
                handleSellRequest(row);
            }
        });

        binding.rvInventory.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvInventory.setAdapter(adapter);

        binding.fabAddItem.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AddEditItemActivity.class)));

        viewModel.getFilteredItems().observe(getViewLifecycleOwner(), rows -> {
            adapter.submitList(rows);
            boolean empty = rows == null || rows.isEmpty();
            binding.tvEmptyInventory.setVisibility(empty ? View.VISIBLE : View.GONE);
        });

        viewModel.observeAllGroups().observe(getViewLifecycleOwner(), groups -> {
            allGroups.clear();
            if (groups != null) allGroups.addAll(groups);
            setupGroupSpinner();
        });

        viewModel.observeAllModels().observe(getViewLifecycleOwner(), models -> {
            allModels.clear();
            if (models != null) allModels.addAll(models);
            setupModelSpinner();
        });
    }

    private void setupGroupSpinner() {
        List<String> labels = new ArrayList<>();
        labels.add("All Categories");
        labels.add("Uncategorized Only");
        for (ItemGroupEntity g : allGroups) {
            labels.add(g.groupName);
        }

        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                labels
        );
        binding.spFilterGroup.setAdapter(spinnerAdapter);
        binding.spFilterGroup.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == 0) {
                    selectedGroupFilter = InventoryViewModel.FILTER_ALL;
                } else if (position == 1) {
                    selectedGroupFilter = InventoryViewModel.FILTER_UNCATEGORIZED;
                } else {
                    selectedGroupFilter = allGroups.get(position - 2).groupId;
                }
                selectedModelId = null;
                setupModelSpinner();
                viewModel.setFilter(selectedGroupFilter, null);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void setupModelSpinner() {
        visibleModels.clear();
        List<String> labels = new ArrayList<>();
        labels.add("All Models");

        for (ItemModelEntity model : allModels) {
            if (selectedGroupFilter <= 0 || model.groupId == selectedGroupFilter) {
                visibleModels.add(model);
                labels.add(model.modelName);
            }
        }

        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                labels
        );
        binding.spFilterModel.setAdapter(spinnerAdapter);
        binding.spFilterModel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == 0) {
                    selectedModelId = null;
                } else {
                    selectedModelId = visibleModels.get(position - 1).modelId;
                }
                viewModel.setFilter(selectedGroupFilter, selectedModelId);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void handleSellRequest(ReportModels.ItemDisplayRow row) {
        viewModel.getRepository().loadItemById(row.itemId, new InventoryRepository.ResultCallback<ItemEntity>() {
            @Override
            public void onSuccess(ItemEntity item) {
                if (!isAdded()) return;
                if (item.hasLookAlikeTag()) {
                    // Protect staff from picking the wrong visually identical twin.
                    viewModel.getRepository().findLookAlikeTwins(item, new InventoryRepository.ResultCallback<List<ItemEntity>>() {
                        @Override
                        public void onSuccess(List<ItemEntity> twins) {
                            if (!isAdded()) return;
                            requireActivity().runOnUiThread(() -> {
                                if (twins.size() > 1) {
                                    LookAlikeDisambiguationDialog.show(requireContext(), twins, selected ->
                                            CheckoutBottomSheet.newInstance(selected.itemId, SaleEntity.MODE_MANUAL)
                                                    .show(getParentFragmentManager(), "checkout_sheet"));
                                } else {
                                    CheckoutBottomSheet.newInstance(item.itemId, SaleEntity.MODE_MANUAL)
                                            .show(getParentFragmentManager(), "checkout_sheet");
                                }
                            });
                        }

                        @Override
                        public void onError(String message) {
                        }
                    });
                } else {
                    requireActivity().runOnUiThread(() ->
                            CheckoutBottomSheet.newInstance(item.itemId, SaleEntity.MODE_MANUAL)
                                    .show(getParentFragmentManager(), "checkout_sheet"));
                }
            }

            @Override
            public void onError(String message) {
                if (isAdded()) {
                    requireActivity().runOnUiThread(() ->
                            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show());
                }
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
