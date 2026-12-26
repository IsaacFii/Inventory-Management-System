package com.shopims.app.ui.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.ClassificationRuleEntity;
import com.shopims.app.data.local.entity.ItemGroupEntity;
import com.shopims.app.data.repository.InventoryRepository;
import com.shopims.app.databinding.ActivityRulesSetupBinding;
import com.shopims.app.databinding.ItemRuleRowBinding;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Admin-only setup screen for Groups, Models (with optional default standard prices),
 * and the Smart Camera OCR Knowledge Base rules.
 */
public class RulesSetupActivity extends AppCompatActivity {

    private ActivityRulesSetupBinding binding;
    private InventoryRepository repository;

    private final List<ItemGroupEntity> groups = new ArrayList<>();
    private final Map<Long, String> groupNamesById = new HashMap<>();
    private RuleAdapter ruleAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ShopImsApplication app = (ShopImsApplication) getApplication();
        if (!app.getSessionManager().isAdmin()) {
            finish();
            return;
        }
        repository = app.getInventoryRepository();

        binding = ActivityRulesSetupBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        binding.toolbar.setNavigationOnClickListener(v -> finish());

        ruleAdapter = new RuleAdapter();
        binding.rvRules.setLayoutManager(new LinearLayoutManager(this));
        binding.rvRules.setAdapter(ruleAdapter);

        repository.observeAllGroups().observe(this, loadedGroups -> {
            groups.clear();
            groupNamesById.clear();
            List<String> labels = new ArrayList<>();
            if (loadedGroups != null) {
                groups.addAll(loadedGroups);
                for (ItemGroupEntity g : loadedGroups) {
                    groupNamesById.put(g.groupId, g.groupName);
                    labels.add(g.groupName);
                }
            }
            if (labels.isEmpty()) {
                labels.add("Create a Group first");
            }
            ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(
                    this,
                    android.R.layout.simple_spinner_dropdown_item,
                    labels
            );
            binding.spModelParentGroup.setAdapter(spinnerAdapter);
            ruleAdapter.notifyDataSetChanged();
        });

        repository.observeAllRules().observe(this, ruleAdapter::submitList);

        binding.btnSeedStarter.setOnClickListener(v ->
                repository.seedStarterKnowledgeBase(new InventoryRepository.ResultCallback<String>() {
                    @Override
                    public void onSuccess(String message) {
                        runOnUiThread(() -> Toast.makeText(RulesSetupActivity.this, message, Toast.LENGTH_SHORT).show());
                    }

                    @Override
                    public void onError(String message) {
                        runOnUiThread(() -> Toast.makeText(RulesSetupActivity.this, message, Toast.LENGTH_SHORT).show());
                    }
                }));

        binding.btnAddGroup.setOnClickListener(v -> addGroup());
        binding.btnAddModel.setOnClickListener(v -> addModel());
        binding.btnAddRule.setOnClickListener(v -> addManualRule());
    }

    private void addGroup() {
        String name = binding.etGroupName.getText().toString().trim();
        Double defaultPrice = parseOptionalDouble(binding.etGroupDefaultPrice.getText().toString().trim());
        repository.addGroup(name, null, defaultPrice, new InventoryRepository.ResultCallback<Long>() {
            @Override
            public void onSuccess(Long id) {
                runOnUiThread(() -> {
                    binding.etGroupName.setText("");
                    binding.etGroupDefaultPrice.setText("");
                    Toast.makeText(RulesSetupActivity.this, "Group added!", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> Toast.makeText(RulesSetupActivity.this, message, Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void addModel() {
        if (groups.isEmpty()) {
            Toast.makeText(this, "Please create a Group first.", Toast.LENGTH_SHORT).show();
            return;
        }
        int pos = binding.spModelParentGroup.getSelectedItemPosition();
        if (pos < 0 || pos >= groups.size()) return;
        long parentGroupId = groups.get(pos).groupId;

        String modelName = binding.etModelName.getText().toString().trim();
        Double defaultPrice = parseOptionalDouble(binding.etModelDefaultPrice.getText().toString().trim());

        repository.addModel(parentGroupId, modelName, defaultPrice, new InventoryRepository.ResultCallback<Long>() {
            @Override
            public void onSuccess(Long id) {
                runOnUiThread(() -> {
                    binding.etModelName.setText("");
                    binding.etModelDefaultPrice.setText("");
                    Toast.makeText(RulesSetupActivity.this, "Model added!", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> Toast.makeText(RulesSetupActivity.this, message, Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void addManualRule() {
        String keyword = binding.etRuleKeyword.getText().toString().trim();
        Long targetGroupId = null;
        if (!groups.isEmpty()) {
            int pos = binding.spModelParentGroup.getSelectedItemPosition();
            if (pos >= 0 && pos < groups.size()) {
                targetGroupId = groups.get(pos).groupId;
            }
        }
        repository.addManualRule(keyword, targetGroupId, null, 15, new InventoryRepository.ResultCallback<Long>() {
            @Override
            public void onSuccess(Long id) {
                runOnUiThread(() -> {
                    binding.etRuleKeyword.setText("");
                    Toast.makeText(RulesSetupActivity.this, "OCR rule saved!", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> Toast.makeText(RulesSetupActivity.this, message, Toast.LENGTH_SHORT).show());
            }
        });
    }

    private Double parseOptionalDouble(String text) {
        if (text == null || text.isEmpty()) return null;
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private class RuleAdapter extends RecyclerView.Adapter<RuleAdapter.Holder> {
        private final List<ClassificationRuleEntity> rules = new ArrayList<>();

        void submitList(List<ClassificationRuleEntity> list) {
            rules.clear();
            if (list != null) rules.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemRuleRowBinding b = ItemRuleRowBinding.inflate(
                    LayoutInflater.from(parent.getContext()),
                    parent,
                    false
            );
            return new Holder(b);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ClassificationRuleEntity rule = rules.get(position);
            holder.binding.tvRuleKeyword.setText("\"" + rule.keywordPattern + "\" (Priority " + rule.priority + ")");

            String target = rule.targetGroupId != null
                    ? "Assigns to Group: " + groupNamesById.getOrDefault(rule.targetGroupId, "#" + rule.targetGroupId)
                    : "Direct Item / Uncategorized alias";
            holder.binding.tvRuleTarget.setText(target);
            holder.binding.btnDeleteRule.setOnClickListener(v -> repository.deleteRule(rule));
        }

        @Override
        public int getItemCount() {
            return rules.size();
        }

        class Holder extends RecyclerView.ViewHolder {
            final ItemRuleRowBinding binding;

            Holder(ItemRuleRowBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }
    }
}
