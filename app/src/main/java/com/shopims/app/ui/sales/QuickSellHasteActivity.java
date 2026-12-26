package com.shopims.app.ui.sales;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.ItemEntity;
import com.shopims.app.data.local.entity.SaleEntity;
import com.shopims.app.data.repository.InventoryRepository;
import com.shopims.app.databinding.ActivityQuickSellHasteBinding;
import com.shopims.app.domain.classifier.ClassificationResult;
import com.shopims.app.hardware.AudioFeedbackManager;
import com.shopims.app.hardware.CameraOcrHelper;
import com.shopims.app.ui.inventory.LookAlikeDisambiguationDialog;

import java.util.List;

/**
 * Haste-Mode Camera Checkout screen:
 * Uses CameraX + on-device ML Kit OCR to recognize a product's label rapidly,
 * plays a confirmation beep + vibration, handles look-alike twin confirmation if needed,
 * and opens CheckoutBottomSheet pre-filled with Quantity = 1.
 */
public class QuickSellHasteActivity extends AppCompatActivity {

    private ActivityQuickSellHasteBinding binding;
    private InventoryRepository inventoryRepository;
    private CameraOcrHelper cameraOcrHelper;
    private AudioFeedbackManager audioFeedback;

    private final ActivityResultLauncher<String> cameraPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startLiveScanner();
                } else {
                    Toast.makeText(this, "Camera permission is required for Haste-Mode Sell.", Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityQuickSellHasteBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        binding.toolbar.setNavigationOnClickListener(v -> finish());

        inventoryRepository = ((ShopImsApplication) getApplication()).getInventoryRepository();
        cameraOcrHelper = new CameraOcrHelper(this);
        audioFeedback = new AudioFeedbackManager(this);

        // Fallback button lets staff pick manually from all catalog items if label is damaged.
        binding.btnManualPickFallback.setOnClickListener(v -> openManualCatalogPicker());

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startLiveScanner();
        } else {
            cameraPermLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void startLiveScanner() {
        cameraOcrHelper.startCamera(this, binding.previewViewHaste, new CameraOcrHelper.OcrListener() {
            @Override
            public void onTextDetected(String detectedText) {
                runOnUiThread(() -> binding.tvLastDetectedText.setText(
                        "Detected text: " + detectedText.replace("\n", " ")
                ));

                inventoryRepository.classifyOcrText(detectedText, new InventoryRepository.ResultCallback<ClassificationResult>() {
                    @Override
                    public void onSuccess(ClassificationResult result) {
                        if (result.matchedItems.isEmpty()) {
                            return; // Keep scanning smoothly until an inventory item matches.
                        }
                        cameraOcrHelper.pauseScanning();
                        runOnUiThread(() -> handleMatchedCandidates(result.matchedItems));
                    }

                    @Override
                    public void onError(String message) {
                    }
                });
            }

            @Override
            public void onCameraError(String message) {
                runOnUiThread(() -> Toast.makeText(QuickSellHasteActivity.this, message, Toast.LENGTH_LONG).show());
            }
        });
    }

    private void handleMatchedCandidates(List<ItemEntity> matches) {
        audioFeedback.playSuccessCue();

        if (matches.size() == 1) {
            openCheckoutSheet(matches.get(0));
        } else {
            // Multiple close matches or Look-Alike twins detected -> show visual card picker.
            LookAlikeDisambiguationDialog.show(this, matches, this::openCheckoutSheet);
        }
    }

    private void openCheckoutSheet(ItemEntity item) {
        CheckoutBottomSheet sheet = CheckoutBottomSheet.newInstance(item.itemId, SaleEntity.MODE_CAMERA_HASTE);
        sheet.setOnDismissCallback(() -> cameraOcrHelper.resumeScanning());
        sheet.show(getSupportFragmentManager(), "haste_checkout_sheet");
    }

    private void openManualCatalogPicker() {
        cameraOcrHelper.pauseScanning();
        inventoryRepository.getAllItemsAsync(new InventoryRepository.ResultCallback<List<ItemEntity>>() {
            @Override
            public void onSuccess(List<ItemEntity> items) {
                runOnUiThread(() -> {
                    if (items == null || items.isEmpty()) {
                        Toast.makeText(QuickSellHasteActivity.this, "No items in inventory yet.", Toast.LENGTH_SHORT).show();
                        cameraOcrHelper.resumeScanning();
                    } else {
                        LookAlikeDisambiguationDialog.show(QuickSellHasteActivity.this, items, selected -> openCheckoutSheet(selected));
                    }
                });
            }

            @Override
            public void onError(String message) {
                cameraOcrHelper.resumeScanning();
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cameraOcrHelper != null) cameraOcrHelper.release();
        if (audioFeedback != null) audioFeedback.shutdown();
    }
}
