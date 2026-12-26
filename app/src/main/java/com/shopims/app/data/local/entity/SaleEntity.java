package com.shopims.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Header record for every completed sale.
 * Pre-computed date/month/year/quarter columns make analytics queries instant even offline.
 */
@Entity(
        tableName = "sales",
        foreignKeys = {
                @ForeignKey(
                        entity = UserEntity.class,
                        parentColumns = "user_id",
                        childColumns = "sold_by_user_id",
                        onDelete = ForeignKey.RESTRICT
                )
        },
        indices = {
                @Index("sold_by_user_id"),
                @Index("sale_date_iso"),
                @Index("sale_month"),
                @Index("sale_year")
        }
)
public class SaleEntity {

    public static final String MODE_MANUAL = "MANUAL";
    public static final String MODE_CAMERA_HASTE = "CAMERA_HASTE";

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "sale_id")
    public long saleId;

    // Links to the exact staff member who attended the sale for full transparency.
    @ColumnInfo(name = "sold_by_user_id")
    public long soldByUserId;

    @ColumnInfo(name = "sale_timestamp")
    public long saleTimestamp;

    // Format: "YYYY-MM-DD" (e.g., "2026-12-26")
    @NonNull
    @ColumnInfo(name = "sale_date_iso")
    public String saleDateIso = "";

    // Format: "YYYY-MM" (e.g., "2026-12")
    @NonNull
    @ColumnInfo(name = "sale_month")
    public String saleMonth = "";

    @ColumnInfo(name = "sale_year")
    public int saleYear;

    // Quarter 1..4 (Jan-Mar = 1, Apr-Jun = 2, Jul-Sep = 3, Oct-Dec = 4)
    @ColumnInfo(name = "sale_quarter")
    public int saleQuarter;

    @ColumnInfo(name = "total_amount")
    public double totalAmount;

    @NonNull
    @ColumnInfo(name = "capture_mode")
    public String captureMode = MODE_MANUAL;
}
