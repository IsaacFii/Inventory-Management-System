package com.shopims.app.data.local.entity;

import androidx.room.ColumnInfo;

/**
 * Simple read-only projection classes returned by Room JOIN and GROUP BY queries.
 * Grouping them in one file keeps the codebase compact and easy for beginners to browse.
 */
public final class ReportModels {

    private ReportModels() {
    }

    /**
     * Enriched inventory row showing item fields alongside its optional group and model names.
     */
    public static class ItemDisplayRow {
        @ColumnInfo(name = "item_id")
        public long itemId;
        @ColumnInfo(name = "sku_code")
        public String skuCode;
        @ColumnInfo(name = "item_name")
        public String itemName;
        @ColumnInfo(name = "group_id")
        public Long groupId;
        @ColumnInfo(name = "group_name")
        public String groupName;
        @ColumnInfo(name = "model_id")
        public Long modelId;
        @ColumnInfo(name = "model_name")
        public String modelName;
        @ColumnInfo(name = "standard_price")
        public double standardPrice;
        @ColumnInfo(name = "stock_quantity")
        public int stockQuantity;
        @ColumnInfo(name = "look_alike_group_tag")
        public String lookAlikeGroupTag;
        @ColumnInfo(name = "distinguishing_note")
        public String distinguishingNote;
        @ColumnInfo(name = "image_path")
        public String imagePath;
    }

    /**
     * Sale line item combined with sale header info and attending staff member's name.
     */
    public static class SaleFeedRow {
        @ColumnInfo(name = "sale_id")
        public long saleId;
        @ColumnInfo(name = "sale_timestamp")
        public long saleTimestamp;
        @ColumnInfo(name = "sale_date_iso")
        public String saleDateIso;
        @ColumnInfo(name = "capture_mode")
        public String captureMode;
        @ColumnInfo(name = "attendant_name")
        public String attendantName;
        @ColumnInfo(name = "item_name_snapshot")
        public String itemNameSnapshot;
        @ColumnInfo(name = "quantity")
        public int quantity;
        @ColumnInfo(name = "standard_unit_price")
        public double standardUnitPrice;
        @ColumnInfo(name = "is_standard_price")
        public boolean isStandardPrice;
        @ColumnInfo(name = "actual_sold_unit_price")
        public double actualSoldUnitPrice;
        @ColumnInfo(name = "line_total")
        public double lineTotal;
    }

    /**
     * Summary totals for Daily, Weekly, Monthly, or Yearly cards.
     */
    public static class SalesSummary {
        @ColumnInfo(name = "tx_count")
        public int txCount;
        @ColumnInfo(name = "units_sold")
        public int unitsSold;
        @ColumnInfo(name = "standard_revenue")
        public double standardRevenue;
        @ColumnInfo(name = "actual_revenue")
        public double actualRevenue;

        public double getDiscountVariance() {
            return standardRevenue - actualRevenue;
        }
    }

    /**
     * Ranked top-selling product row for Monthly analytics.
     */
    public static class TopSellerRow {
        @ColumnInfo(name = "item_id")
        public long itemId;
        @ColumnInfo(name = "item_name_snapshot")
        public String itemName;
        @ColumnInfo(name = "units_sold")
        public int unitsSold;
        @ColumnInfo(name = "total_revenue")
        public double totalRevenue;
    }

    /**
     * Monthly revenue and transaction count for the End-of-Year Busiest Months bar chart.
     */
    public static class MonthlyMetric {
        @ColumnInfo(name = "label")
        public String label;
        @ColumnInfo(name = "revenue")
        public double revenue;
        @ColumnInfo(name = "txCount")
        public int txCount;
    }

    /**
     * Quarterly net revenue (Q1-Q4) for the End-of-Year Profitability chart.
     */
    public static class QuarterlyMetric {
        @ColumnInfo(name = "quarter")
        public int quarter;
        @ColumnInfo(name = "revenue")
        public double revenue;
        @ColumnInfo(name = "txCount")
        public int txCount;
    }

    /**
     * Returned goods list item enriched with product name, group name, and staff name.
     */
    public static class ReturnDisplayRow {
        @ColumnInfo(name = "return_id")
        public long returnId;
        @ColumnInfo(name = "sale_id")
        public Long saleId;
        @ColumnInfo(name = "item_id")
        public long itemId;
        @ColumnInfo(name = "item_name")
        public String itemName;
        @ColumnInfo(name = "group_name")
        public String groupName;
        @ColumnInfo(name = "quantity")
        public int quantity;
        @ColumnInfo(name = "return_reason_code")
        public String returnReasonCode;
        @ColumnInfo(name = "custom_reason_text")
        public String customReasonText;
        @ColumnInfo(name = "is_flagged_defective")
        public boolean isFlaggedDefective;
        @ColumnInfo(name = "restocked_to_inventory")
        public boolean restockedToInventory;
        @ColumnInfo(name = "processed_by_name")
        public String processedByName;
        @ColumnInfo(name = "returned_at")
        public long returnedAt;
    }
}
