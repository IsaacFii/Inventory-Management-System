package com.shopims.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Line item belonging to a sale.
 * Audits whether standard price was used or overridden with a custom discounted price.
 */
@Entity(
        tableName = "sale_items",
        foreignKeys = {
                @ForeignKey(
                        entity = SaleEntity.class,
                        parentColumns = "sale_id",
                        childColumns = "sale_id",
                        onDelete = ForeignKey.CASCADE
                ),
                @ForeignKey(
                        entity = ItemEntity.class,
                        parentColumns = "item_id",
                        childColumns = "item_id",
                        onDelete = ForeignKey.RESTRICT
                )
        },
        indices = {
                @Index("sale_id"),
                @Index("item_id")
        }
)
public class SaleItemEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "sale_item_id")
    public long saleItemId;

    @ColumnInfo(name = "sale_id")
    public long saleId;

    @ColumnInfo(name = "item_id")
    public long itemId;

    // Snapshot preserves item name in sales history even if item is later renamed.
    @NonNull
    @ColumnInfo(name = "item_name_snapshot")
    public String itemNameSnapshot = "";

    @ColumnInfo(name = "quantity")
    public int quantity;

    @ColumnInfo(name = "standard_unit_price")
    public double standardUnitPrice;

    // True when "Sold at Standard Price?" checkbox stayed checked.
    @ColumnInfo(name = "is_standard_price")
    public boolean isStandardPrice;

    // Equals standardUnitPrice when checkbox is checked, or the discounted price when unchecked.
    @ColumnInfo(name = "actual_sold_unit_price")
    public double actualSoldUnitPrice;

    // Calculated as actualSoldUnitPrice * quantity.
    @ColumnInfo(name = "line_total")
    public double lineTotal;
}
