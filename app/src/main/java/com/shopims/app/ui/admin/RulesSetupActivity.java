package com.shopims.app.ui.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.ClassificationRuleEntity;
import com.shopims.app.data.local.entity.ItemGroupEntity;
import com.shopims.app.data.local.entity.ItemModelEntity;
import com.shopims.app.data.repository.InventoryRepository;
import com.shopims.app.databinding.ActivityRulesSetupBinding;
import com.shopims.app.databinding.ItemRuleRowBinding;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Admin-only setup screen for Categories (Groups), Models (with optional default standard prices),
 * removal of Categories/Models, and the Smart Camera OCR Knowledge Base rules.
 */
public class RulesSetupActivity extends AppCompatActivity {

    private ActivityRulesSetupBinding binding;
    private InventoryRepository repository;

    private final List<ItemGroupEntity> groups = new ArrayList<>();
    private final List<ItemModelEntity> allModels = new ArrayList<>();
    private final List<ItemModelEntity> selectedGroupModels = new ArrayList<>();
    private final Map<Long, String> groupNamesById = new HashMap<>();
    private Long selectedGroupId = null;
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
            int targetIndex = 0;
            if (loadedGroups != null) {
                groups.addAll(loadedGroups);
                for (int i = 0; i < loadedGroups.size(); i++) {
                    ItemGroupEntity g = loadedGroups.get(i);
                    groupNamesById.put(g.groupId, g.groupName);
                    labels.add(g.groupName);
                    if (selectedGroupId != null && g.groupId == selectedGroupId) {
                        targetIndex = i;
                    }
                }
            }
            if (labels.isEmpty()) {
                labels.add("Create a Category first");
                selectedGroupId = null;
                binding.btnDeleteGroup.setVisibility(View.GONE);
            } else {
                selectedGroupId = groups.get(targetIndex).groupId;
                binding.btnDeleteGroup.setVisibility(View.VISIBLE);
            }
            ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(
                    this,
                    android.R.layout.simple_spinner_dropdown_item,
                    labels
            );
            binding.spModelParentGroup.setOnItemSelectedListener(null);
            binding.spModelParentGroup.setAdapter(spinnerAdapter);
            binding.spModelParentGroup.setSelection(targetIndex, false);
            binding.spModelParentGroup.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (!groups.isEmpty() && position >= 0 && position < groups.size()) {
                        selectedGroupId = groups.get(position).groupId;
                        binding.btnDeleteGroup.setVisibility(View.VISIBLE);
                    } else {
                        selectedGroupId = null;
                        binding.btnDeleteGroup.setVisibility(View.GONE);
                    }
                    refreshExistingModelsSpinner();
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                }
            });
            refreshExistingModelsSpinner();
            ruleAdapter.notifyDataSetChanged();
        });

        repository.observeAllModels().observe(this, loadedModels -> {
            allModels.clear();
            if (loadedModels != null) allModels.addAll(loadedModels);
            refreshExistingModelsSpinner();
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
        binding.btnDeleteGroup.setOnClickListener(v -> confirmDeleteSelectedGroup());
        binding.btnAddModel.setOnClickListener(v -> addModel());
        binding.btnDeleteModel.setOnClickListener(v -> confirmDeleteSelectedModel());
        binding.btnAddRule.setOnClickListener(v -> addManualRule());
    }

    private void refreshExistingModelsSpinner() {
        selectedGroupModels.clear();
        if (selectedGroupId != null) {
            for (ItemModelEntity m : allModels) {
                if (m.groupId == selectedGroupId) {
                    selectedGroupModels.add(m);
                }
            }
        }
        if (selectedGroupModels.isEmpty()) {
            binding.layoutExistingModelsRow.setVisibility(View.GONE);
            return;
        }
        binding.layoutExistingModelsRow.setVisibility(View.VISIBLE);
        List<String> labels = new ArrayList<>();
        for (ItemModelEntity m : selectedGroupModels) {
            labels.add(m.modelName);
        }
        ArrayAdapter<String> modelAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                labels
        );
        binding.spExistingModels.setAdapter(modelAdapter);
    }

    private void addGroup() {
        String name = binding.etGroupName.getText().toString().trim();
        Double defaultPrice = parseOptionalDouble(binding.etGroupDefaultPrice.getText().toString().trim());
        repository.addGroup(name, null, defaultPrice, new InventoryRepository.ResultCallback<Long>() {
            @Override
            public void onSuccess(Long id) {
                runOnUiThread(() -> {
                    selectedGroupId = id;
                    binding.etGroupName.setText("");
                    binding.etGroupDefaultPrice.setText("");
                    Toast.makeText(RulesSetupActivity.this, "Category added!", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> Toast.makeText(RulesSetupActivity.this, message, Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void confirmDeleteSelectedGroup() {
        if (groups.isEmpty()) return;
        int pos = binding.spModelParentGroup.getSelectedItemPosition();
        if (pos < 0 || pos >= groups.size()) return;
        ItemGroupEntity target = groups.get(pos);

        new AlertDialog.Builder(this)
                .setTitle("Remove Category")
                .setMessage("Remove category \"" + target.groupName + "\" and all its models?\n\n"
                        + "Existing items in this category will stay in inventory as Uncategorized.")
                .setPositiveButton("Remove", (dialog, which) ->
                        repository.deleteGroup(target.groupId, new InventoryRepository.ResultCallback<Void>() {
                            @Override
                            public void onSuccess(Void unused) {
                                runOnUiThread(() -> {
                                    selectedGroupId = null;
                                    Toast.makeText(RulesSetupActivity.this,
                                            "Category \"" + target.groupName + "\" removed.", Toast.LENGTH_SHORT).show();
                                });
                            }

                            @Override
                            public void onError(String message) {
                                runOnUiThread(() -> Toast.makeText(RulesSetupActivity.this, message, Toast.LENGTH_LONG).show());
                            }
                        }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void addModel() {
        if (groups.isEmpty()) {
            Toast.makeText(this, "Please create a Category first.", Toast.LENGTH_SHORT).show();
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

    private void confirmDeleteSelectedModel() {
        if (selectedGroupModels.isEmpty()) return;
        int pos = binding.spExistingModels.getSelectedItemPosition();
        if (pos < 0 || pos >= selectedGroupModels.size()) return;
        ItemModelEntity target = selectedGroupModels.get(pos);

        new AlertDialog.Builder(this)
                .setTitle("Remove Model")
                .setMessage("Remove model \"" + target.modelName + "\"?\n\n"
                        + "Items using this model will stay in their category. If fewer than 2 models remain, models will no longer appear for this category.")
                .setPositiveButton("Remove", (dialog, which) ->
                        repository.deleteModel(target.modelId, new InventoryRepository.ResultCallback<Integer>() {
                            @Override
                            public void onSuccess(Integer remainingCount) {
                                runOnUiThread(() -> Toast.makeText(RulesSetupActivity.this,
                                        "Model \"" + target.modelName + "\" removed.", Toast.LENGTH_SHORT).show());
                            }

                            @Override
                            public void onError(String message) {
                                runOnUiThread(() -> Toast.makeText(RulesSetupActivity.this, message, Toast.LENGTH_LONG).show());
                            }
                        }))
                .setNegativeButton("Cancel", null)
                .show();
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
                    ? "Assigns to Category: " + groupNamesById.getOrDefault(rule.targetGroupId, "#" + rule.targetGroupId)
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
