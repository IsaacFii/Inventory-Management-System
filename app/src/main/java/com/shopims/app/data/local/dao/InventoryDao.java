package com.shopims.app.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.shopims.app.data.local.entity.ItemEntity;
import com.shopims.app.data.local.entity.ItemGroupEntity;
import com.shopims.app.data.local.entity.ItemModelEntity;
import com.shopims.app.data.local.entity.ReportModels;

import java.util.List;

/**
 * Database access methods for Groups, Models, and Inventory Items.
 */
@Dao
public interface InventoryDao {

    // --- Groups ---

    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insertGroup(ItemGroupEntity group);

    @Update
    void updateGroup(ItemGroupEntity group);

    @Delete
    void deleteGroup(ItemGroupEntity group);

    @Query("SELECT * FROM item_groups ORDER BY group_name ASC")
    LiveData<List<ItemGroupEntity>> observeAllGroups();

    @Query("SELECT * FROM item_groups ORDER BY group_name ASC")
    List<ItemGroupEntity> getAllGroupsSync();

    @Query("SELECT * FROM item_groups WHERE group_id = :groupId LIMIT 1")
    ItemGroupEntity findGroupById(long groupId);

    @Query("SELECT * FROM item_groups WHERE LOWER(group_name) = LOWER(:name) LIMIT 1")
    ItemGroupEntity findGroupByName(String name);

    // --- Models ---

    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insertModel(ItemModelEntity model);

    @Update
    void updateModel(ItemModelEntity model);

    @Delete
    void deleteModel(ItemModelEntity model);

    @Query("SELECT * FROM item_models WHERE group_id = :groupId ORDER BY model_name ASC")
    LiveData<List<ItemModelEntity>> observeModelsForGroup(long groupId);

    @Query("SELECT * FROM item_models WHERE group_id = :groupId ORDER BY model_name ASC")
    List<ItemModelEntity> getModelsForGroupSync(long groupId);

    @Query("SELECT * FROM item_models ORDER BY model_name ASC")
    LiveData<List<ItemModelEntity>> observeAllModels();

    @Query("SELECT * FROM item_models ORDER BY model_name ASC")
    List<ItemModelEntity> getAllModelsSync();

    @Query("SELECT * FROM item_models WHERE model_id = :modelId LIMIT 1")
    ItemModelEntity findModelById(long modelId);

    // --- Items ---

    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insertItem(ItemEntity item);

    @Update
    void updateItem(ItemEntity item);

    @Delete
    void deleteItem(ItemEntity item);

    @Query("SELECT * FROM items WHERE item_id = :itemId LIMIT 1")
    ItemEntity findItemById(long itemId);

    @Query("SELECT * FROM items ORDER BY item_name ASC")
    List<ItemEntity> getAllItemsSync();

    @Query("SELECT * FROM items WHERE look_alike_group_tag = :tag ORDER BY item_name ASC")
    List<ItemEntity> findItemsByLookAlikeTag(String tag);

    @Query("SELECT i.item_id, i.sku_code, i.item_name, i.group_id, g.group_name, " +
            "i.model_id, m.model_name, i.standard_price, i.stock_quantity, " +
            "i.look_alike_group_tag, i.distinguishing_note, i.image_path " +
            "FROM items i " +
            "LEFT JOIN item_groups g ON i.group_id = g.group_id " +
            "LEFT JOIN item_models m ON i.model_id = m.model_id " +
            "ORDER BY i.item_name ASC")
    LiveData<List<ReportModels.ItemDisplayRow>> observeAllItemDisplayRows();

    @Query("SELECT i.item_id, i.sku_code, i.item_name, i.group_id, g.group_name, " +
            "i.model_id, m.model_name, i.standard_price, i.stock_quantity, " +
            "i.look_alike_group_tag, i.distinguishing_note, i.image_path " +
            "FROM items i " +
            "LEFT JOIN item_groups g ON i.group_id = g.group_id " +
            "LEFT JOIN item_models m ON i.model_id = m.model_id " +
            "WHERE i.group_id IS NULL " +
            "ORDER BY i.item_name ASC")
    LiveData<List<ReportModels.ItemDisplayRow>> observeUncategorizedItems();

    @Query("SELECT i.item_id, i.sku_code, i.item_name, i.group_id, g.group_name, " +
            "i.model_id, m.model_name, i.standard_price, i.stock_quantity, " +
            "i.look_alike_group_tag, i.distinguishing_note, i.image_path " +
            "FROM items i " +
            "LEFT JOIN item_groups g ON i.group_id = g.group_id " +
            "LEFT JOIN item_models m ON i.model_id = m.model_id " +
            "WHERE i.group_id = :groupId " +
            "ORDER BY i.item_name ASC")
    LiveData<List<ReportModels.ItemDisplayRow>> observeItemsByGroup(long groupId);

    @Query("SELECT i.item_id, i.sku_code, i.item_name, i.group_id, g.group_name, " +
            "i.model_id, m.model_name, i.standard_price, i.stock_quantity, " +
            "i.look_alike_group_tag, i.distinguishing_note, i.image_path " +
            "FROM items i " +
            "LEFT JOIN item_groups g ON i.group_id = g.group_id " +
            "LEFT JOIN item_models m ON i.model_id = m.model_id " +
            "WHERE i.model_id = :modelId " +
            "ORDER BY i.item_name ASC")
    LiveData<List<ReportModels.ItemDisplayRow>> observeItemsByModel(long modelId);

    @Query("SELECT * FROM items WHERE LOWER(item_name) LIKE '%' || LOWER(:query) || '%' " +
            "OR LOWER(sku_code) LIKE '%' || LOWER(:query) || '%' " +
            "ORDER BY item_name ASC")
    List<ItemEntity> searchItemsSync(String query);

    @Query("UPDATE items SET stock_quantity = stock_quantity - :qty, updated_at = :updatedAt " +
            "WHERE item_id = :itemId AND stock_quantity >= :qty")
    int deductStockIfAvailable(long itemId, int qty, long updatedAt);

    @Query("UPDATE items SET stock_quantity = stock_quantity + :qty, updated_at = :updatedAt " +
            "WHERE item_id = :itemId")
    void incrementStock(long itemId, int qty, long updatedAt);

    @Query("UPDATE items SET model_id = NULL, updated_at = :updatedAt WHERE group_id = :groupId AND model_id IS NOT NULL")
    void clearModelsForGroupItems(long groupId, long updatedAt);

    @Query("SELECT COUNT(*) FROM items WHERE stock_quantity <= :threshold")
    LiveData<Integer> observeLowStockCount(int threshold);
}
