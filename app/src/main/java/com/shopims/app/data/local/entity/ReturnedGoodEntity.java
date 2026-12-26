package com.shopims.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Quarantine record for returned products.
 * Returned items are logged here first so defective goods never silently corrupt active inventory.
 */
@Entity(
        tableName = "returned_goods",
        foreignKeys = {
                @ForeignKey(
                        entity = SaleEntity.class,
                        parentColumns = "sale_id",
                        childColumns = "sale_id",
                        onDelete = ForeignKey.SET_NULL
                ),
                @ForeignKey(
                        entity = ItemEntity.class,
                        parentColumns = "item_id",
                        childColumns = "item_id",
                        onDelete = ForeignKey.RESTRICT
                ),
                @ForeignKey(
                        entity = UserEntity.class,
                        parentColumns = "user_id",
                        childColumns = "processed_by_user_id",
                        onDelete = ForeignKey.RESTRICT
                )
        },
        indices = {
                @Index("sale_id"),
                @Index("item_id"),
                @Index("processed_by_user_id")
        }
)
public class ReturnedGoodEntity {

    public static final String REASON_NON_FUNCTIONING = "NON_FUNCTIONING";
    public static final String REASON_REFUND_NO_ISSUE = "REFUND_NO_ISSUE";
    public static final String REASON_EXCHANGE_OTHER_ITEM = "EXCHANGE_OTHER_ITEM";
    public static final String REASON_OTHERS = "OTHERS";

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "return_id")
    public long returnId;

    // Optional reference to the original sale receipt.
    @Nullable
    @ColumnInfo(name = "sale_id")
    public Long saleId;

    @ColumnInfo(name = "item_id")
    public long itemId;

    @ColumnInfo(name = "quantity")
    public int quantity;

    @NonNull
    @ColumnInfo(name = "return_reason_code")
    public String returnReasonCode = REASON_REFUND_NO_ISSUE;

    // Required when returnReasonCode is REASON_OTHERS.
    @Nullable
    @ColumnInfo(name = "custom_reason_text")
    public String customReasonText;

    // Automatically true for NON_FUNCTIONING products; blocks restocking.
    @ColumnInfo(name = "is_flagged_defective")
    public boolean isFlaggedDefective;

    // True once the item has been safely added back into active inventory stock.
    @ColumnInfo(name = "restocked_to_inventory")
    public boolean restockedToInventory;

    @ColumnInfo(name = "processed_by_user_id")
    public long processedByUserId;

    @ColumnInfo(name = "returned_at")
    public long returnedAt;
}
