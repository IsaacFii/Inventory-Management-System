package com.shopims.app.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.shopims.app.data.local.entity.ClassificationRuleEntity;

import java.util.List;

/**
 * Database access methods for the self-updating OCR Classification Knowledge Base.
 */
@Dao
public interface RuleDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertRule(ClassificationRuleEntity rule);

    @Delete
    void deleteRule(ClassificationRuleEntity rule);

    @Query("SELECT * FROM classification_rules ORDER BY priority DESC, keyword_pattern ASC")
    LiveData<List<ClassificationRuleEntity>> observeAllRules();

    @Query("SELECT * FROM classification_rules ORDER BY priority DESC, keyword_pattern ASC")
    List<ClassificationRuleEntity> getAllRulesSync();

    @Query("DELETE FROM classification_rules WHERE linked_item_id = :itemId")
    void deleteRulesForItem(long itemId);

    @Query("DELETE FROM classification_rules WHERE target_group_id = :groupId AND linked_item_id IS NULL")
    void deleteRulesForGroup(long groupId);

    @Query("DELETE FROM classification_rules WHERE target_model_id = :modelId AND linked_item_id IS NULL")
    void deleteRulesForModel(long modelId);
}
