package com.shopims.app.ui.home;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.ItemEntity;
import com.shopims.app.data.local.entity.SaleEntity;
import com.shopims.app.data.repository.InventoryRepository;
import com.shopims.app.databinding.FragmentHomeDashboardBinding;
import com.shopims.app.domain.security.SessionManager;
import com.shopims.app.hardware.VoiceInputHelper;
import com.shopims.app.ui.inventory.LookAlikeDisambiguationDialog;
import com.shopims.app.ui.sales.CheckoutBottomSheet;
import com.shopims.app.ui.sales.QuickSellHasteActivity;
import com.shopims.app.ui.sales.SalesAdapter;

import java.util.List;
import java.util.Locale;

/**
 * Primary Home / Quick-Sell Dashboard:
 * - Prominent Haste-Mode Camera Sell button + Floating Action Button
 * - Voice & text quick search bar with automatic Look-Alike disambiguation
 * - Today's summary card (Admin only)
 * - Recent sales feed showing attending staff member (visible to ALL users)
 */
public class HomeDashboardFragment extends Fragment {

    private FragmentHomeDashboardBinding binding;
    private HomeViewModel viewModel;
    private SalesAdapter salesAdapter;
    private VoiceInputHelper voiceInputHelper;
    private int latestLowStock = 0;
    private int latestDefective = 0;

    private final ActivityResultLauncher<String> micPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startVoiceSearch();
                } else {
                    Toast.makeText(requireContext(), "Microphone permission is needed for voice search.", Toast.LENGTH_SHORT).show();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ShopImsApplication app = (ShopImsApplication) requireActivity().getApplication();
        SessionManager session = app.getSessionManager();
        viewModel = new ViewModelProvider(this).get(HomeViewModel.class);
        voiceInputHelper = new VoiceInputHelper(requireContext());

        binding.tvWelcomeUser.setText(String.format(
                Locale.getDefault(),
                "Hello, %s (%s)",
                session.getFullName(),
                session.getRole()
        ));

        // Open Haste-Mode Camera Sell from either main button or bottom-right FAB.
        View.OnClickListener openHasteSell = v ->
                startActivity(new Intent(requireContext(), QuickSellHasteActivity.class));
        binding.btnHasteCameraSell.setOnClickListener(openHasteSell);
        binding.fabQuickSell.setOnClickListener(openHasteSell);

        // Quick manual search + checkout
        binding.btnSearchSell.setOnClickListener(v -> runQuickSearch());
        binding.btnVoiceSearch.setOnClickListener(v -> requestMicAndListen());

        // Recent sales list
        salesAdapter = new SalesAdapter();
        binding.rvRecentSales.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvRecentSales.setAdapter(salesAdapter);

        viewModel.getRecentSales().observe(getViewLifecycleOwner(), rows -> {
            salesAdapter.submitList(rows);
            boolean empty = rows == null || rows.isEmpty();
            binding.tvEmptySales.setVisibility(empty ? View.VISIBLE : View.GONE);
        });

        // Today's shop-wide summary card is Admin-only per RBAC matrix.
        if (session.isAdmin()) {
            binding.cardAdminTodaySummary.setVisibility(View.VISIBLE);
            viewModel.getTodaySummary().observe(getViewLifecycleOwner(), summary -> {
                if (summary != null) {
                    binding.tvTodaySummaryMetrics.setText(String.format(
                            Locale.getDefault(),
                            "Revenue: $%.2f  |  Sales: %d  |  Units: %d",
                            summary.actualRevenue,
                            summary.txCount,
                            summary.unitsSold
                    ));
                }
            });
            viewModel.getLowStockCount().observe(getViewLifecycleOwner(), count -> {
                latestLowStock = count != null ? count : 0;
                updateAlertsText();
            });
            viewModel.getDefectiveReturnsCount().observe(getViewLifecycleOwner(), count -> {
                latestDefective = count != null ? count : 0;
                updateAlertsText();
            });
        }
    }

    private void updateAlertsText() {
        if (binding != null) {
            binding.tvAlertsSummary.setText(String.format(
                    Locale.getDefault(),
                    "Low Stock Items (<=3): %d  |  Flagged Defective Returns: %d",
                    latestLowStock,
                    latestDefective
            ));
        }
    }

    private void requestMicAndListen() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            startVoiceSearch();
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
        }
    }

    private void startVoiceSearch() {
        voiceInputHelper.startListening(new VoiceInputHelper.VoiceCallback() {
            @Override
            public void onListeningStarted() {
                Toast.makeText(requireContext(), "Listening... Say the item name", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onSpeechResult(String spokenText) {
                if (binding != null) {
                    binding.etQuickSearch.setText(spokenText);
                    runQuickSearch();
                }
            }

            @Override
            public void onSpeechError(String message) {
                if (isAdded()) {
                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void runQuickSearch() {
        String query = binding.etQuickSearch.getText() != null
                ? binding.etQuickSearch.getText().toString().trim() : "";

        viewModel.getInventoryRepository().searchWithLookAlikes(query, new InventoryRepository.ResultCallback<List<ItemEntity>>() {
            @Override
            public void onSuccess(List<ItemEntity> matches) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (matches == null || matches.isEmpty()) {
                        Toast.makeText(requireContext(), "No matching items found.", Toast.LENGTH_SHORT).show();
                    } else if (matches.size() == 1) {
                        openCheckout(matches.get(0));
                    } else {
                        // Multiple matches or Look-Alike twins -> show disambiguation picker.
                        LookAlikeDisambiguationDialog.show(requireContext(), matches, HomeDashboardFragment.this::openCheckout);
                    }
                });
            }

            @Override
            public void onError(String message) {
                if (isAdded()) {
                    requireActivity().runOnUiThread(() ->
                            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show());
                }
            }
        });
    }

    private void openCheckout(ItemEntity item) {
        CheckoutBottomSheet.newInstance(item.itemId, SaleEntity.MODE_MANUAL)
                .show(getParentFragmentManager(), "checkout_sheet");
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (voiceInputHelper != null) {
            voiceInputHelper.stopListening();
        }
        binding = null;
    }
}
