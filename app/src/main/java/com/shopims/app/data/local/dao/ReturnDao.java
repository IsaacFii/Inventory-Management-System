package com.shopims.app.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;

import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.data.local.entity.ReturnedGoodEntity;

import java.util.List;

/**
 * Database access methods for the Returned Goods quarantine module.
 */
@Dao
public interface ReturnDao {

    @Insert
    long insertReturn(ReturnedGoodEntity returnedGood);

    @Query("SELECT * FROM returned_goods WHERE return_id = :returnId LIMIT 1")
    ReturnedGoodEntity findById(long returnId);

    @Query("UPDATE returned_goods SET restocked_to_inventory = 1 WHERE return_id = :returnId")
    void markRestocked(long returnId);

    @Query("UPDATE items SET stock_quantity = stock_quantity + :qty, updated_at = :now WHERE item_id = :itemId")
    void addBackToItemStock(long itemId, int qty, long now);

    /**
     * Atomically restocks a non-defective return back into its original item/group stock.
     */
    @Transaction
    default void restockReturnAtomic(long returnId, long itemId, int quantity, long now) {
        ReturnedGoodEntity record = findById(returnId);
        if (record == null) {
            throw new IllegalStateException("Return record not found.");
        }
        if (record.isFlaggedDefective) {
            throw new IllegalStateException("Defective items cannot be restocked into active inventory.");
        }
        if (record.restockedToInventory) {
            return;
        }
        addBackToItemStock(itemId, quantity, now);
        markRestocked(returnId);
    }

    /**
     * Inserts a return record and optionally restocks immediately in one atomic transaction
     * (used for verified Refund/Exchange returns when staff chooses immediate restock).
     */
    @Transaction
    default long logReturnAtomic(ReturnedGoodEntity returnedGood, boolean restockImmediately) {
        if (returnedGood.isFlaggedDefective) {
            // Safety guard: defective items must NEVER be restocked.
            returnedGood.restockedToInventory = false;
            return insertReturn(returnedGood);
        }
        returnedGood.restockedToInventory = restockImmediately;
        long id = insertReturn(returnedGood);
        if (restockImmediately) {
            addBackToItemStock(returnedGood.itemId, returnedGood.quantity, returnedGood.returnedAt);
        }
        return id;
    }

    @Query("SELECT r.return_id, r.sale_id, r.item_id, i.item_name, g.group_name, " +
            "r.quantity, r.return_reason_code, r.custom_reason_text, " +
            "r.is_flagged_defective, r.restocked_to_inventory, " +
            "u.full_name AS processed_by_name, r.returned_at " +
            "FROM returned_goods r " +
            "INNER JOIN items i ON r.item_id = i.item_id " +
            "LEFT JOIN item_groups g ON i.group_id = g.group_id " +
            "INNER JOIN users u ON r.processed_by_user_id = u.user_id " +
            "ORDER BY r.returned_at DESC")
    LiveData<List<ReportModels.ReturnDisplayRow>> observeAllReturns();

    @Query("SELECT COUNT(*) FROM returned_goods WHERE is_flagged_defective = 1")
    LiveData<Integer> observeDefectiveCount();

    @Query("SELECT COUNT(*) FROM returned_goods")
    LiveData<Integer> observeTotalReturnsCount();
}
