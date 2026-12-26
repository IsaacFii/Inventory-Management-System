package com.shopims.app.data.repository;

import androidx.lifecycle.LiveData;

import com.shopims.app.data.local.AppDatabase;
import com.shopims.app.data.local.dao.SalesDao;
import com.shopims.app.data.local.entity.ItemEntity;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.data.local.entity.SaleEntity;
import com.shopims.app.data.local.entity.SaleItemEntity;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Handles checkout calculations, atomic stock deduction, and Daily/Weekly/Monthly/Annual reports.
 */
public class SalesRepository {

    public interface SaleCallback {
        void onSaleRecorded(long saleId, double totalAmount, int quantity, String itemName);
        void onError(String message);
    }

    private final SalesDao salesDao;

    public SalesRepository(AppDatabase db) {
        this.salesDao = db.salesDao();
    }

    /**
     * Helper method for calculating line total (kept public & static for clean unit testing).
     */
    public static double calculateLineTotal(
            double standardPrice,
            boolean isStandardPrice,
            double customUnitPrice,
            int quantity
    ) {
        double unitPrice = isStandardPrice ? standardPrice : customUnitPrice;
        return unitPrice * quantity;
    }

    /**
     * Records a single-item checkout atomically (deducts stock + inserts sale + inserts sale_item).
     */
    public void recordSale(
            ItemEntity item,
            int quantity,
            boolean isStandardPrice,
            double customUnitPrice,
            long attendingUserId,
            String captureMode,
            SaleCallback callback
    ) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            if (item == null) {
                callback.onError("No product selected.");
                return;
            }
            if (quantity <= 0) {
                callback.onError("Quantity must be at least 1.");
                return;
            }
            double soldUnitPrice = isStandardPrice ? item.standardPrice : customUnitPrice;
            if (soldUnitPrice <= 0.0) {
                callback.onError("Sold unit price must be greater than 0.00.");
                return;
            }

            long now = System.currentTimeMillis();
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(now);

            SimpleDateFormat dateFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            SimpleDateFormat monthFmt = new SimpleDateFormat("yyyy-MM", Locale.US);
            Date dateObj = cal.getTime();

            int year = cal.get(Calendar.YEAR);
            int monthZeroBased = cal.get(Calendar.MONTH); // 0..11
            int quarter = (monthZeroBased / 3) + 1;       // 1..4
            double lineTotal = soldUnitPrice * quantity;

            SaleEntity sale = new SaleEntity();
            sale.soldByUserId = attendingUserId;
            sale.saleTimestamp = now;
            sale.saleDateIso = dateFmt.format(dateObj);
            sale.saleMonth = monthFmt.format(dateObj);
            sale.saleYear = year;
            sale.saleQuarter = quarter;
            sale.totalAmount = lineTotal;
            sale.captureMode = captureMode;

            SaleItemEntity lineItem = new SaleItemEntity();
            lineItem.itemId = item.itemId;
            lineItem.itemNameSnapshot = item.itemName;
            lineItem.quantity = quantity;
            lineItem.standardUnitPrice = item.standardPrice;
            lineItem.isStandardPrice = isStandardPrice;
            lineItem.actualSoldUnitPrice = soldUnitPrice;
            lineItem.lineTotal = lineTotal;

            try {
                long saleId = salesDao.recordSingleItemSaleAtomic(sale, lineItem);
                callback.onSaleRecorded(saleId, lineTotal, quantity, item.itemName);
            } catch (Exception e) {
                callback.onError(e.getMessage() != null ? e.getMessage() : "Could not record sale.");
            }
        });
    }

    // --- LiveData Queries for Dashboard & Analytics ---

    public LiveData<List<ReportModels.SaleFeedRow>> observeRecentSales(int limit) {
        return salesDao.observeRecentSales(limit);
    }

    public LiveData<List<ReportModels.SaleFeedRow>> observeSalesByDate(String dateIso) {
        return salesDao.observeSalesByDate(dateIso);
    }

    public LiveData<ReportModels.SalesSummary> observeDailySummary(String dateIso) {
        return salesDao.observeDailySummary(dateIso);
    }

    public LiveData<ReportModels.SalesSummary> observeRangeSummary(String startIso, String endIso) {
        return salesDao.observeRangeSummary(startIso, endIso);
    }

    public LiveData<ReportModels.SalesSummary> observeMonthlySummary(String monthIso) {
        return salesDao.observeMonthlySummary(monthIso);
    }

    public LiveData<ReportModels.SalesSummary> observeYearlySummary(int year) {
        return salesDao.observeYearlySummary(year);
    }

    public LiveData<List<ReportModels.TopSellerRow>> observeMonthlyTopSellers(String monthIso) {
        return salesDao.observeMonthlyTopSellers(monthIso);
    }

    public LiveData<List<ReportModels.MonthlyMetric>> observeAnnualMonthlyMetrics(int year) {
        return salesDao.observeAnnualMonthlyMetrics(year);
    }

    public LiveData<List<ReportModels.QuarterlyMetric>> observeAnnualQuarterlyMetrics(int year) {
        return salesDao.observeAnnualQuarterlyMetrics(year);
    }

    public List<ReportModels.SaleFeedRow> getAllSalesForExportSync() {
        return salesDao.getAllSalesForExportSync();
    }
}
