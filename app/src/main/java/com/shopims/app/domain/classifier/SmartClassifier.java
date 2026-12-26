package com.shopims.app.domain.classifier;

import com.shopims.app.data.local.entity.ClassificationRuleEntity;
import com.shopims.app.data.local.entity.ItemEntity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Offline OCR classifier that normalizes scanned label text and matches it against:
 * 1) Existing inventory items (including automatic look-alike twin detection)
 * 2) The evolving Knowledge Base (classification_rules) for Group and Model assignment.
 */
public class SmartClassifier {

    private final List<ClassificationRuleEntity> rules;
    private final List<ItemEntity> catalog;

    public SmartClassifier(List<ClassificationRuleEntity> rules, List<ItemEntity> catalog) {
        this.rules = rules != null ? rules : new ArrayList<>();
        this.catalog = catalog != null ? catalog : new ArrayList<>();
    }

    /**
     * Normalizes raw OCR text (lowercasing and stripping noisy symbols) and finds
     * matching catalog items, look-alike twins, and suggested Group/Model IDs.
     */
    public ClassificationResult classifyOcrText(String rawOcrText) {
        if (rawOcrText == null || rawOcrText.trim().isEmpty()) {
            return new ClassificationResult(null, null, new ArrayList<>(), 0.0, "");
        }

        // Keep letters, digits, spaces, and hyphens; collapse extra whitespace.
        String normalized = rawOcrText
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s-]", " ")
                .replaceAll("\\s+", " ")
                .trim();

        Map<Long, ItemEntity> matchedById = new LinkedHashMap<>();

        // 1. Direct & fuzzy item name/SKU matching
        for (ItemEntity item : catalog) {
            if (item == null) continue;
            String itemNameLower = item.itemName.toLowerCase(Locale.ROOT).trim();
            String skuLower = item.skuCode.toLowerCase(Locale.ROOT).trim();

            boolean directMatch = (!itemNameLower.isEmpty() && normalized.contains(itemNameLower))
                    || (!skuLower.isEmpty() && normalized.contains(skuLower));

            if (directMatch || fuzzyTokenOverlap(normalized, itemNameLower) >= 0.70) {
                matchedById.put(item.itemId, item);
            }
        }

        List<ItemEntity> matchedItems = new ArrayList<>(matchedById.values());

        // If a matched item shares a look_alike_group_tag, pull in all twins so staff can confirm visually.
        if (matchedItems.size() == 1 && matchedItems.get(0).hasLookAlikeTag()) {
            String tag = matchedItems.get(0).lookAlikeGroupTag;
            long primaryId = matchedItems.get(0).itemId;
            for (ItemEntity candidate : catalog) {
                if (candidate != null
                        && tag.equalsIgnoreCase(candidate.lookAlikeGroupTag)
                        && candidate.itemId != primaryId) {
                    matchedItems.add(candidate);
                }
            }
        }

        // 2. Group & Model rule matching from the Knowledge Base (highest priority wins)
        Long detectedGroupId = null;
        Long detectedModelId = null;
        int bestPriority = Integer.MIN_VALUE;

        for (ClassificationRuleEntity rule : rules) {
            if (rule == null || rule.keywordPattern.trim().isEmpty()) continue;
            String pattern = rule.keywordPattern.toLowerCase(Locale.ROOT).trim();
            if (normalized.contains(pattern) && rule.priority > bestPriority) {
                detectedGroupId = rule.targetGroupId;
                detectedModelId = rule.targetModelId;
                bestPriority = rule.priority;
            }
        }

        // If no rule matched directly, fall back to the matched item's Group/Model if available.
        if (detectedGroupId == null && !matchedItems.isEmpty()) {
            detectedGroupId = matchedItems.get(0).groupId;
            detectedModelId = matchedItems.get(0).modelId;
        }

        double confidence = 0.0;
        if (!matchedItems.isEmpty()) {
            confidence = matchedItems.size() == 1 ? 0.95 : 0.80;
        } else if (detectedGroupId != null) {
            confidence = detectedModelId != null ? 0.85 : 0.70;
        }

        return new ClassificationResult(
                detectedGroupId,
                detectedModelId,
                matchedItems,
                confidence,
                normalized
        );
    }

    /**
     * Computes simple token overlap ratio between OCR text and an item name
     * to tolerate minor OCR typos or extra label words.
     */
    private double fuzzyTokenOverlap(String ocrText, String itemName) {
        if (itemName.isEmpty() || ocrText.isEmpty()) {
            return 0.0;
        }
        String[] itemTokens = itemName.split("\\s+");
        if (itemTokens.length == 0) {
            return 0.0;
        }
        int hits = 0;
        int meaningfulTokens = 0;
        for (String token : itemTokens) {
            if (token.length() < 2) continue;
            meaningfulTokens++;
            if (ocrText.contains(token)) {
                hits++;
            }
        }
        if (meaningfulTokens == 0) {
            return 0.0;
        }
        return (double) hits / meaningfulTokens;
    }
}
