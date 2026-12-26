package com.shopims.app.ui.inventory;

import android.Manifest;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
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
 * - Manual Entry OR Live CameraX + ML Kit OCR Auto-Classification toggle
 * - Optional Group & Model (defaults cleanly to Uncategorized)
 * - Auto-fill default standard price from Group/Model while enforcing Standard Price > 0 (TC-02)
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
    private Long selectedGroupId = null;
    private Long selectedModelId = null;
    private String selectedImagePath = null;
    private boolean suppressAutoPriceFill = false;

    private final ActivityResultLauncher<String> cameraPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startOcrScanner();
                } else {
                    Toast.makeText(this, "Camera permission is required for OCR scanning.", Toast.LENGTH_SHORT).show();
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
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                        == PackageManager.PERMISSION_GRANTED) {
                    startOcrScanner();
                } else {
                    cameraPermLauncher.launch(Manifest.permission.CAMERA);
                }
            } else {
                binding.cardCameraOcr.setVisibility(View.GONE);
                if (cameraOcrHelper != null) {
                    cameraOcrHelper.pauseScanning();
                }
            }
        });
    }

    private void startOcrScanner() {
        if (cameraOcrHelper == null) {
            cameraOcrHelper = new CameraOcrHelper(this);
        }
        cameraOcrHelper.resumeScanning();
        cameraOcrHelper.startCamera(this, binding.previewViewAdd, new CameraOcrHelper.OcrListener() {
            @Override
            public void onTextDetected(String detectedText) {
                // Pause briefly while classifying so we don't overwrite the form rapidly.
                cameraOcrHelper.pauseScanning();
                repository.classifyOcrText(detectedText, new InventoryRepository.ResultCallback<ClassificationResult>() {
                    @Override
                    public void onSuccess(ClassificationResult result) {
                        runOnUiThread(() -> applyOcrClassification(detectedText, result));
                    }

                    @Override
                    public void onError(String message) {
                        cameraOcrHelper.resumeScanning();
                    }
                });
            }

            @Override
            public void onCameraError(String message) {
                runOnUiThread(() -> Toast.makeText(AddEditItemActivity.this, message, Toast.LENGTH_SHORT).show());
            }
        });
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
            binding.tvOcrStatus.setText("Auto-classified from label: \"" + firstLine + "\"");
        } else {
            binding.tvOcrStatus.setText("Scanned \"" + firstLine + "\" — defaulted to Uncategorized.");
        }
    }

    private void setupButtons() {
        binding.btnVoiceName.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                startVoiceNameInput();
            } else {
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO);
            }
        });

        binding.btnPickPhoto.setOnClickListener(v -> imagePickerLauncher.launch("image/*"));
        binding.btnSaveItem.setOnClickListener(v -> validateAndSave());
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
            if (editingItemId > 0) {
                loadExistingItem();
            }
        });

        repository.observeAllModels().observe(this, loadedModels -> {
            allModels.clear();
            if (loadedModels != null) allModels.addAll(loadedModels);
            populateModelSpinner(selectedGroupId, selectedModelId);
        });
    }

    private void populateGroupSpinner() {
        List<String> labels = new ArrayList<>();
        labels.add("None (Uncategorized)");
        for (ItemGroupEntity g : groups) {
            labels.add(g.groupName);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels);
        binding.spGroup.setAdapter(adapter);
        binding.spGroup.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == 0) {
                    selectedGroupId = null;
                    selectedModelId = null;
                } else {
                    ItemGroupEntity group = groups.get(position - 1);
                    selectedGroupId = group.groupId;
                    if (!suppressAutoPriceFill && group.defaultStandardPrice != null && isPriceEmpty()) {
                        binding.etStandardPrice.setText(String.format(Locale.US, "%.2f", group.defaultStandardPrice));
                    }
                }
                populateModelSpinner(selectedGroupId, selectedModelId);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void populateModelSpinner(Long groupId, Long preselectModelId) {
        filteredModels.clear();
        List<String> labels = new ArrayList<>();
        labels.add("None");

        int targetIndex = 0;
        if (groupId != null) {
            for (ItemModelEntity m : allModels) {
                if (m.groupId == groupId) {
                    filteredModels.add(m);
                    labels.add(m.modelName);
                    if (preselectModelId != null && m.modelId == preselectModelId) {
                        targetIndex = filteredModels.size();
                    }
                }
            }
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels);
        binding.spModel.setAdapter(adapter);
        binding.spModel.setSelection(targetIndex);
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
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void selectGroupInSpinner(Long targetGroupId, Long targetModelId) {
        if (targetGroupId == null) {
            binding.spGroup.setSelection(0);
            return;
        }
        for (int i = 0; i < groups.size(); i++) {
            if (groups.get(i).groupId == targetGroupId) {
                selectedGroupId = targetGroupId;
                selectedModelId = targetModelId;
                binding.spGroup.setSelection(i + 1);
                populateModelSpinner(targetGroupId, targetModelId);
                return;
            }
        }
    }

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
                        Glide.with(AddEditItemActivity.this).load(new File(selectedImagePath)).into(binding.ivPhotoPreview);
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
        item.modelId = selectedModelId;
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
