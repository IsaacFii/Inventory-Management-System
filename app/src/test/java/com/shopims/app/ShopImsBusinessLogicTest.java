package com.shopims.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.shopims.app.data.local.entity.ClassificationRuleEntity;
import com.shopims.app.data.local.entity.ItemEntity;
import com.shopims.app.data.repository.InventoryRepository;
import com.shopims.app.data.repository.SalesRepository;
import com.shopims.app.domain.classifier.ClassificationResult;
import com.shopims.app.domain.classifier.SmartClassifier;
import com.shopims.app.domain.security.PasswordHasher;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Unit tests verifying core Version 1.0 QA acceptance requirements:
 * - TC-01: Salted cryptographic password hashing & verification
 * - TC-03: Smart OCR classification, uncategorized fallback, and look-alike twin detection
 * - TC-04: Standard Price vs. Dynamic Lowered Price override math
 * - Category/Model grouping rules (models only come into play when a category has > 1 model)
 */
public class ShopImsBusinessLogicTest {

    @Test
    public void passwordHasher_saltedVerificationWorks() {
        String hash1 = PasswordHasher.hashPassword("admin1");
        String hash2 = PasswordHasher.hashPassword("admin1");

        // Random salts guarantee identical passwords never produce the same stored hash.
        assertNotEquals(hash1, hash2);
        assertTrue(PasswordHasher.verifyPassword("admin1", hash1));
        assertFalse(PasswordHasher.verifyPassword("wrongPassword", hash1));
    }

    @Test
    public void smartClassifier_detectsLookAlikeTwinsForDisambiguation() {
        ItemEntity adapter12v = new ItemEntity();
        adapter12v.itemId = 1L;
        adapter12v.skuCode = "ADP-12V";
        adapter12v.itemName = "Power Adapter 12V";
        adapter12v.lookAlikeGroupTag = "Adapter-Black-Box";
        adapter12v.distinguishingNote = "Check 12V label on back";
        adapter12v.standardPrice = 15.0;

        ItemEntity adapter24v = new ItemEntity();
        adapter24v.itemId = 2L;
        adapter24v.skuCode = "ADP-24V";
        adapter24v.itemName = "Power Adapter 24V";
        adapter24v.lookAlikeGroupTag = "Adapter-Black-Box";
        adapter24v.distinguishingNote = "Check 24V label on back";
        adapter24v.standardPrice = 22.0;

        SmartClassifier classifier = new SmartClassifier(
                Collections.emptyList(),
                Arrays.asList(adapter12v, adapter24v)
        );

        // Scanning "Power Adapter 12V" should pull in its visually identical twin for confirmation.
        ClassificationResult result = classifier.classifyOcrText("MODEL: Power Adapter 12V!!!");
        assertTrue(result.requiresDisambiguation());
        assertEquals(2, result.matchedItems.size());
    }

    @Test
    public void smartClassifier_matchesHighestPriorityRuleOrDefaultsUncategorized() {
        ClassificationRuleEntity groupRule = new ClassificationRuleEntity();
        groupRule.keywordPattern = "charger";
        groupRule.targetGroupId = 10L;
        groupRule.priority = 10;

        ClassificationRuleEntity modelRule = new ClassificationRuleEntity();
        modelRule.keywordPattern = "65w";
        modelRule.targetGroupId = 10L;
        modelRule.targetModelId = 101L;
        modelRule.priority = 25;

        SmartClassifier classifier = new SmartClassifier(
                Arrays.asList(groupRule, modelRule),
                Collections.emptyList()
        );

        ClassificationResult matched = classifier.classifyOcrText("Fast USB-C 65W Charger");
        assertEquals(Long.valueOf(10L), matched.detectedGroupId);
        assertEquals(Long.valueOf(101L), matched.detectedModelId);

        // Unknown product should stay cleanly uncategorized (null group/model).
        ClassificationResult uncategorized = classifier.classifyOcrText("Mystery Wooden Box");
        assertNull(uncategorized.detectedGroupId);
        assertNull(uncategorized.detectedModelId);
    }

    @Test
    public void salesMath_calculatesStandardAndOverriddenTotalsAccurately() {
        // TC-04: Sell Qty 3 of $50 item; uncheck Standard Price; enter $42 -> 126.00
        double discountedTotal = SalesRepository.calculateLineTotal(50.0, false, 42.0, 3);
        assertEquals(126.0, discountedTotal, 0.001);

        // Standard price checked: Qty 3 of $50 -> 150.00
        double standardTotal = SalesRepository.calculateLineTotal(50.0, true, 42.0, 3);
        assertEquals(150.0, standardTotal, 0.001);
    }

    @Test
    public void categoryModels_onlyApplyWhenCategoryHasMoreThanOneModel() {
        assertFalse(InventoryRepository.shouldShowModelsForCategory(0));
        assertFalse(InventoryRepository.shouldShowModelsForCategory(1));
        assertTrue(InventoryRepository.shouldShowModelsForCategory(2));
        assertTrue(InventoryRepository.shouldShowModelsForCategory(5));
    }

    @Test
    public void normalizeUniqueNames_trimsAndDeduplicatesCaseInsensitively() {
        List<String> cleaned = InventoryRepository.normalizeUniqueNames(
                Arrays.asList("  USB-C 65W ", "", "usb-c 65w", "USB-C 20W", null, "  ")
        );
        assertEquals(Arrays.asList("USB-C 65W", "USB-C 20W"), cleaned);
    }
}
