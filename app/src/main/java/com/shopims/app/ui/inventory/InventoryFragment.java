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
import androidx.appcompat.app.AlertDialog;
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
 * Inventory catalog screen filterable by constant Categories and conditional Models
 * (model filter appears only when the selected category has more than one model).
 * Tapping an item edits it; tapping "Sell" launches checkout; tapping delete removes it.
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

            @Override
            public void onDeleteClick(ReportModels.ItemDisplayRow row) {
                confirmRemoveItem(row);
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

    private void confirmRemoveItem(ReportModels.ItemDisplayRow row) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Remove Item from Catalog")
                .setMessage("Remove \"" + row.itemName + "\" from your inventory catalog? This cannot be undone.")
                .setPositiveButton("Remove", (dialog, which) ->
                        viewModel.getRepository().deleteItemById(row.itemId, new InventoryRepository.ResultCallback<Void>() {
                            @Override
                            public void onSuccess(Void unused) {
                                if (!isAdded()) return;
                                requireActivity().runOnUiThread(() ->
                                        Toast.makeText(requireContext(), "Removed \"" + row.itemName + "\" from catalog.", Toast.LENGTH_SHORT).show());
                            }

                            @Override
                            public void onError(String message) {
                                if (!isAdded()) return;
                                requireActivity().runOnUiThread(() ->
                                        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show());
                            }
                        }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void setupGroupSpinner() {
        List<String> labels = new ArrayList<>();
        labels.add("All Categories");
        labels.add("Uncategorized Only");
        int selectionIndex = 0;
        if (selectedGroupFilter == InventoryViewModel.FILTER_UNCATEGORIZED) {
            selectionIndex = 1;
        }
        for (int i = 0; i < allGroups.size(); i++) {
            ItemGroupEntity g = allGroups.get(i);
            labels.add(g.groupName);
            if (g.groupId == selectedGroupFilter) {
                selectionIndex = i + 2;
            }
        }

        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                labels
        );
        binding.spFilterGroup.setOnItemSelectedListener(null);
        binding.spFilterGroup.setAdapter(spinnerAdapter);
        binding.spFilterGroup.setSelection(selectionIndex, false);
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
        setupModelSpinner();
    }

    /**
     * Categories remain constant, while the model filter only comes into play when
     * the selected category has more than one model.
     */
    private void setupModelSpinner() {
        visibleModels.clear();
        if (selectedGroupFilter > 0) {
            for (ItemModelEntity model : allModels) {
                if (model.groupId == selectedGroupFilter) {
                    visibleModels.add(model);
                }
            }
        }

        if (!InventoryRepository.shouldShowModelsForCategory(visibleModels.size())) {
            binding.spFilterModel.setVisibility(View.GONE);
            binding.spFilterModel.setOnItemSelectedListener(null);
            if (selectedModelId != null) {
                selectedModelId = null;
                viewModel.setFilter(selectedGroupFilter, null);
            }
            return;
        }

        binding.spFilterModel.setVisibility(View.VISIBLE);
        List<String> labels = new ArrayList<>();
        labels.add("All Models");
        int selectionIndex = 0;
        for (int i = 0; i < visibleModels.size(); i++) {
            ItemModelEntity model = visibleModels.get(i);
            labels.add(model.modelName);
            if (selectedModelId != null && model.modelId == selectedModelId) {
                selectionIndex = i + 1;
            }
        }

        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                labels
        );
        binding.spFilterModel.setOnItemSelectedListener(null);
        binding.spFilterModel.setAdapter(spinnerAdapter);
        binding.spFilterModel.setSelection(selectionIndex, false);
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
