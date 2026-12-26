package com.shopims.app.ui.returns;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.shopims.app.R;
import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.ItemEntity;
import com.shopims.app.data.local.entity.ReturnedGoodEntity;
import com.shopims.app.data.repository.InventoryRepository;
import com.shopims.app.data.repository.ReturnRepository;
import com.shopims.app.databinding.ActivityLogReturnBinding;
import com.shopims.app.domain.security.SessionManager;
import com.shopims.app.hardware.AudioFeedbackManager;
import com.shopims.app.hardware.VoiceInputHelper;
import com.shopims.app.ui.sales.QuickSellHasteActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * Logs a returned item into the Returned Goods Quarantine module with 4 structured reasons:
 * 1) Non-Functioning Product -> automatically flagged defective, stock unchanged (TC-05)
 * 2) No problem, refund      -> logged + eligible to re-add to original category stock (TC-06)
 * 3) Exchange other item     -> logged + re-add to stock + prompt 'Sell Replacement Item' (TC-06)
 * 4) Others                  -> reveals mandatory custom reason textbox with voice dictation (TC-07)
 */
public class LogReturnActivity extends AppCompatActivity {

    private ActivityLogReturnBinding binding;
    private InventoryRepository inventoryRepository;
    private ReturnRepository returnRepository;
    private SessionManager sessionManager;
    private VoiceInputHelper voiceInputHelper;
    private AudioFeedbackManager audioFeedback;

    private final List<ItemEntity> catalogItems = new ArrayList<>();

