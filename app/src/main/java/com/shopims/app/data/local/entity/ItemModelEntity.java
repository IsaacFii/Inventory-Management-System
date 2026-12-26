package com.shopims.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Sub-classification belonging to a specific ItemGroup (e.g., Group "Chargers" -> Model "USB-C 65W").
 */
@Entity(
        tableName = "item_models",
        foreignKeys = {
                @ForeignKey(
                        entity = ItemGroupEntity.class,
                        parentColumns = "group_id",
                        childColumns = "group_id",
                        onDelete = ForeignKey.CASCADE
                )
        },
        indices = {@Index("group_id")}
)
public class ItemModelEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "model_id")
    public long modelId;

    @ColumnInfo(name = "group_id")
    public long groupId;

    @NonNull
    @ColumnInfo(name = "model_name")
    public String modelName = "";

    // Overrides group default price if configured for this specific model.
    @Nullable
    @ColumnInfo(name = "default_standard_price")
    public Double defaultStandardPrice;

    @ColumnInfo(name = "created_at")
    public long createdAt;

    @NonNull
    @Override
    public String toString() {
        return modelName;
    }
}
