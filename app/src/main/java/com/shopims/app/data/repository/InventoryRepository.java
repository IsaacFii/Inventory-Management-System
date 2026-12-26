package com.shopims.app.data.repository;

import androidx.lifecycle.LiveData;

import com.shopims.app.data.local.AppDatabase;
import com.shopims.app.data.local.dao.InventoryDao;
import com.shopims.app.data.local.dao.RuleDao;
import com.shopims.app.data.local.entity.ClassificationRuleEntity;
import com.shopims.app.data.local.entity.ItemEntity;
import com.shopims.app.data.local.entity.ItemGroupEntity;
import com.shopims.app.data.local.entity.ItemModelEntity;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.domain.classifier.ClassificationResult;
import com.shopims.app.domain.classifier.SmartClassifier;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Manages inventory items, optional Groups/Models, and the self-updating OCR Knowledge Base.
 */
public class InventoryRepository {

    public interface ResultCallback<T> {
        void onSuccess(T result);
        void onError(String message);
    }

    private final InventoryDao inventoryDao;
    private final RuleDao ruleDao;

    public InventoryRepository(AppDatabase db) {
        this.inventoryDao = db.inventoryDao();
        this.ruleDao = db.ruleDao();
    }

    // --- LiveData Observers for UI ---

    public LiveData<List<ItemGroupEntity>> observeAllGroups() {
        return inventoryDao.observeAllGroups();
    }

    public LiveData<List<ItemModelEntity>> observeAllModels() {
        return inventoryDao.observeAllModels();
    }

    public LiveData<List<ItemModelEntity>> observeModelsForGroup(long groupId) {
        return inventoryDao.observeModelsForGroup(groupId);
    }

    public LiveData<List<ReportModels.ItemDisplayRow>> observeAllItems() {
        return inventoryDao.observeAllItemDisplayRows();
    }

    public LiveData<List<ReportModels.ItemDisplayRow>> observeUncategorizedItems() {
        return inventoryDao.observeUncategorizedItems();
    }

    public LiveData<List<ReportModels.ItemDisplayRow>> observeItemsByGroup(long groupId) {
        return inventoryDao.observeItemsByGroup(groupId);
    }

    public LiveData<List<ReportModels.ItemDisplayRow>> observeItemsByModel(long modelId) {
        return inventoryDao.observeItemsByModel(modelId);
    }

    public LiveData<List<ClassificationRuleEntity>> observeAllRules() {
        return ruleDao.observeAllRules();
    }

    public LiveData<Integer> observeLowStockCount(int threshold) {
        return inventoryDao.observeLowStockCount(threshold);
    }

    // --- Item CRUD + Auto-Updating OCR Knowledge Base ---

