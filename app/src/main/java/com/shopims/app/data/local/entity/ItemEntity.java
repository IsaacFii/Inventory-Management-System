package com.shopims.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Represents a physical product in shop inventory.
 * Supports uncategorized items (nullable group_id/model_id) and look-alike product disambiguation.
 */
@Entity(
        tableName = "items",
        foreignKeys = {
                @ForeignKey(
                        entity = ItemGroupEntity.class,
                        parentColumns = "group_id",
                        childColumns = "group_id",
                        onDelete = ForeignKey.SET_NULL
                ),
                @ForeignKey(
                        entity = ItemModelEntity.class,
                        parentColumns = "model_id",
                        childColumns = "model_id",
                        onDelete = ForeignKey.SET_NULL
                )
        },
        indices = {
                @Index("group_id"),
                @Index("model_id"),
                @Index(value = "sku_code", unique = true)
        }
)
public class ItemEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "item_id")
    public long itemId;

    @NonNull
    @ColumnInfo(name = "sku_code")
    public String skuCode = "";

    @NonNull
    @ColumnInfo(name = "item_name")
    public String itemName = "";

    // Null means this item is standalone / Uncategorized.
    @Nullable
    @ColumnInfo(name = "group_id")
    public Long groupId;

    // Null means no model under the selected group.
    @Nullable
    @ColumnInfo(name = "model_id")
    public Long modelId;

    // Mandatory standard price: validated to be strictly > 0.0 before insert/update.
    @ColumnInfo(name = "standard_price")
    public double standardPrice;

    @ColumnInfo(name = "stock_quantity")
    public int stockQuantity;

    // Shared tag linking visually identical products (e.g., "Adapter-Black-Box").
    @Nullable
    @ColumnInfo(name = "look_alike_group_tag")
    public String lookAlikeGroupTag;

    // Plain-language clue for staff (e.g., "Check 24V label on back sticker").
    @Nullable
    @ColumnInfo(name = "distinguishing_note")
    public String distinguishingNote;

    // Local file path to optional reference thumbnail photo.
    @Nullable
    @ColumnInfo(name = "image_path")
    public String imagePath;

    @ColumnInfo(name = "updated_at")
    public long updatedAt;

    public boolean hasLookAlikeTag() {
        return lookAlikeGroupTag != null && !lookAlikeGroupTag.trim().isEmpty();
    }
}
