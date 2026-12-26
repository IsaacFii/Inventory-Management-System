package com.shopims.app.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;

import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.data.local.entity.SaleEntity;
import com.shopims.app.data.local.entity.SaleItemEntity;

import java.util.List;

/**
 * Database access methods for sales checkout, daily/weekly/monthly/annual reports, and CSV export.
 */
@Dao
public interface SalesDao {

    @Insert
    long insertSale(SaleEntity sale);

    @Insert
    long insertSaleItem(SaleItemEntity saleItem);

    @Query("UPDATE items SET stock_quantity = stock_quantity - :qty, updated_at = :now " +
            "WHERE item_id = :itemId AND stock_quantity >= :qty")
    int deductItemStock(long itemId, int qty, long now);

    /**
     * Atomic checkout transaction: deducts stock, inserts the sale header, and logs the line item.
     * Throws IllegalStateException if stock is insufficient so Room rolls everything back safely.
     */
    @Transaction
    default long recordSingleItemSaleAtomic(SaleEntity sale, SaleItemEntity lineItem) {
        int updated = deductItemStock(lineItem.itemId, lineItem.quantity, sale.saleTimestamp);
        if (updated == 0) {
            throw new IllegalStateException("Insufficient stock to complete this sale.");
        }
        long saleId = insertSale(sale);
        lineItem.saleId = saleId;
        insertSaleItem(lineItem);
        return saleId;
    }

    // --- Recent & Daily Sales Feeds (Staff Accountability: includes attendant name) ---

    @Query("SELECT s.sale_id, s.sale_timestamp, s.sale_date_iso, s.capture_mode, " +
            "u.full_name AS attendant_name, si.item_name_snapshot, si.quantity, " +
            "si.standard_unit_price, si.is_standard_price, si.actual_sold_unit_price, si.line_total " +
            "FROM sale_items si " +
            "INNER JOIN sales s ON si.sale_id = s.sale_id " +
            "INNER JOIN users u ON s.sold_by_user_id = u.user_id " +
            "ORDER BY s.sale_timestamp DESC LIMIT :limit")
    LiveData<List<ReportModels.SaleFeedRow>> observeRecentSales(int limit);

    @Query("SELECT s.sale_id, s.sale_timestamp, s.sale_date_iso, s.capture_mode, " +
            "u.full_name AS attendant_name, si.item_name_snapshot, si.quantity, " +
            "si.standard_unit_price, si.is_standard_price, si.actual_sold_unit_price, si.line_total " +
            "FROM sale_items si " +
            "INNER JOIN sales s ON si.sale_id = s.sale_id " +
            "INNER JOIN users u ON s.sold_by_user_id = u.user_id " +
            "WHERE s.sale_date_iso = :dateIso " +
            "ORDER BY s.sale_timestamp DESC")
    LiveData<List<ReportModels.SaleFeedRow>> observeSalesByDate(String dateIso);

    @Query("SELECT s.sale_id, s.sale_timestamp, s.sale_date_iso, s.capture_mode, " +
            "u.full_name AS attendant_name, si.item_name_snapshot, si.quantity, " +
            "si.standard_unit_price, si.is_standard_price, si.actual_sold_unit_price, si.line_total " +
            "FROM sale_items si " +
            "INNER JOIN sales s ON si.sale_id = s.sale_id " +
            "INNER JOIN users u ON s.sold_by_user_id = u.user_id " +
            "ORDER BY s.sale_timestamp DESC")
    List<ReportModels.SaleFeedRow> getAllSalesForExportSync();

    // --- Summaries (Daily, Weekly, Monthly, Yearly) ---

    @Query("SELECT COUNT(DISTINCT s.sale_id) AS tx_count, " +
            "COALESCE(SUM(si.quantity), 0) AS units_sold, " +
            "COALESCE(SUM(si.standard_unit_price * si.quantity), 0.0) AS standard_revenue, " +
            "COALESCE(SUM(si.line_total), 0.0) AS actual_revenue " +
            "FROM sales s LEFT JOIN sale_items si ON s.sale_id = si.sale_id " +
            "WHERE s.sale_date_iso = :dateIso")
    LiveData<ReportModels.SalesSummary> observeDailySummary(String dateIso);

    @Query("SELECT COUNT(DISTINCT s.sale_id) AS tx_count, " +
            "COALESCE(SUM(si.quantity), 0) AS units_sold, " +
            "COALESCE(SUM(si.standard_unit_price * si.quantity), 0.0) AS standard_revenue, " +
            "COALESCE(SUM(si.line_total), 0.0) AS actual_revenue " +
            "FROM sales s LEFT JOIN sale_items si ON s.sale_id = si.sale_id " +
            "WHERE s.sale_date_iso BETWEEN :startDateIso AND :endDateIso")
    LiveData<ReportModels.SalesSummary> observeRangeSummary(String startDateIso, String endDateIso);

    @Query("SELECT COUNT(DISTINCT s.sale_id) AS tx_count, " +
            "COALESCE(SUM(si.quantity), 0) AS units_sold, " +
            "COALESCE(SUM(si.standard_unit_price * si.quantity), 0.0) AS standard_revenue, " +
            "COALESCE(SUM(si.line_total), 0.0) AS actual_revenue " +
            "FROM sales s LEFT JOIN sale_items si ON s.sale_id = si.sale_id " +
            "WHERE s.sale_month = :monthIso")
    LiveData<ReportModels.SalesSummary> observeMonthlySummary(String monthIso);

    @Query("SELECT COUNT(DISTINCT s.sale_id) AS tx_count, " +
            "COALESCE(SUM(si.quantity), 0) AS units_sold, " +
            "COALESCE(SUM(si.standard_unit_price * si.quantity), 0.0) AS standard_revenue, " +
            "COALESCE(SUM(si.line_total), 0.0) AS actual_revenue " +
            "FROM sales s LEFT JOIN sale_items si ON s.sale_id = si.sale_id " +
            "WHERE s.sale_year = :year")
    LiveData<ReportModels.SalesSummary> observeYearlySummary(int year);

    // --- Monthly Top-Selling Items Leaderboard (Admin Only) ---

    @Query("SELECT si.item_id, si.item_name_snapshot, " +
            "SUM(si.quantity) AS units_sold, SUM(si.line_total) AS total_revenue " +
            "FROM sale_items si INNER JOIN sales s ON si.sale_id = s.sale_id " +
            "WHERE s.sale_month = :monthIso " +
            "GROUP BY si.item_id, si.item_name_snapshot " +
            "ORDER BY units_sold DESC, total_revenue DESC")
    LiveData<List<ReportModels.TopSellerRow>> observeMonthlyTopSellers(String monthIso);

    // --- End-of-Year Graph Aggregations (Admin Only) ---

    @Query("SELECT sale_month AS label, COALESCE(SUM(total_amount), 0.0) AS revenue, " +
            "COUNT(sale_id) AS txCount " +
            "FROM sales WHERE sale_year = :year " +
            "GROUP BY sale_month ORDER BY sale_month ASC")
    LiveData<List<ReportModels.MonthlyMetric>> observeAnnualMonthlyMetrics(int year);

    @Query("SELECT sale_quarter AS quarter, COALESCE(SUM(total_amount), 0.0) AS revenue, " +
            "COUNT(sale_id) AS txCount " +
            "FROM sales WHERE sale_year = :year " +
            "GROUP BY sale_quarter ORDER BY sale_quarter ASC")
    LiveData<List<ReportModels.QuarterlyMetric>> observeAnnualQuarterlyMetrics(int year);
}