    /**
     * Validates mandatory standard price (> 0) and saves an item.
     * Automatically keeps classification_rules synced with the item's name and group/model.
     */
    public void saveItem(ItemEntity item, ResultCallback<Long> callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            if (item.itemName == null || item.itemName.trim().isEmpty()) {
                callback.onError("Item name is required.");
                return;
            }
            if (item.standardPrice <= 0.0) {
                callback.onError("Standard Price is mandatory and must be greater than 0.00.");
                return;
            }
            if (item.stockQuantity < 0) {
                callback.onError("Stock quantity cannot be negative.");
                return;
            }

            item.itemName = item.itemName.trim();
            if (item.skuCode == null || item.skuCode.trim().isEmpty()) {
                item.skuCode = generateSku(item.itemName);
            } else {
                item.skuCode = item.skuCode.trim().toUpperCase(Locale.ROOT);
            }
            if (item.lookAlikeGroupTag != null && item.lookAlikeGroupTag.trim().isEmpty()) {
                item.lookAlikeGroupTag = null;
            }
            if (item.distinguishingNote != null && item.distinguishingNote.trim().isEmpty()) {
                item.distinguishingNote = null;
            }
            item.updatedAt = System.currentTimeMillis();

            try {
                long savedId;
                if (item.itemId == 0) {
                    savedId = inventoryDao.insertItem(item);
                    item.itemId = savedId;
                } else {
                    inventoryDao.updateItem(item);
                    savedId = item.itemId;
                }
                // Keep the OCR Knowledge Base evolving automatically as inventory changes.
                syncClassificationRuleForItem(item);
                callback.onSuccess(savedId);
            } catch (Exception e) {
                callback.onError("Could not save item (check duplicate SKU): " + e.getMessage());
            }
        });
    }

    public void deleteItem(ItemEntity item, ResultCallback<Void> callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            try {
                ruleDao.deleteRulesForItem(item.itemId);
                inventoryDao.deleteItem(item);
                callback.onSuccess(null);
            } catch (Exception e) {
                callback.onError("Cannot delete item linked to existing sales or returns.");
            }
        });
    }

    public void loadItemById(long itemId, ResultCallback<ItemEntity> callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            ItemEntity item = inventoryDao.findItemById(itemId);
            if (item == null) {
                callback.onError("Item not found.");
            } else {
                callback.onSuccess(item);
            }
        });
    }

    public void getAllItemsAsync(ResultCallback<List<ItemEntity>> callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> callback.onSuccess(inventoryDao.getAllItemsSync()));
    }

    /**
     * Searches catalog by text/voice query and automatically pulls in look-alike twins if matched.
     */
    public void searchWithLookAlikes(String query, ResultCallback<List<ItemEntity>> callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            String trimmed = query == null ? "" : query.trim();
            if (trimmed.isEmpty()) {
                callback.onSuccess(inventoryDao.getAllItemsSync());
                return;
            }
            List<ItemEntity> direct = inventoryDao.searchItemsSync(trimmed);
            // If exactly one item matched and it has a look-alike tag, surface its twins for safety.
            if (direct.size() == 1 && direct.get(0).hasLookAlikeTag()) {
                List<ItemEntity> twins = inventoryDao.findItemsByLookAlikeTag(direct.get(0).lookAlikeGroupTag);
                if (twins.size() > 1) {
                    callback.onSuccess(twins);
                    return;
                }
            }
            callback.onSuccess(direct);
        });
    }

    /**
     * Runs SmartClassifier against the latest Knowledge Base rules and item catalog.
     */
    public void classifyOcrText(String rawOcrText, ResultCallback<ClassificationResult> callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            List<ClassificationRuleEntity> rules = ruleDao.getAllRulesSync();
            List<ItemEntity> catalog = inventoryDao.getAllItemsSync();
            SmartClassifier classifier = new SmartClassifier(rules, catalog);
            callback.onSuccess(classifier.classifyOcrText(rawOcrText));
        });
    }

    /**
     * Looks up all twins sharing a look_alike_group_tag so checkout/inventory can show disambiguation.
     */
    public void findLookAlikeTwins(ItemEntity item, ResultCallback<List<ItemEntity>> callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            if (item != null && item.hasLookAlikeTag()) {
                callback.onSuccess(inventoryDao.findItemsByLookAlikeTag(item.lookAlikeGroupTag));
            } else {
                callback.onSuccess(java.util.Collections.singletonList(item));
            }
        });
    }

    // --- Groups, Models, and Rules Management (Admin Setup) ---

    public void addGroup(String name, String description, Double defaultPrice, ResultCallback<Long> callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            if (name == null || name.trim().isEmpty()) {
                callback.onError("Group name is required.");
                return;
            }
            try {
                ItemGroupEntity group = new ItemGroupEntity();
                group.groupName = name.trim();
                group.description = description == null ? null : description.trim();
                group.defaultStandardPrice = (defaultPrice != null && defaultPrice > 0) ? defaultPrice : null;
                group.createdAt = System.currentTimeMillis();
                long id = inventoryDao.insertGroup(group);

                // Seed a base OCR rule for the group name automatically.
                ClassificationRuleEntity rule = new ClassificationRuleEntity();
                rule.keywordPattern = group.groupName.toLowerCase(Locale.ROOT);
                rule.targetGroupId = id;
                rule.priority = 10;
                ruleDao.insertRule(rule);

                callback.onSuccess(id);
            } catch (Exception e) {
                callback.onError("Group already exists or could not be saved.");
            }
        });
    }

    public void addModel(long groupId, String modelName, Double defaultPrice, ResultCallback<Long> callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            if (modelName == null || modelName.trim().isEmpty()) {
                callback.onError("Model name is required.");
                return;
            }
            ItemModelEntity model = new ItemModelEntity();
            model.groupId = groupId;
            model.modelName = modelName.trim();
            model.defaultStandardPrice = (defaultPrice != null && defaultPrice > 0) ? defaultPrice : null;
            model.createdAt = System.currentTimeMillis();
            long id = inventoryDao.insertModel(model);

            // Seed a higher-priority OCR rule for this specific model name.
            ClassificationRuleEntity rule = new ClassificationRuleEntity();
            rule.keywordPattern = model.modelName.toLowerCase(Locale.ROOT);
            rule.targetGroupId = groupId;
            rule.targetModelId = id;
            rule.priority = 20;
            ruleDao.insertRule(rule);

            callback.onSuccess(id);
        });
    }

    public void addManualRule(String keyword, Long groupId, Long modelId, int priority, ResultCallback<Long> callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            if (keyword == null || keyword.trim().isEmpty()) {
                callback.onError("Keyword pattern is required.");
                return;
            }
            ClassificationRuleEntity rule = new ClassificationRuleEntity();
            rule.keywordPattern = keyword.trim().toLowerCase(Locale.ROOT);
            rule.targetGroupId = groupId;
            rule.targetModelId = modelId;
            rule.priority = priority;
            long id = ruleDao.insertRule(rule);
            callback.onSuccess(id);
        });
    }

    public void deleteRule(ClassificationRuleEntity rule) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> ruleDao.deleteRule(rule));
    }

    /**
     * Optional one-tap starter categories for shop onboarding (Admin Rules Setup screen).
     */
    public void seedStarterKnowledgeBase(ResultCallback<String> callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            if (!inventoryDao.getAllGroupsSync().isEmpty()) {
                callback.onSuccess("Categories already exist. Add custom rules below.");
                return;
            }
            long now = System.currentTimeMillis();

            ItemGroupEntity chargers = new ItemGroupEntity();
            chargers.groupName = "Chargers";
            chargers.description = "Phone and laptop power adapters";
            chargers.defaultStandardPrice = 25.00;
            chargers.createdAt = now;
            long chargersId = inventoryDao.insertGroup(chargers);

            ItemModelEntity usbc65 = new ItemModelEntity();
            usbc65.groupId = chargersId;
            usbc65.modelName = "USB-C 65W";
            usbc65.defaultStandardPrice = 35.00;
            usbc65.createdAt = now;
            long usbc65Id = inventoryDao.insertModel(usbc65);

            ItemGroupEntity cables = new ItemGroupEntity();
            cables.groupName = "Cables";
            cables.description = "Data and charging cables";
            cables.defaultStandardPrice = 10.00;
            cables.createdAt = now;
            long cablesId = inventoryDao.insertGroup(cables);

            ItemGroupEntity beverages = new ItemGroupEntity();
            beverages.groupName = "Beverages";
            beverages.description = "Cold drinks and bottled water";
            beverages.defaultStandardPrice = 2.50;
            beverages.createdAt = now;
            long bevId = inventoryDao.insertGroup(beverages);

            insertStarterRule("charger", chargersId, null, 10);
            insertStarterRule("adapter", chargersId, null, 10);
            insertStarterRule("65w", chargersId, usbc65Id, 25);
            insertStarterRule("usb-c", chargersId, usbc65Id, 20);
            insertStarterRule("cable", cablesId, null, 10);
            insertStarterRule("water", bevId, null, 10);
            insertStarterRule("cola", bevId, null, 10);

            callback.onSuccess("Starter Groups, Models, and OCR rules added!");
        });
    }

    private void insertStarterRule(String keyword, Long groupId, Long modelId, int priority) {
        ClassificationRuleEntity rule = new ClassificationRuleEntity();
        rule.keywordPattern = keyword;
        rule.targetGroupId = groupId;
        rule.targetModelId = modelId;
        rule.priority = priority;
        ruleDao.insertRule(rule);
    }

    private void syncClassificationRuleForItem(ItemEntity item) {
        ruleDao.deleteRulesForItem(item.itemId);
        // Only link an auto-rule if the item belongs to a group or model, or for direct item lookup.
        ClassificationRuleEntity rule = new ClassificationRuleEntity();
        rule.keywordPattern = item.itemName.toLowerCase(Locale.ROOT);
        rule.targetGroupId = item.groupId;
        rule.targetModelId = item.modelId;
        rule.linkedItemId = item.itemId;
        rule.priority = 30;
        ruleDao.insertRule(rule);
    }

    private String generateSku(String itemName) {
        String prefix = itemName.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        if (prefix.length() > 4) {
            prefix = prefix.substring(0, 4);
        } else if (prefix.isEmpty()) {
            prefix = "ITEM";
        }
        String suffix = UUID.randomUUID().toString().substring(0, 5).toUpperCase(Locale.ROOT);
        return prefix + "-" + suffix;
    }
}
