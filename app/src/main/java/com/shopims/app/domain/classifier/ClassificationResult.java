package com.shopims.app.domain.classifier;

import androidx.annotation.Nullable;

import com.shopims.app.data.local.entity.ItemEntity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Holds the output of SmartClassifier after analyzing scanned OCR text:
 * - Best matched Group & Model IDs (null if uncategorized)
 * - Confidence score (0.0 to 1.0)
 * - Matched catalog items (including look-alike twins when disambiguation is needed)
 */
public class ClassificationResult {

    @Nullable
    public final Long detectedGroupId;

    @Nullable
    public final Long detectedModelId;

    public final double confidenceScore;

    public final List<ItemEntity> matchedItems;

    public final String normalizedText;

    public ClassificationResult(
            @Nullable Long detectedGroupId,
            @Nullable Long detectedModelId,
            List<ItemEntity> matchedItems
    ) {
        this(detectedGroupId, detectedModelId, matchedItems, matchedItems.isEmpty() ? 0.5 : 0.9, "");
    }

    public ClassificationResult(
            @Nullable Long detectedGroupId,
            @Nullable Long detectedModelId,
            List<ItemEntity> matchedItems,
            double confidenceScore,
            String normalizedText
    ) {
        this.detectedGroupId = detectedGroupId;
        this.detectedModelId = detectedModelId;
        this.matchedItems = matchedItems == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(matchedItems));
        this.confidenceScore = confidenceScore;
        this.normalizedText = normalizedText == null ? "" : normalizedText;
    }

    /**
     * Returns true when multiple candidates or look-alike twins were found,
     * signaling the UI to show LookAlikeDisambiguationDialog before taking action.
     */
    public boolean requiresDisambiguation() {
        return matchedItems.size() > 1;
    }

    public boolean hasExactItemMatch() {
        return matchedItems.size() == 1;
    }

    @Nullable
    public ItemEntity getSingleMatchedItem() {
        return matchedItems.size() == 1 ? matchedItems.get(0) : null;
    }
}
