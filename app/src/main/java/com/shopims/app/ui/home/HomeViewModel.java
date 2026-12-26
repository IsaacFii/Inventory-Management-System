package com.shopims.app.ui.home;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.data.repository.InventoryRepository;
import com.shopims.app.data.repository.ReturnRepository;
import com.shopims.app.data.repository.SalesRepository;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * ViewModel for the Home / Quick-Sell Dashboard.
 * Exposes recent sales (with staff attribution), today's metrics, and alert counts.
 */
public class HomeViewModel extends AndroidViewModel {

    private final SalesRepository salesRepository;
    private final InventoryRepository inventoryRepository;
    private final ReturnRepository returnRepository;

    private final LiveData<List<ReportModels.SaleFeedRow>> recentSales;
    private final LiveData<ReportModels.SalesSummary> todaySummary;
    private final LiveData<Integer> lowStockCount;
    private final LiveData<Integer> defectiveReturnsCount;

    public HomeViewModel(@NonNull Application application) {
        super(application);
        ShopImsApplication app = (ShopImsApplication) application;
        this.salesRepository = app.getSalesRepository();
        this.inventoryRepository = app.getInventoryRepository();
        this.returnRepository = app.getReturnRepository();

        String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        this.recentSales = salesRepository.observeRecentSales(25);
        this.todaySummary = salesRepository.observeDailySummary(todayIso);
        this.lowStockCount = inventoryRepository.observeLowStockCount(3);
        this.defectiveReturnsCount = returnRepository.observeDefectiveCount();
    }

    public LiveData<List<ReportModels.SaleFeedRow>> getRecentSales() {
        return recentSales;
    }

    public LiveData<ReportModels.SalesSummary> getTodaySummary() {
        return todaySummary;
    }

    public LiveData<Integer> getLowStockCount() {
        return lowStockCount;
    }

    public LiveData<Integer> getDefectiveReturnsCount() {
        return defectiveReturnsCount;
    }

    public InventoryRepository getInventoryRepository() {
        return inventoryRepository;
    }
}
