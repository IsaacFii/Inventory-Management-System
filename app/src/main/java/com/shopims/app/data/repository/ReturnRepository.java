package com.shopims.app.data.repository;

import androidx.lifecycle.LiveData;

import com.shopims.app.data.local.AppDatabase;
import com.shopims.app.data.local.dao.ReturnDao;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.data.local.entity.ReturnedGoodEntity;

import java.util.List;

/**
 * Coordinates the Returned Goods Quarantine workflow and controlled restocking.
 */
public class ReturnRepository {

    public interface ReturnCallback {
        void onSuccess(long returnId, boolean restocked);
        void onError(String message);
    }

    private final ReturnDao returnDao;

    public ReturnRepository(AppDatabase db) {
        this.returnDao = db.returnDao();
    }

    public LiveData<List<ReportModels.ReturnDisplayRow>> observeAllReturns() {
        return returnDao.observeAllReturns();
    }

    public LiveData<Integer> observeDefectiveCount() {
        return returnDao.observeDefectiveCount();
    }

    public LiveData<Integer> observeTotalReturnsCount() {
        return returnDao.observeTotalReturnsCount();
    }

    /**
     * Logs a returned product using one of the 4 structured return reasons.
     * - NON_FUNCTIONING: always flagged defective and NEVER restocked.
     * - REFUND_NO_ISSUE / EXCHANGE_OTHER_ITEM: logged and optionally restocked immediately.
     * - OTHERS: requires non-empty custom reason text; quarantined pending Admin review.
     */
    public void logReturn(
            long itemId,
            Long optionalSaleId,
            int quantity,
            String reasonCode,
            String customReasonText,
            boolean restockImmediately,
            long processedByUserId,
            ReturnCallback callback
    ) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            if (quantity <= 0) {
                callback.onError("Returned quantity must be at least 1.");
                return;
            }
            if (ReturnedGoodEntity.REASON_OTHERS.equals(reasonCode)
                    && (customReasonText == null || customReasonText.trim().isEmpty())) {
                callback.onError("Please explain the return reason before submitting.");
                return;
            }

            ReturnedGoodEntity entity = new ReturnedGoodEntity();
            entity.itemId = itemId;
            entity.saleId = optionalSaleId;
            entity.quantity = quantity;
            entity.returnReasonCode = reasonCode;
            entity.customReasonText = (customReasonText != null && !customReasonText.trim().isEmpty())
                    ? customReasonText.trim() : null;
            entity.isFlaggedDefective = ReturnedGoodEntity.REASON_NON_FUNCTIONING.equals(reasonCode);
            entity.processedByUserId = processedByUserId;
            entity.returnedAt = System.currentTimeMillis();

            // Enforce quarantine policy: defective items and "Others" are never auto-restocked.
            boolean canRestockNow = restockImmediately
                    && !entity.isFlaggedDefective
                    && !ReturnedGoodEntity.REASON_OTHERS.equals(reasonCode);

            try {
                long returnId = returnDao.logReturnAtomic(entity, canRestockNow);
                callback.onSuccess(returnId, canRestockNow);
            } catch (Exception e) {
                callback.onError("Could not log return: " + e.getMessage());
            }
        });
    }

    /**
     * One-tap 'Re-Add to Original Category' for quarantined items that are NOT defective.
     */
    public void restockQuarantinedReturn(long returnId, long itemId, int quantity, ReturnCallback callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            try {
                returnDao.restockReturnAtomic(returnId, itemId, quantity, System.currentTimeMillis());
                callback.onSuccess(returnId, true);
            } catch (Exception e) {
                callback.onError(e.getMessage() != null ? e.getMessage() : "Could not restock item.");
            }
        });
    }
}