    private final ActivityResultLauncher<String> micPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startVoiceReasonDictation();
                } else {
                    Toast.makeText(this, "Microphone permission is required for dictation.", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLogReturnBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        binding.toolbar.setNavigationOnClickListener(v -> finish());

        ShopImsApplication app = (ShopImsApplication) getApplication();
        inventoryRepository = app.getInventoryRepository();
        returnRepository = app.getReturnRepository();
        sessionManager = app.getSessionManager();
        voiceInputHelper = new VoiceInputHelper(this);
        audioFeedback = new AudioFeedbackManager(this);

        loadCatalogItems();
        setupReasonRadioListener();

        binding.btnVoiceReason.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                startVoiceReasonDictation();
            } else {
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO);
            }
        });

        binding.btnSubmitReturn.setOnClickListener(v -> submitReturn());
    }

    private void loadCatalogItems() {
        inventoryRepository.getAllItemsAsync(new InventoryRepository.ResultCallback<List<ItemEntity>>() {
            @Override
            public void onSuccess(List<ItemEntity> items) {
                runOnUiThread(() -> {
                    catalogItems.clear();
                    List<String> labels = new ArrayList<>();
                    if (items != null) {
                        catalogItems.addAll(items);
                        for (ItemEntity item : items) {
                            labels.add(item.itemName + " (Stock: " + item.stockQuantity + ")");
                        }
                    }
                    if (labels.isEmpty()) {
                        labels.add("No items in inventory yet");
                        binding.btnSubmitReturn.setEnabled(false);
                    }
                    ArrayAdapter<String> adapter = new ArrayAdapter<>(
                            LogReturnActivity.this,
                            android.R.layout.simple_spinner_dropdown_item,
                            labels
                    );
                    binding.spReturnItem.setAdapter(adapter);
                });
            }

            @Override
            public void onError(String message) {
            }
        });
    }

    /**
     * Progressive Disclosure: show/hide custom textbox and restock checkbox based on selected reason.
     */
    private void setupReasonRadioListener() {
        binding.rgReturnReason.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rbNonFunctioning) {
                binding.layoutCustomReason.setVisibility(View.GONE);
                binding.chkRestockImmediately.setVisibility(View.GONE);
                binding.chkRestockImmediately.setChecked(false);
                binding.tvReturnPolicyHint.setText("DEFECTIVE QUARANTINE: Item will be flagged 'NOT WORKING / DEFECTIVE' and will NOT be added back to active stock.");
            } else if (checkedId == R.id.rbRefundNoIssue) {
                binding.layoutCustomReason.setVisibility(View.GONE);
                binding.chkRestockImmediately.setVisibility(View.VISIBLE);
                binding.chkRestockImmediately.setChecked(true);
                binding.tvReturnPolicyHint.setText("REFUND AUDIT: Logged in Returned Goods. Keep checked to immediately re-add to original Group/Model stock.");
            } else if (checkedId == R.id.rbExchangeOther) {
                binding.layoutCustomReason.setVisibility(View.GONE);
                binding.chkRestockImmediately.setVisibility(View.VISIBLE);
                binding.chkRestockImmediately.setChecked(true);
                binding.tvReturnPolicyHint.setText("EXCHANGE: Re-adds working item to stock and gives an instant shortcut to sell the replacement item.");
            } else if (checkedId == R.id.rbOthers) {
                binding.layoutCustomReason.setVisibility(View.VISIBLE);
                binding.chkRestockImmediately.setVisibility(View.GONE);
                binding.chkRestockImmediately.setChecked(false);
                binding.tvReturnPolicyHint.setText("CUSTOM REASON: Explain the exact reason (or use microphone). Saved in Returned Goods pending Admin inspection.");
            }
        });
    }

    private void startVoiceReasonDictation() {
        voiceInputHelper.startListening(new VoiceInputHelper.VoiceCallback() {
            @Override
            public void onListeningStarted() {
                Toast.makeText(LogReturnActivity.this, "Listening for return reason...", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onSpeechResult(String spokenText) {
                binding.etCustomReason.setText(spokenText);
            }

            @Override
            public void onSpeechError(String message) {
                Toast.makeText(LogReturnActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void submitReturn() {
        if (catalogItems.isEmpty()) return;
        int idx = binding.spReturnItem.getSelectedItemPosition();
        if (idx < 0 || idx >= catalogItems.size()) return;
        ItemEntity selectedItem = catalogItems.get(idx);

        int qty;
        try {
            qty = Integer.parseInt(binding.etReturnQty.getText() != null
                    ? binding.etReturnQty.getText().toString().trim() : "0");
        } catch (NumberFormatException e) {
            qty = 0;
        }
        if (qty <= 0) {
            Toast.makeText(this, "Quantity must be at least 1.", Toast.LENGTH_SHORT).show();
            return;
        }

        Long optionalSaleId = null;
        String saleStr = binding.etOptionalSaleId.getText() != null
                ? binding.etOptionalSaleId.getText().toString().trim() : "";
        if (!saleStr.isEmpty()) {
            try {
                optionalSaleId = Long.parseLong(saleStr);
            } catch (NumberFormatException ignored) {
            }
        }

        String reasonCode = getSelectedReasonCode();
        String customText = binding.etCustomReason.getText() != null
                ? binding.etCustomReason.getText().toString().trim() : "";

        // TC-07 enforcement: 'Others' requires non-empty explanation before submission.
        if (ReturnedGoodEntity.REASON_OTHERS.equals(reasonCode) && customText.isEmpty()) {
            binding.tilCustomReason.setError("Please explain the return reason.");
            audioFeedback.playWarningCue();
            return;
        }
        binding.tilCustomReason.setError(null);

        boolean restockNow = binding.chkRestockImmediately.getVisibility() == View.VISIBLE
                && binding.chkRestockImmediately.isChecked();

        binding.btnSubmitReturn.setEnabled(false);
        returnRepository.logReturn(
                selectedItem.itemId,
                optionalSaleId,
                qty,
                reasonCode,
                customText,
                restockNow,
                sessionManager.getUserId(),
                new ReturnRepository.ReturnCallback() {
                    @Override
                    public void onSuccess(long returnId, boolean restocked) {
                        runOnUiThread(() -> {
                            if (ReturnedGoodEntity.REASON_NON_FUNCTIONING.equals(reasonCode)) {
                                audioFeedback.playWarningCue();
                                Toast.makeText(
                                        LogReturnActivity.this,
                                        "Flagged as NOT WORKING / DEFECTIVE and quarantined.",
                                        Toast.LENGTH_LONG
                                ).show();
                                finish();
                            } else if (ReturnedGoodEntity.REASON_EXCHANGE_OTHER_ITEM.equals(reasonCode)) {
                                audioFeedback.playSuccessCue();
                                showExchangeReplacementPrompt();
                            } else {
                                audioFeedback.playSuccessCue();
                                String msg = restocked
                                        ? "Return logged and re-added to active stock."
                                        : "Return logged in Returned Goods quarantine.";
                                Toast.makeText(LogReturnActivity.this, msg, Toast.LENGTH_SHORT).show();
                                finish();
                            }
                        });
                    }

                    @Override
                    public void onError(String message) {
                        runOnUiThread(() -> {
                            binding.btnSubmitReturn.setEnabled(true);
                            audioFeedback.playWarningCue();
                            Toast.makeText(LogReturnActivity.this, message, Toast.LENGTH_LONG).show();
                        });
                    }
                }
        );
    }

    private String getSelectedReasonCode() {
        int id = binding.rgReturnReason.getCheckedRadioButtonId();
        if (id == R.id.rbNonFunctioning) return ReturnedGoodEntity.REASON_NON_FUNCTIONING;
        if (id == R.id.rbExchangeOther) return ReturnedGoodEntity.REASON_EXCHANGE_OTHER_ITEM;
        if (id == R.id.rbOthers) return ReturnedGoodEntity.REASON_OTHERS;
        return ReturnedGoodEntity.REASON_REFUND_NO_ISSUE;
    }

    /**
     * Offers the immediate 'Sell Replacement Item' shortcut required for Exchange returns.
     */
    private void showExchangeReplacementPrompt() {
        new AlertDialog.Builder(this)
                .setTitle("Exchange Return Logged")
                .setMessage("The returned item has been logged. Would you like to sell the replacement item now?")
                .setPositiveButton("Sell Replacement Item", (d, w) -> {
                    startActivity(new Intent(this, QuickSellHasteActivity.class));
                    finish();
                })
                .setNegativeButton("Done", (d, w) -> finish())
                .setCancelable(false)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (voiceInputHelper != null) voiceInputHelper.stopListening();
        if (audioFeedback != null) audioFeedback.shutdown();
    }
}
