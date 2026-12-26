package com.shopims.app.ui.inventory;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.ItemGroupEntity;
import com.shopims.app.data.local.entity.ItemModelEntity;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.data.repository.InventoryRepository;

import java.util.List;

/**
 * ViewModel for InventoryFragment supporting reactive filtering by
 * All Items, Uncategorized, specific Group, or specific Model.
 */
public class InventoryViewModel extends AndroidViewModel {

    public static final long FILTER_ALL = -1L;
    public static final long FILTER_UNCATEGORIZED = -2L;

    private static class FilterState {
        final long groupFilter;
        final Long modelId;

        FilterState(long groupFilter, Long modelId) {
            this.groupFilter = groupFilter;
            this.modelId = modelId;
        }
    }

    private final InventoryRepository repository;
    private final MutableLiveData<FilterState> filterState = new MutableLiveData<>(new FilterState(FILTER_ALL, null));
    private final LiveData<List<ReportModels.ItemDisplayRow>> filteredItems;

    public InventoryViewModel(@NonNull Application application) {
        super(application);
        this.repository = ((ShopImsApplication) application).getInventoryRepository();
        this.filteredItems = Transformations.switchMap(filterState, state -> {
            if (state.modelId != null && state.modelId > 0) {
                return repository.observeItemsByModel(state.modelId);
            } else if (state.groupFilter == FILTER_UNCATEGORIZED) {
                return repository.observeUncategorizedItems();
            } else if (state.groupFilter > 0) {
                return repository.observeItemsByGroup(state.groupFilter);
            } else {
                return repository.observeAllItems();
            }
        });
    }

    public LiveData<List<ReportModels.ItemDisplayRow>> getFilteredItems() {
        return filteredItems;
    }

    public LiveData<List<ItemGroupEntity>> observeAllGroups() {
        return repository.observeAllGroups();
    }

    public LiveData<List<ItemModelEntity>> observeAllModels() {
        return repository.observeAllModels();
    }

    public void setFilter(long groupFilter, Long modelId) {
        filterState.setValue(new FilterState(groupFilter, modelId));
    }

    public InventoryRepository getRepository() {
        return repository;
    }
}
