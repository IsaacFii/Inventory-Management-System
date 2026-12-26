package com.shopims.app.ui.sales;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.tabs.TabLayout;
import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.databinding.FragmentSalesAnalyticsBinding;
import com.shopims.app.databinding.ItemTopSellerRowBinding;
import com.shopims.app.domain.security.SessionManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Multi-horizon Sales & Analytics Hub:
 * - Daily tab (Calendar Date Picker + attending staff names): available to ALL users
 * - Weekly, Monthly (with Most Sold Items leaderboard), and Yearly (End-of-Year Charts): ADMIN ONLY (TC-08)
 */
public class SalesAnalyticsFragment extends Fragment {

    private FragmentSalesAnalyticsBinding binding;
    private SalesViewModel viewModel;
    private SalesAdapter dailyAdapter;
    private TopSellerAdapter topSellerAdapter;
    private Calendar activeMonthCalendar;
    private boolean isAdmin;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentSalesAnalyticsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        SessionManager session = ((ShopImsApplication) requireActivity().getApplication()).getSessionManager();
        isAdmin = session.isAdmin();
        viewModel = new ViewModelProvider(this).get(SalesViewModel.class);
        activeMonthCalendar = Calendar.getInstance();

        setupTabs();
        setupDailySection();

        if (isAdmin) {
            setupAdminAnalyticsSections();
        }
    }

    private void setupTabs() {
        binding.tabSalesHorizon.removeAllTabs();
        binding.tabSalesHorizon.addTab(binding.tabSalesHorizon.newTab().setText("Daily"));

        // RBAC Enforcement (TC-08): Staff only sees Daily; Admins unlock Weekly, Monthly, Yearly.
        if (isAdmin) {
            binding.tabSalesHorizon.addTab(binding.tabSalesHorizon.newTab().setText("Weekly"));
            binding.tabSalesHorizon.addTab(binding.tabSalesHorizon.newTab().setText("Monthly"));
            binding.tabSalesHorizon.addTab(binding.tabSalesHorizon.newTab().setText("Yearly"));
        }

        binding.tabSalesHorizon.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                int pos = tab.getPosition();
                binding.paneDaily.setVisibility(pos == 0 ? View.VISIBLE : View.GONE);
                binding.paneWeekly.setVisibility(pos == 1 ? View.VISIBLE : View.GONE);
                binding.paneMonthly.setVisibility(pos == 2 ? View.VISIBLE : View.GONE);
                binding.paneYearlyContainer.setVisibility(pos == 3 ? View.VISIBLE : View.GONE);

                if (pos == 3 && getChildFragmentManager().findFragmentById(binding.paneYearlyContainer.getId()) == null) {
                    getChildFragmentManager()
                            .beginTransaction()
                            .replace(binding.paneYearlyContainer.getId(), new AnnualChartFragment())
                            .commit();
                }
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void setupDailySection() {
        dailyAdapter = new SalesAdapter();
        binding.rvDailySales.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvDailySales.setAdapter(dailyAdapter);

        viewModel.getSelectedDateIso().observe(getViewLifecycleOwner(), dateIso ->
                binding.tvSelectedDate.setText("Date: " + dateIso));

        viewModel.getDailySales().observe(getViewLifecycleOwner(), rows -> {
            dailyAdapter.submitList(rows);
            binding.tvDailyEmpty.setVisibility(rows == null || rows.isEmpty() ? View.VISIBLE : View.GONE);
        });

        viewModel.getDailySummary().observe(getViewLifecycleOwner(), summary -> {
            if (summary != null) {
                binding.tvDailySummary.setText(String.format(
                        Locale.getDefault(),
                        "Transactions: %d  |  Units: %d  |  Total: $%.2f",
                        summary.txCount,
                        summary.unitsSold,
                        summary.actualRevenue
                ));
            }
        });

        binding.btnPickDate.setOnClickListener(v -> showDatePicker());
    }

    private void showDatePicker() {
        Calendar cal = Calendar.getInstance();
        new DatePickerDialog(
                requireContext(),
                (view, year, month, dayOfMonth) -> {
                    String iso = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                    viewModel.setDateIso(iso);
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void setupAdminAnalyticsSections() {
        // Weekly 7-day rolling summary + discount variance
        binding.tvWeeklyRangeLabel.setText(viewModel.getWeekRangeLabel());
        viewModel.getWeeklySummary().observe(getViewLifecycleOwner(), summary -> {
            if (summary != null) {
                binding.tvWeeklyMetrics.setText(String.format(
                        Locale.getDefault(),
                        "Transactions: %d\n" +
                                "Units Sold: %d\n" +
                                "Standard Price Value: $%.2f\n" +
                                "Actual Collected Revenue: $%.2f\n" +
                                "Discount Variance: $%.2f",
                        summary.txCount,
                        summary.unitsSold,
                        summary.standardRevenue,
                        summary.actualRevenue,
                        summary.getDiscountVariance()
                ));
            }
        });

        // Monthly + Top Sellers leaderboard
        topSellerAdapter = new TopSellerAdapter();
        binding.rvTopSellers.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvTopSellers.setAdapter(topSellerAdapter);

        viewModel.getSelectedMonthIso().observe(getViewLifecycleOwner(), monthIso ->
                binding.tvSelectedMonth.setText(monthIso));

        viewModel.getMonthlySummary().observe(getViewLifecycleOwner(), summary -> {
            if (summary != null) {
                binding.tvMonthlySummary.setText(String.format(
                        Locale.getDefault(),
                        "Monthly Revenue: $%.2f  |  Sales: %d  |  Units: %d",
                        summary.actualRevenue,
                        summary.txCount,
                        summary.unitsSold
                ));
            }
        });

        viewModel.getMonthlyTopSellers().observe(getViewLifecycleOwner(), topSellerAdapter::submitList);

        binding.btnPrevMonth.setOnClickListener(v -> shiftMonth(-1));
        binding.btnNextMonth.setOnClickListener(v -> shiftMonth(1));
    }

    private void shiftMonth(int delta) {
        activeMonthCalendar.add(Calendar.MONTH, delta);
        String monthIso = new SimpleDateFormat("yyyy-MM", Locale.US).format(activeMonthCalendar.getTime());
        viewModel.setMonthIso(monthIso);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    private static class TopSellerAdapter extends RecyclerView.Adapter<TopSellerAdapter.Holder> {
        private final List<ReportModels.TopSellerRow> list = new ArrayList<>();

        void submitList(List<ReportModels.TopSellerRow> rows) {
            list.clear();
            if (rows != null) list.addAll(rows);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemTopSellerRowBinding b = ItemTopSellerRowBinding.inflate(
                    LayoutInflater.from(parent.getContext()),
                    parent,
                    false
            );
            return new Holder(b);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ReportModels.TopSellerRow row = list.get(position);
            holder.binding.tvRankBadge.setText("#" + (position + 1));
            holder.binding.tvTopItemName.setText(row.itemName);
            holder.binding.tvTopItemStats.setText(row.unitsSold + " units sold");
            holder.binding.tvTopItemRevenue.setText(String.format(Locale.getDefault(), "$%.2f", row.totalRevenue));
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            final ItemTopSellerRowBinding binding;

            Holder(ItemTopSellerRowBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }
    }
}
