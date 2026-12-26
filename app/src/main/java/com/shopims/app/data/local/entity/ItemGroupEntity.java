package com.shopims.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Top-level product category (e.g., "Electronics", "Chargers", "Beverages").
 * Groups are optional for items so standalone/uncategorized products work cleanly.
 */
@Entity(
        tableName = "item_groups",
        indices = {@Index(value = "group_name", unique = true)}
)
public class ItemGroupEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "group_id")
    public long groupId;

    @NonNull
    @ColumnInfo(name = "group_name")
    public String groupName = "";

    @Nullable
    @ColumnInfo(name = "description")
    public String description;

    // Optional default price used to auto-fill the standard price box when adding items.
    @Nullable
    @ColumnInfo(name = "default_standard_price")
    public Double defaultStandardPrice;

    @ColumnInfo(name = "created_at")
    public long createdAt;

    @NonNull
    @Override
    public String toString() {
        // Used by dropdown Spinners to display a clean label.
        return groupName;
    }
}
