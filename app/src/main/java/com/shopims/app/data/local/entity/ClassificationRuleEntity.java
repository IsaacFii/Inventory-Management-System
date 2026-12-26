package com.shopims.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Knowledge-base rule used by SmartClassifier to map scanned OCR text to a Group, Model, or Item.
 * Auto-updated whenever inventory items are added, edited, or deleted.
 */
@Entity(
        tableName = "classification_rules",
        foreignKeys = {
                @ForeignKey(
                        entity = ItemGroupEntity.class,
                        parentColumns = "group_id",
                        childColumns = "target_group_id",
                        onDelete = ForeignKey.SET_NULL
                ),
                @ForeignKey(
                        entity = ItemModelEntity.class,
                        parentColumns = "model_id",
                        childColumns = "target_model_id",
                        onDelete = ForeignKey.SET_NULL
                ),
                @ForeignKey(
                        entity = ItemEntity.class,
                        parentColumns = "item_id",
                        childColumns = "linked_item_id",
                        onDelete = ForeignKey.CASCADE
                )
        },
        indices = {
                @Index("target_group_id"),
                @Index("target_model_id"),
                @Index("linked_item_id")
        }
)
public class ClassificationRuleEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "rule_id")
    public long ruleId;

    @NonNull
    @ColumnInfo(name = "keyword_pattern")
    public String keywordPattern = "";

    @Nullable
    @ColumnInfo(name = "target_group_id")
    public Long targetGroupId;

    @Nullable
    @ColumnInfo(name = "target_model_id")
    public Long targetModelId;

    @Nullable
    @ColumnInfo(name = "linked_item_id")
    public Long linkedItemId;

    // Higher priority wins when multiple keywords appear on the same product label.
    @ColumnInfo(name = "priority")
    public int priority;
}
