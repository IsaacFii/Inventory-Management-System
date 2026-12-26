package com.shopims.app.ui.sales;

import android.content.DialogInterface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.ItemEntity;
import com.shopims.app.data.local.entity.SaleEntity;
import com.shopims.app.data.repository.InventoryRepository;
import com.shopims.app.data.repository.SalesRepository;
import com.shopims.app.databinding.BottomSheetCheckoutBinding;
import com.shopims.app.domain.security.SessionManager;
import com.shopims.app.hardware.AudioFeedbackManager;

import java.util.Locale;

/**
 * Checkout & Price Verification Bottom Sheet:
 * - Pre-fills Quantity = 1 with large stepper buttons
 * - Prominent "Sold at Standard Price?" checkbox checked by default
 * - Unchecking reveals the conditional discounted unit-price textbox and live-calculates Total
 * - Confirming atomically deducts stock, logs attending staff ID, and speaks confirmation via TTS
 */
public class CheckoutBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_ITEM_ID = "arg_item_id";
    private static final String ARG_CAPTURE_MODE = "arg_capture_mode";

    private BottomSheetCheckoutBinding binding;
    private InventoryRepository inventoryRepository;
    private SalesRepository salesRepository;
    private SessionManager sessionManager;
    private AudioFeedbackManager audioFeedback;

    private ItemEntity currentItem;
    private int quantity = 1;
    private String captureMode = SaleEntity.MODE_MANUAL;
    private Runnable onDismissCallback;

    public static CheckoutBottomSheet newInstance(long itemId, String captureMode) {
        CheckoutBottomSheet sheet = new CheckoutBottomSheet();
        Bundle args = new Bundle();
        args.putLong(ARG_ITEM_ID, itemId);
        args.putString(ARG_CAPTURE_MODE, captureMode);
        sheet.setArguments(args);
        return sheet;
    }

    public void setOnDismissCallback(Runnable callback) {
        this.onDismissCallback = callback;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = BottomSheetCheckoutBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ShopImsApplication app = (ShopImsApplication) requireActivity().getApplication();
        inventoryRepository = app.getInventoryRepository();
        salesRepository = app.getSalesRepository();
        sessionManager = app.getSessionManager();
        audioFeedback = new AudioFeedbackManager(requireContext());

        long itemId = getArguments() != null ? getArguments().getLong(ARG_ITEM_ID, -1L) : -1L;
        captureMode = getArguments() != null
                ? getArguments().getString(ARG_CAPTURE_MODE, SaleEntity.MODE_MANUAL)
                : SaleEntity.MODE_MANUAL;

        binding.chkStandardPrice.setChecked(true);
        binding.tilCustomPrice.setVisibility(View.GONE);

        // Progressive Disclosure (Spec Section 6.4): hide custom price box until unchecked.
        binding.chkStandardPrice.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                binding.tilCustomPrice.setVisibility(View.GONE);
                binding.etCustomPrice.setText("");
            } else {
                binding.tilCustomPrice.setVisibility(View.VISIBLE);
                binding.etCustomPrice.requestFocus();
            }
            recalculateSaleTotal();
        });

        binding.etCustomPrice.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                recalculateSaleTotal();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        binding.btnQtyMinus.setOnClickListener(v -> {
            if (quantity > 1) {
                quantity--;
                binding.tvQuantity.setText(String.valueOf(quantity));
                recalculateSaleTotal();
            }
        });

        binding.btnQtyPlus.setOnClickListener(v -> {
            if (currentItem != null && quantity < currentItem.stockQuantity) {
                quantity++;
                binding.tvQuantity.setText(String.valueOf(quantity));
                recalculateSaleTotal();
            } else {
                Toast.makeText(requireContext(), "Reached maximum available stock.", Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnConfirmSale.setOnClickListener(v -> confirmSale());

        inventoryRepository.loadItemById(itemId, new InventoryRepository.ResultCallback<ItemEntity>() {
            @Override
            public void onSuccess(ItemEntity item) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    currentItem = item;
                    binding.tvCheckoutItemName.setText(item.itemName);
                    binding.tvCheckoutStockInfo.setText(String.format(
                            Locale.getDefault(),
                            "In Stock: %d  •  Standard Price: $%.2f",
                            item.stockQuantity,
                            item.standardPrice
                    ));
                    binding.chkStandardPrice.setText(String.format(
                            Locale.getDefault(),
                            "Sold at Standard Price ($%.2f)?",
                            item.standardPrice
                    ));
                    if (item.stockQuantity <= 0) {
                        binding.btnConfirmSale.setEnabled(false);
                        binding.btnConfirmSale.setText("Out of Stock");
                    }
                    recalculateSaleTotal();
                });
            }

            @Override
            public void onError(String message) {
                if (isAdded()) {
                    requireActivity().runOnUiThread(() -> {
                        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                        dismiss();
                    });
                }
            }
        });
    }

    private void recalculateSaleTotal() {
        if (currentItem == null || binding == null) return;
        boolean useStandard = binding.chkStandardPrice.isChecked();
        double customPrice = parseCustomPrice();
        double totalSale = SalesRepository.calculateLineTotal(
                currentItem.standardPrice,
                useStandard,
                customPrice,
                quantity
        );
        binding.tvCalculatedTotal.setText(String.format(Locale.getDefault(), "Total: $%.2f", totalSale));
    }

    private double parseCustomPrice() {
        if (binding.etCustomPrice.getText() == null) return 0.0;
        String text = binding.etCustomPrice.getText().toString().trim();
        if (text.isEmpty()) return 0.0;
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private void confirmSale() {
        if (currentItem == null) return;
        boolean useStandard = binding.chkStandardPrice.isChecked();
        double customPrice = parseCustomPrice();

        if (!useStandard && customPrice <= 0.0) {
            binding.tilCustomPrice.setError("Enter a valid sold price greater than 0.00.");
            audioFeedback.playWarningCue();
            return;
        }

        binding.tilCustomPrice.setError(null);
        binding.btnConfirmSale.setEnabled(false);

        salesRepository.recordSale(
                currentItem,
                quantity,
                useStandard,
                customPrice,
                sessionManager.getUserId(),
                captureMode,
                new SalesRepository.SaleCallback() {
                    @Override
                    public void onSaleRecorded(long saleId, double totalAmount, int soldQty, String itemName) {
                        if (!isAdded()) return;
                        requireActivity().runOnUiThread(() -> {
                            audioFeedback.playSuccessCue();
                            audioFeedback.speak(String.format(
                                    Locale.US,
                                    "Sale recorded. Sold %d units, total %.2f dollars.",
                                    soldQty,
                                    totalAmount
                            ));
                            Toast.makeText(
                                    requireContext(),
                                    String.format(Locale.getDefault(), "Sale #%d recorded ($%.2f)", saleId, totalAmount),
                                    Toast.LENGTH_SHORT
                            ).show();
                            dismiss();
                        });
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded()) return;
                        requireActivity().runOnUiThread(() -> {
                            binding.btnConfirmSale.setEnabled(true);
                            audioFeedback.playWarningCue();
                            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                        });
                    }
                }
        );
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        if (onDismissCallback != null) {
            onDismissCallback.run();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (audioFeedback != null) audioFeedback.shutdown();
        binding = null;
    }
}
