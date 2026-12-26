package com.shopims.app.ui.inventory;

import android.Manifest;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.shopims.app.R;
import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.ItemEntity;
import com.shopims.app.data.local.entity.ItemGroupEntity;
import com.shopims.app.data.local.entity.ItemModelEntity;
import com.shopims.app.data.repository.InventoryRepository;
import com.shopims.app.databinding.ActivityAddEditItemBinding;
import com.shopims.app.domain.classifier.ClassificationResult;
import com.shopims.app.hardware.AudioFeedbackManager;
import com.shopims.app.hardware.CameraOcrHelper;
import com.shopims.app.hardware.VoiceInputHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Add or Edit an inventory item.
 * Supports:
 * - Manual Entry OR Manual Camera Capture (user taps Capture Picture; never automatic)
 * - Constant user-named Categories and conditional user-named Models (models only appear
 *   when a category has more than one model)
 * - Auto-fill default standard price from Category/Model while enforcing Standard Price > 0 (TC-02)
 * - Removing existing items from the catalog with confirmation
 * - Look-alike group tag, distinguishing note, and local reference thumbnail photo
 */
public class AddEditItemActivity extends AppCompatActivity {

    public static final String EXTRA_ITEM_ID = "extra_item_id";

    private ActivityAddEditItemBinding binding;
    private InventoryRepository repository;
    private CameraOcrHelper cameraOcrHelper;
    private VoiceInputHelper voiceInputHelper;
    private AudioFeedbackManager audioFeedback;

    private final List<ItemGroupEntity> groups = new ArrayList<>();
    private final List<ItemModelEntity> allModels = new ArrayList<>();
    private final List<ItemModelEntity> filteredModels = new ArrayList<>();

    private long editingItemId = 0L;
    private boolean existingItemLoaded = false;
    private boolean modelsLoaded = false;
    private Long selectedGroupId = null;
    private Long selectedModelId = null;
    private Long pendingSelectGroupId = null;
    private Long pendingSelectModelId = null;
    private String selectedImagePath = null;
    private boolean suppressAutoPriceFill = false;
    private boolean isCapturingPhoto = false;

    private final ActivityResultLauncher<String> cameraPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startManualCamera();
                } else {
                    Toast.makeText(this, "Camera permission is required to capture pictures.", Toast.LENGTH_SHORT).show();
                    binding.toggleInputMode.check(R.id.btnModeManual);
                }
            });

    private final ActivityResultLauncher<String> micPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startVoiceNameInput();
                } else {
                    Toast.makeText(this, "Microphone permission is required for voice dictation.", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<String> imagePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    copyPhotoLocally(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddEditItemBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        binding.toolbar.setNavigationOnClickListener(v -> finish());

        repository = ((ShopImsApplication) getApplication()).getInventoryRepository();
        voiceInputHelper = new VoiceInputHelper(this);
        audioFeedback = new AudioFeedbackManager(this);

        editingItemId = getIntent().getLongExtra(EXTRA_ITEM_ID, 0L);
        if (editingItemId > 0) {
            binding.toolbar.setTitle("Edit Inventory Item");
            binding.btnDeleteItem.setVisibility(View.VISIBLE);
        }

        setupModeToggle();
        setupButtons();
        observeCategories();
    }

    private void setupModeToggle() {
        binding.toggleInputMode.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            if (checkedId == R.id.btnModeCameraScan) {
                binding.cardCameraOcr.setVisibility(View.VISIBLE);
                resetCameraPreviewUi();
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                        == PackageManager.PERMISSION_GRANTED) {
                    startManualCamera();
                } else {
                    cameraPermLauncher.launch(Manifest.permission.CAMERA);
                }
            } else {
                binding.cardCameraOcr.setVisibility(View.GONE);
                if (cameraOcrHelper != null) {
                    cameraOcrHelper.stopCamera();
                }
            }
        });
    }

    /**
     * Starts live camera preview ONLY. Picture capture and OCR happen strictly
     * when the user taps the Capture Picture button (never automatically).
     */
    private void startManualCamera() {
        if (cameraOcrHelper == null) {
            cameraOcrHelper = new CameraOcrHelper(this);
        }
        binding.tvOcrStatus.setText("Frame the item or label, then tap Capture Picture.");
        cameraOcrHelper.startManualCaptureCamera(this, binding.previewViewAdd, message ->
                runOnUiThread(() -> Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_SHORT).show()));
    }

    private void captureManualPhoto() {
        if (isCapturingPhoto || cameraOcrHelper == null) return;

        File dir = new File(getFilesDir(), "product_photos");
        if (!dir.exists() && !dir.mkdirs()) {
            Toast.makeText(this, "Could not prepare photo storage.", Toast.LENGTH_SHORT).show();
            return;
        }
        File dest = new File(dir, "item_" + System.currentTimeMillis() + ".jpg");

        isCapturingPhoto = true;
        binding.btnCapturePhoto.setEnabled(false);
        binding.btnCapturePhoto.setText("Capturing...");
        binding.tvOcrStatus.setText("Capturing picture...");

        cameraOcrHelper.capturePhotoAndRunOcr(dest, new CameraOcrHelper.ManualCaptureCallback() {
            @Override
            public void onPhotoCaptured(@NonNull File photoFile, @NonNull String detectedText) {
                isCapturingPhoto = false;
                binding.btnCapturePhoto.setEnabled(true);
                binding.btnCapturePhoto.setText("Capture Picture");

                selectedImagePath = photoFile.getAbsolutePath();
                Glide.with(AddEditItemActivity.this).load(photoFile).centerCrop().into(binding.ivPhotoPreview);
                Glide.with(AddEditItemActivity.this).load(photoFile).centerCrop().into(binding.ivCapturedPreview);

                binding.previewViewAdd.setVisibility(View.GONE);
                binding.ivCapturedPreview.setVisibility(View.VISIBLE);
                binding.btnCapturePhoto.setVisibility(View.GONE);
                binding.btnRetakePhoto.setVisibility(View.VISIBLE);

                if (!detectedText.isEmpty()) {
                    binding.tvOcrStatus.setText("Picture captured! Reading label text...");
                    repository.classifyOcrText(detectedText, new InventoryRepository.ResultCallback<ClassificationResult>() {
                        @Override
                        public void onSuccess(ClassificationResult result) {
                            runOnUiThread(() -> applyOcrClassification(detectedText, result));
                        }

                        @Override
                        public void onError(String message) {
                            runOnUiThread(() -> {
                                audioFeedback.playSuccessCue();
                                binding.tvOcrStatus.setText("Picture captured! Review or enter details below.");
                            });
                        }
                    });
                } else {
                    audioFeedback.playSuccessCue();
                    binding.tvOcrStatus.setText("Picture captured! No label text detected — enter details below.");
                }
            }

            @Override
            public void onCaptureError(@NonNull String message) {
                isCapturingPhoto = false;
                binding.btnCapturePhoto.setEnabled(true);
                binding.btnCapturePhoto.setText("Capture Picture");
                binding.tvOcrStatus.setText("Capture failed. Try tapping Capture Picture again.");
                Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void resetCameraPreviewUi() {
        isCapturingPhoto = false;
        binding.ivCapturedPreview.setVisibility(View.GONE);
        binding.previewViewAdd.setVisibility(View.VISIBLE);
        binding.btnRetakePhoto.setVisibility(View.GONE);
        binding.btnCapturePhoto.setVisibility(View.VISIBLE);
        binding.btnCapturePhoto.setEnabled(true);
        binding.btnCapturePhoto.setText("Capture Picture");
        binding.tvOcrStatus.setText("Frame the item or label, then tap Capture Picture.");
    }

    private void applyOcrClassification(String rawText, ClassificationResult result) {
        audioFeedback.playSuccessCue();

        // Take the first clean line of OCR text as the suggested product name if field is blank.
        String firstLine = rawText.split("\\r?\\n")[0].trim();
        if (binding.etItemName.getText() == null || binding.etItemName.getText().toString().trim().isEmpty()) {
            binding.etItemName.setText(firstLine);
        }

        if (result.detectedGroupId != null) {
            selectGroupInSpinner(result.detectedGroupId, result.detectedModelId);
            binding.tvOcrStatus.setText("Picture captured & matched label: \"" + firstLine + "\"");
        } else {
            binding.tvOcrStatus.setText("Picture captured! Detected \"" + firstLine + "\".");
        }
    }

    private void setupButtons() {
        binding.btnCapturePhoto.setOnClickListener(v -> captureManualPhoto());
        binding.btnRetakePhoto.setOnClickListener(v -> resetCameraPreviewUi());

        binding.btnVoiceName.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                startVoiceNameInput();
            } else {
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO);
            }
        });

        binding.btnAddCategory.setOnClickListener(v -> showCreateCategoryDialog());
        binding.btnRenameCategory.setOnClickListener(v -> showRenameCategoryDialog());
        binding.btnDeleteCategory.setOnClickListener(v -> confirmDeleteCategory());
        binding.btnEnableModels.setOnClickListener(v -> showAddModelsToCategoryDialog());
        binding.btnRemoveSingleModel.setOnClickListener(v -> {
            if (filteredModels.size() == 1) {
                confirmDeleteModel(filteredModels.get(0));
            }
        });
        binding.btnAddModel.setOnClickListener(v -> showAddSingleModelDialog());
        binding.btnRenameModel.setOnClickListener(v -> showRenameModelDialog());
        binding.btnDeleteModel.setOnClickListener(v -> {
            ItemModelEntity selected = findSelectedModel();
            if (selected != null) {
                confirmDeleteModel(selected);
            }
        });

        binding.btnPickPhoto.setOnClickListener(v -> imagePickerLauncher.launch("image/*"));
        binding.btnSaveItem.setOnClickListener(v -> validateAndSave());
        binding.btnDeleteItem.setOnClickListener(v -> confirmDeleteItem());
    }

    private void startVoiceNameInput() {
        voiceInputHelper.startListening(new VoiceInputHelper.VoiceCallback() {
            @Override
            public void onListeningStarted() {
                Toast.makeText(AddEditItemActivity.this, "Speak item name...", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onSpeechResult(String spokenText) {
                binding.etItemName.setText(spokenText);
            }

            @Override
            public void onSpeechError(String message) {
                Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void observeCategories() {
        repository.observeAllGroups().observe(this, loadedGroups -> {
            groups.clear();
            if (loadedGroups != null) groups.addAll(loadedGroups);
            populateGroupSpinner();
            if (editingItemId > 0 && !existingItemLoaded) {
                existingItemLoaded = true;
                loadExistingItem();
            }
        });

        repository.observeAllModels().observe(this, loadedModels -> {
            allModels.clear();
            if (loadedModels != null) allModels.addAll(loadedModels);
            modelsLoaded = true;
            Long targetModel = pendingSelectModelId != null ? pendingSelectModelId : selectedModelId;
            pendingSelectModelId = null;
            populateModelSpinner(selectedGroupId, targetModel);
        });
    }

    private void populateGroupSpinner() {
        Long targetGroupId = pendingSelectGroupId != null ? pendingSelectGroupId : selectedGroupId;
        pendingSelectGroupId = null;

        List<String> labels = new ArrayList<>();
        labels.add("None (Uncategorized)");
        int targetIndex = 0;
        for (int i = 0; i < groups.size(); i++) {
            ItemGroupEntity g = groups.get(i);
            labels.add(g.groupName);
            if (targetGroupId != null && g.groupId == targetGroupId) {
                targetIndex = i + 1;
            }
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels);
        binding.spGroup.setOnItemSelectedListener(null);
        binding.spGroup.setAdapter(adapter);
        binding.spGroup.setSelection(targetIndex, false);
        if (targetIndex == 0) {
            selectedGroupId = null;
            selectedModelId = null;
        } else {
            selectedGroupId = groups.get(targetIndex - 1).groupId;
        }
        updateCategoryActionButtons();
        populateModelSpinner(selectedGroupId, pendingSelectModelId != null ? pendingSelectModelId : selectedModelId);

        binding.spGroup.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                Long previousGroupId = selectedGroupId;
                if (position == 0) {
                    selectedGroupId = null;
                    selectedModelId = null;
                } else {
                    ItemGroupEntity group = groups.get(position - 1);
                    selectedGroupId = group.groupId;
                    if (previousGroupId == null || !previousGroupId.equals(selectedGroupId)) {
                        selectedModelId = null;
                    }
                    if (!suppressAutoPriceFill && group.defaultStandardPrice != null && isPriceEmpty()) {
                        binding.etStandardPrice.setText(String.format(Locale.US, "%.2f", group.defaultStandardPrice));
                    }
                }
                updateCategoryActionButtons();
                populateModelSpinner(selectedGroupId, selectedModelId);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void updateCategoryActionButtons() {
        int vis = selectedGroupId != null ? View.VISIBLE : View.GONE;
        binding.btnRenameCategory.setVisibility(vis);
        binding.btnDeleteCategory.setVisibility(vis);
    }

    private void updateModelActionButtons() {
        int vis = selectedModelId != null ? View.VISIBLE : View.GONE;
        binding.btnRenameModel.setVisibility(vis);
        binding.btnDeleteModel.setVisibility(vis);
    }

    /**
     * Models only come into play when the selected category has MORE THAN ONE model.
     * For categories with 0 or 1 models, the model dropdown stays hidden and the user
     * can optionally add models (requiring 2+ total) if this category has multiple models.
     */
    private void populateModelSpinner(Long groupId, Long preselectModelId) {
        filteredModels.clear();
        if (groupId != null) {
            for (ItemModelEntity m : allModels) {
                if (m.groupId == groupId) {
                    filteredModels.add(m);
                }
            }
        }

        if (groupId == null) {
            selectedModelId = null;
            binding.layoutModelSection.setVisibility(View.GONE);
            binding.layoutSingleModelActions.setVisibility(View.GONE);
            binding.btnRemoveSingleModel.setVisibility(View.GONE);
            binding.tvModelHint.setVisibility(View.GONE);
            return;
        }

        if (!InventoryRepository.shouldShowModelsForCategory(filteredModels.size())) {
            selectedModelId = null;
            binding.layoutModelSection.setVisibility(View.GONE);
            binding.layoutSingleModelActions.setVisibility(View.VISIBLE);
            binding.tvModelHint.setVisibility(View.VISIBLE);
            if (filteredModels.size() == 1) {
                String soleModelName = filteredModels.get(0).modelName;
                binding.tvModelHint.setText("1 model (\"" + soleModelName
                        + "\") saved — add at least 1 more model for models to apply, or remove it.");
                binding.btnRemoveSingleModel.setText("Remove \"" + soleModelName + "\"");
                binding.btnRemoveSingleModel.setVisibility(View.VISIBLE);
            } else {
                binding.tvModelHint.setText("Single-type category — models only appear when a category has more than one model.");
                binding.btnRemoveSingleModel.setVisibility(View.GONE);
            }
            return;
        }

        // Category has more than 1 model -> show model selector and rename/add/remove actions.
        binding.layoutModelSection.setVisibility(View.VISIBLE);
        binding.layoutSingleModelActions.setVisibility(View.GONE);
        binding.btnRemoveSingleModel.setVisibility(View.GONE);
        binding.tvModelHint.setVisibility(View.GONE);

        List<String> labels = new ArrayList<>();
        labels.add("Select Model (Optional)");
        int targetIndex = 0;
        for (int i = 0; i < filteredModels.size(); i++) {
            ItemModelEntity m = filteredModels.get(i);
            labels.add(m.modelName);
            if (preselectModelId != null && m.modelId == preselectModelId) {
                targetIndex = i + 1;
            }
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels);
        binding.spModel.setOnItemSelectedListener(null);
        binding.spModel.setAdapter(adapter);
        binding.spModel.setSelection(targetIndex, false);
        selectedModelId = targetIndex == 0 ? null : filteredModels.get(targetIndex - 1).modelId;
        updateModelActionButtons();

        binding.spModel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == 0) {
                    selectedModelId = null;
                } else {
                    ItemModelEntity model = filteredModels.get(position - 1);
                    selectedModelId = model.modelId;
                    if (!suppressAutoPriceFill && model.defaultStandardPrice != null && isPriceEmpty()) {
                        binding.etStandardPrice.setText(String.format(Locale.US, "%.2f", model.defaultStandardPrice));
                    }
                }
                updateModelActionButtons();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void selectGroupInSpinner(Long targetGroupId, Long targetModelId) {
        if (targetGroupId == null) {
            selectedGroupId = null;
            selectedModelId = null;
            binding.spGroup.setSelection(0, false);
            updateCategoryActionButtons();
            populateModelSpinner(null, null);
            return;
        }
        for (int i = 0; i < groups.size(); i++) {
            if (groups.get(i).groupId == targetGroupId) {
                selectedGroupId = targetGroupId;
                selectedModelId = targetModelId;
                binding.spGroup.setSelection(i + 1, false);
                updateCategoryActionButtons();
                populateModelSpinner(targetGroupId, targetModelId);
                return;
            }
        }
    }

    // --- User-Named Category & Model Dialogs ---

    private void showCreateCategoryDialog() {
        int pad = dpToPx(16);
        ScrollView scrollView = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);
        scrollView.addView(container);

        EditText etCategoryName = new EditText(this);
        etCategoryName.setHint("Category Name * (e.g., Headphones)");
        etCategoryName.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        container.addView(etCategoryName);

        EditText etDefaultPrice = new EditText(this);
        etDefaultPrice.setHint("Default Standard Price (Optional)");
        etDefaultPrice.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        container.addView(etDefaultPrice);

        CheckBox cbHasMultipleModels = new CheckBox(this);
        cbHasMultipleModels.setText("This category has more than one model");
        container.addView(cbHasMultipleModels);

        LinearLayout modelsContainer = new LinearLayout(this);
        modelsContainer.setOrientation(LinearLayout.VERTICAL);
        modelsContainer.setVisibility(View.GONE);
        container.addView(modelsContainer);

        TextView tvModelsHelp = new TextView(this);
        tvModelsHelp.setText("Name at least 2 models for this category:");
        tvModelsHelp.setPadding(0, dpToPx(8), 0, dpToPx(4));
        modelsContainer.addView(tvModelsHelp);

        List<EditText> modelInputs = new ArrayList<>();
        addModelInputField(modelsContainer, modelInputs, "Model 1 Name");
        addModelInputField(modelsContainer, modelInputs, "Model 2 Name");

        Button btnAddMoreModel = new Button(this);
        btnAddMoreModel.setText("+ Add Another Model");
        btnAddMoreModel.setOnClickListener(v ->
                addModelInputField(modelsContainer, modelInputs, "Model " + (modelInputs.size() + 1) + " Name"));
        modelsContainer.addView(btnAddMoreModel);

        cbHasMultipleModels.setOnCheckedChangeListener((btn, checked) ->
                modelsContainer.setVisibility(checked ? View.VISIBLE : View.GONE));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("New Category")
                .setView(scrollView)
                .setPositiveButton("Create", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String categoryName = etCategoryName.getText().toString().trim();
            if (categoryName.isEmpty()) {
                etCategoryName.setError("Enter a category name.");
                return;
            }
            Double defaultPrice = parseOptionalDouble(etDefaultPrice.getText().toString().trim());
            List<String> modelNames = new ArrayList<>();
            if (cbHasMultipleModels.isChecked()) {
                for (EditText input : modelInputs) {
                    modelNames.add(input.getText().toString());
                }
                List<String> uniqueModels = InventoryRepository.normalizeUniqueNames(modelNames);
                if (!InventoryRepository.shouldShowModelsForCategory(uniqueModels.size())) {
                    Toast.makeText(this, "Enter at least 2 different model names, or uncheck multiple models.", Toast.LENGTH_LONG).show();
                    return;
                }
                modelNames = uniqueModels;
            }

            repository.addGroupWithModels(categoryName, null, defaultPrice, modelNames, new InventoryRepository.ResultCallback<Long>() {
                @Override
                public void onSuccess(Long newGroupId) {
                    runOnUiThread(() -> {
                        pendingSelectGroupId = newGroupId;
                        pendingSelectModelId = null;
                        dialog.dismiss();
                        Toast.makeText(AddEditItemActivity.this, "Category \"" + categoryName + "\" created.", Toast.LENGTH_SHORT).show();
                    });
                }

                @Override
                public void onError(String message) {
                    runOnUiThread(() -> Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_LONG).show());
                }
            });
        }));

        dialog.show();
    }

    private void showRenameCategoryDialog() {
        ItemGroupEntity current = findSelectedGroup();
        if (current == null) return;

        EditText etNewName = new EditText(this);
        etNewName.setText(current.groupName);
        etNewName.setSelection(current.groupName.length());
        etNewName.setHint("Category Name");
        etNewName.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);

        LinearLayout wrapper = wrapDialogInput(etNewName);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Rename Category")
                .setView(wrapper)
                .setPositiveButton("Rename", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String newName = etNewName.getText().toString().trim();
            if (newName.isEmpty()) {
                etNewName.setError("Category name cannot be empty.");
                return;
            }
            long groupId = current.groupId;
            repository.renameGroup(groupId, newName, new InventoryRepository.ResultCallback<Void>() {
                @Override
                public void onSuccess(Void unused) {
                    runOnUiThread(() -> {
                        pendingSelectGroupId = groupId;
                        pendingSelectModelId = selectedModelId;
                        dialog.dismiss();
                        Toast.makeText(AddEditItemActivity.this, "Category renamed to \"" + newName + "\".", Toast.LENGTH_SHORT).show();
                    });
                }

                @Override
                public void onError(String message) {
                    runOnUiThread(() -> Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_LONG).show());
                }
            });
        }));
        dialog.show();
    }

    private void showAddModelsToCategoryDialog() {
        ItemGroupEntity current = findSelectedGroup();
        if (current == null) return;

        int pad = dpToPx(16);
        ScrollView scrollView = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);
        scrollView.addView(container);

        int existingCount = filteredModels.size();
        TextView tvIntro = new TextView(this);
        if (existingCount == 1) {
            tvIntro.setText("Existing model: \"" + filteredModels.get(0).modelName
                    + "\". Name at least 1 more model so \"" + current.groupName + "\" has multiple models:");
        } else {
            tvIntro.setText("Name at least 2 models for \"" + current.groupName + "\":");
        }
        container.addView(tvIntro);

        List<EditText> modelInputs = new ArrayList<>();
        int initialFields = Math.max(1, 2 - existingCount);
        for (int i = 0; i < initialFields; i++) {
            addModelInputField(container, modelInputs, "Model " + (existingCount + i + 1) + " Name");
        }

        Button btnAddMore = new Button(this);
        btnAddMore.setText("+ Add Another Model");
        btnAddMore.setOnClickListener(v ->
                addModelInputField(container, modelInputs, "Model " + (existingCount + modelInputs.size() + 1) + " Name"));
        container.addView(btnAddMore);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add Models to " + current.groupName)
                .setView(scrollView)
                .setPositiveButton("Save Models", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            List<String> entered = new ArrayList<>();
            for (EditText input : modelInputs) {
                entered.add(input.getText().toString());
            }
            long groupId = current.groupId;
            repository.addModelsToGroup(groupId, entered, new InventoryRepository.ResultCallback<List<Long>>() {
                @Override
                public void onSuccess(List<Long> insertedIds) {
                    runOnUiThread(() -> {
                        pendingSelectGroupId = groupId;
                        pendingSelectModelId = insertedIds != null && !insertedIds.isEmpty() ? insertedIds.get(0) : null;
                        dialog.dismiss();
                        Toast.makeText(AddEditItemActivity.this, "Models added to \"" + current.groupName + "\".", Toast.LENGTH_SHORT).show();
                    });
                }

                @Override
                public void onError(String message) {
                    runOnUiThread(() -> Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_LONG).show());
                }
            });
        }));
        dialog.show();
    }

    private void showAddSingleModelDialog() {
        ItemGroupEntity current = findSelectedGroup();
        if (current == null) return;

        int pad = dpToPx(16);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);

        EditText etModelName = new EditText(this);
        etModelName.setHint("Model Name *");
        etModelName.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        container.addView(etModelName);

        EditText etModelPrice = new EditText(this);
        etModelPrice.setHint("Default Standard Price (Optional)");
        etModelPrice.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        container.addView(etModelPrice);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("New Model in " + current.groupName)
                .setView(container)
                .setPositiveButton("Add", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String modelName = etModelName.getText().toString().trim();
            if (modelName.isEmpty()) {
                etModelName.setError("Enter a model name.");
                return;
            }
            Double defaultPrice = parseOptionalDouble(etModelPrice.getText().toString().trim());
            long groupId = current.groupId;
            repository.addModel(groupId, modelName, defaultPrice, new InventoryRepository.ResultCallback<Long>() {
                @Override
                public void onSuccess(Long modelId) {
                    runOnUiThread(() -> {
                        pendingSelectGroupId = groupId;
                        pendingSelectModelId = modelId;
                        dialog.dismiss();
                        Toast.makeText(AddEditItemActivity.this, "Model \"" + modelName + "\" added.", Toast.LENGTH_SHORT).show();
                    });
                }

                @Override
                public void onError(String message) {
                    runOnUiThread(() -> Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_LONG).show());
                }
            });
        }));
        dialog.show();
    }

    private void showRenameModelDialog() {
        ItemModelEntity current = findSelectedModel();
        if (current == null) return;

        EditText etNewName = new EditText(this);
        etNewName.setText(current.modelName);
        etNewName.setSelection(current.modelName.length());
        etNewName.setHint("Model Name");
        etNewName.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);

        LinearLayout wrapper = wrapDialogInput(etNewName);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Rename Model")
                .setView(wrapper)
                .setPositiveButton("Rename", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String newName = etNewName.getText().toString().trim();
            if (newName.isEmpty()) {
                etNewName.setError("Model name cannot be empty.");
                return;
            }
            long modelId = current.modelId;
            repository.renameModel(modelId, newName, new InventoryRepository.ResultCallback<Void>() {
                @Override
                public void onSuccess(Void unused) {
                    runOnUiThread(() -> {
                        pendingSelectModelId = modelId;
                        dialog.dismiss();
                        Toast.makeText(AddEditItemActivity.this, "Model renamed to \"" + newName + "\".", Toast.LENGTH_SHORT).show();
                    });
                }

                @Override
                public void onError(String message) {
                    runOnUiThread(() -> Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_LONG).show());
                }
            });
        }));
        dialog.show();
    }

    private void confirmDeleteCategory() {
        ItemGroupEntity current = findSelectedGroup();
        if (current == null) return;

        new AlertDialog.Builder(this)
                .setTitle("Remove Category")
                .setMessage("Remove category \"" + current.groupName + "\" and any models under it?\n\n"
                        + "Existing inventory items in this category will NOT be deleted — they will become Uncategorized.")
                .setPositiveButton("Remove", (dialog, which) ->
                        repository.deleteGroup(current.groupId, new InventoryRepository.ResultCallback<Void>() {
                            @Override
                            public void onSuccess(Void unused) {
                                runOnUiThread(() -> {
                                    selectedGroupId = null;
                                    selectedModelId = null;
                                    pendingSelectGroupId = null;
                                    pendingSelectModelId = null;
                                    Toast.makeText(AddEditItemActivity.this,
                                            "Category \"" + current.groupName + "\" removed.", Toast.LENGTH_SHORT).show();
                                });
                            }

                            @Override
                            public void onError(String message) {
                                runOnUiThread(() -> Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_LONG).show());
                            }
                        }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDeleteModel(ItemModelEntity model) {
        if (model == null) return;

        new AlertDialog.Builder(this)
                .setTitle("Remove Model")
                .setMessage("Remove model \"" + model.modelName + "\"?\n\n"
                        + "Items using this model will stay in their category. If fewer than 2 models remain, model selection will turn off for this category.")
                .setPositiveButton("Remove", (dialog, which) ->
                        repository.deleteModel(model.modelId, new InventoryRepository.ResultCallback<Integer>() {
                            @Override
                            public void onSuccess(Integer remainingCount) {
                                runOnUiThread(() -> {
                                    selectedModelId = null;
                                    pendingSelectModelId = null;
                                    String msg = remainingCount <= 1
                                            ? "Model \"" + model.modelName + "\" removed. Models hidden until 2+ models exist."
                                            : "Model \"" + model.modelName + "\" removed.";
                                    Toast.makeText(AddEditItemActivity.this, msg, Toast.LENGTH_SHORT).show();
                                });
                            }

                            @Override
                            public void onError(String message) {
                                runOnUiThread(() -> Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_LONG).show());
                            }
                        }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void addModelInputField(LinearLayout container, List<EditText> inputs, String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        inputs.add(et);
        int insertIndex = container.getChildCount();
        // Keep the "+ Add Another Model" button at the bottom of the container.
        if (insertIndex > 0 && container.getChildAt(insertIndex - 1) instanceof Button) {
            insertIndex -= 1;
        }
        container.addView(et, insertIndex);
    }

    private LinearLayout wrapDialogInput(EditText input) {
        int pad = dpToPx(16);
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setPadding(pad, pad, pad, pad);
        wrapper.addView(input);
        return wrapper;
    }

    private ItemGroupEntity findSelectedGroup() {
        if (selectedGroupId == null) return null;
        for (ItemGroupEntity g : groups) {
            if (g.groupId == selectedGroupId) return g;
        }
        return null;
    }

    private ItemModelEntity findSelectedModel() {
        if (selectedModelId == null) return null;
        for (ItemModelEntity m : filteredModels) {
            if (m.modelId == selectedModelId) return m;
        }
        return null;
    }

    private Double parseOptionalDouble(String text) {
        if (text == null || text.isEmpty()) return null;
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    // --- Existing Item Loading & Deletion ---

    private void loadExistingItem() {
        repository.loadItemById(editingItemId, new InventoryRepository.ResultCallback<ItemEntity>() {
            @Override
            public void onSuccess(ItemEntity item) {
                runOnUiThread(() -> {
                    suppressAutoPriceFill = true;
                    binding.etItemName.setText(item.itemName);
                    binding.etSkuCode.setText(item.skuCode);
                    binding.etStandardPrice.setText(String.format(Locale.US, "%.2f", item.standardPrice));
                    binding.etStockQty.setText(String.valueOf(item.stockQuantity));
                    binding.etLookAlikeTag.setText(item.lookAlikeGroupTag != null ? item.lookAlikeGroupTag : "");
                    binding.etDistinguishingNote.setText(item.distinguishingNote != null ? item.distinguishingNote : "");
                    selectedImagePath = item.imagePath;
                    if (selectedImagePath != null && !selectedImagePath.isEmpty()) {
                        Glide.with(AddEditItemActivity.this).load(new File(selectedImagePath)).centerCrop().into(binding.ivPhotoPreview);
                    }
                    if (!modelsLoaded) {
                        pendingSelectModelId = item.modelId;
                    }
                    selectGroupInSpinner(item.groupId, item.modelId);
                    suppressAutoPriceFill = false;
                });
            }

            @Override
            public void onError(String message) {
            }
        });
    }

    private void confirmDeleteItem() {
        if (editingItemId <= 0) return;
        String itemName = binding.etItemName.getText() != null
                ? binding.etItemName.getText().toString().trim()
                : "this item";
        if (itemName.isEmpty()) itemName = "this item";

        new AlertDialog.Builder(this)
                .setTitle("Remove Item from Catalog")
                .setMessage("Remove \"" + itemName + "\" from your inventory catalog? This cannot be undone.")
                .setPositiveButton("Remove", (dialog, which) -> {
                    binding.btnDeleteItem.setEnabled(false);
                    binding.btnSaveItem.setEnabled(false);
                    repository.deleteItemById(editingItemId, new InventoryRepository.ResultCallback<Void>() {
                        @Override
                        public void onSuccess(Void unused) {
                            runOnUiThread(() -> {
                                Toast.makeText(AddEditItemActivity.this, "Item removed from catalog.", Toast.LENGTH_SHORT).show();
                                finish();
                            });
                        }

                        @Override
                        public void onError(String message) {
                            runOnUiThread(() -> {
                                binding.btnDeleteItem.setEnabled(true);
                                binding.btnSaveItem.setEnabled(true);
                                Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_LONG).show();
                            });
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private boolean isPriceEmpty() {
        return binding.etStandardPrice.getText() == null
                || binding.etStandardPrice.getText().toString().trim().isEmpty();
    }

    /**
     * Copies a chosen gallery image into private app storage so thumbnails work reliably offline.
     */
    private void copyPhotoLocally(Uri sourceUri) {
        try {
            File dir = new File(getFilesDir(), "product_photos");
            if (!dir.exists()) dir.mkdirs();
            File dest = new File(dir, "item_" + System.currentTimeMillis() + ".jpg");
            try (InputStream in = getContentResolver().openInputStream(sourceUri);
                 FileOutputStream out = new FileOutputStream(dest)) {
                if (in != null) {
                    byte[] buffer = new byte[4096];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                }
            }
            selectedImagePath = dest.getAbsolutePath();
            Glide.with(this).load(dest).centerCrop().into(binding.ivPhotoPreview);
        } catch (Exception e) {
            Toast.makeText(this, "Could not load selected photo.", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Enforces mandatory Standard Price (> 0.00) per Spec Section 5.2.D and TC-02.
     */
    private void validateAndSave() {
        binding.tilItemName.setError(null);
        binding.tilStandardPrice.setError(null);
        binding.tilStockQty.setError(null);

        String name = binding.etItemName.getText() != null ? binding.etItemName.getText().toString().trim() : "";
        String sku = binding.etSkuCode.getText() != null ? binding.etSkuCode.getText().toString().trim() : "";
        String priceStr = binding.etStandardPrice.getText() != null ? binding.etStandardPrice.getText().toString().trim() : "";
        String qtyStr = binding.etStockQty.getText() != null ? binding.etStockQty.getText().toString().trim() : "";

        if (name.isEmpty()) {
            binding.tilItemName.setError("Item name is required.");
            return;
        }

        double price;
        try {
            price = Double.parseDouble(priceStr);
        } catch (NumberFormatException e) {
            price = 0.0;
        }
        if (price <= 0.0) {
            binding.tilStandardPrice.setError("Standard Price is required and must be greater than 0.00.");
            audioFeedback.playWarningCue();
            return;
        }

        int stockQty;
        try {
            stockQty = Integer.parseInt(qtyStr);
        } catch (NumberFormatException e) {
            stockQty = -1;
        }
        if (stockQty < 0) {
            binding.tilStockQty.setError("Enter a valid stock quantity (0 or more).");
            return;
        }

        ItemEntity item = new ItemEntity();
        item.itemId = editingItemId;
        item.itemName = name;
        item.skuCode = sku;
        item.groupId = selectedGroupId; // Nullable = Uncategorized
        // Only save a model if the category has more than one model.
        item.modelId = InventoryRepository.shouldShowModelsForCategory(filteredModels.size())
                ? selectedModelId
                : null;
        item.standardPrice = price;
        item.stockQuantity = stockQty;
        item.lookAlikeGroupTag = binding.etLookAlikeTag.getText() != null
                ? binding.etLookAlikeTag.getText().toString().trim() : null;
        item.distinguishingNote = binding.etDistinguishingNote.getText() != null
                ? binding.etDistinguishingNote.getText().toString().trim() : null;
        item.imagePath = selectedImagePath;

        binding.btnSaveItem.setEnabled(false);
        repository.saveItem(item, new InventoryRepository.ResultCallback<Long>() {
            @Override
            public void onSuccess(Long id) {
                runOnUiThread(() -> {
                    audioFeedback.playSuccessCue();
                    Toast.makeText(AddEditItemActivity.this, "Item saved!", Toast.LENGTH_SHORT).show();
                    finish();
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    binding.btnSaveItem.setEnabled(true);
                    Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cameraOcrHelper != null) cameraOcrHelper.release();
        if (voiceInputHelper != null) voiceInputHelper.stopListening();
        if (audioFeedback != null) audioFeedback.shutdown();
    }
}
