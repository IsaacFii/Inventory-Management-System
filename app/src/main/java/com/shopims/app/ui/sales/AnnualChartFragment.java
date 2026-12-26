package com.shopims.app.ui.sales;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.databinding.FragmentAnnualChartBinding;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * End-of-Year Admin Graphical Analytics (MPAndroidChart):
 * 1) Busiest Months BarChart (Jan-Dec) highlighting peak busiest month(s) in Gold (#D97706) vs Teal (#007791)
 * 2) Quarterly Profitability BarChart (Q1-Q4) identifying the most fruitful quarter of the year.
 */
public class AnnualChartFragment extends Fragment {

    private static final String[] MONTH_NAMES = {
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    };

    private static final String[] QUARTER_LABELS = {
            "Q1 (Jan-Mar)", "Q2 (Apr-Jun)", "Q3 (Jul-Sep)", "Q4 (Oct-Dec)"
    };

    private FragmentAnnualChartBinding binding;
    private SalesViewModel viewModel;
    private int currentYear;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentAnnualChartBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(requireParentFragment()).get(SalesViewModel.class);
        currentYear = Calendar.getInstance().get(Calendar.YEAR);

        binding.btnPrevYear.setOnClickListener(v -> {
            currentYear--;
            viewModel.setYear(currentYear);
        });
        binding.btnNextYear.setOnClickListener(v -> {
            currentYear++;
            viewModel.setYear(currentYear);
        });

        viewModel.getSelectedYear().observe(getViewLifecycleOwner(), year -> {
            if (year != null) {
                currentYear = year;
                binding.tvSelectedYear.setText(year + " Annual Analytics");
            }
        });

        viewModel.getYearlySummary().observe(getViewLifecycleOwner(), summary -> {
            if (summary != null) {
                binding.tvAnnualSummary.setText(String.format(
                        Locale.getDefault(),
                        "Annual Revenue: $%.2f  |  Transactions: %d  |  Units Sold: %d",
                        summary.actualRevenue,
                        summary.txCount,
                        summary.unitsSold
                ));
            }
        });

        viewModel.getAnnualMonthlyMetrics().observe(getViewLifecycleOwner(), metrics ->
                renderAnnualBarChart(binding.barChartMonthly, metrics));

        viewModel.getAnnualQuarterlyMetrics().observe(getViewLifecycleOwner(), metrics ->
                renderQuarterlyChart(binding.barChartQuarterly, metrics));
    }

    /**
     * Renders Jan-Dec monthly bar chart and highlights the busiest month (highest transaction count)
     * in Accent Gold (#D97706) per Spec Section 6.5.
     */
    private void renderAnnualBarChart(BarChart chart, List<ReportModels.MonthlyMetric> metrics) {
        double[] monthRevenue = new double[12];
        int[] monthTx = new int[12];

        if (metrics != null) {
            for (ReportModels.MonthlyMetric m : metrics) {
                // label is "YYYY-MM"
                if (m.label != null && m.label.length() >= 7) {
                    try {
                        int monthIndex = Integer.parseInt(m.label.substring(5, 7)) - 1;
                        if (monthIndex >= 0 && monthIndex < 12) {
                            monthRevenue[monthIndex] = m.revenue;
                            monthTx[monthIndex] = m.txCount;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }

        List<BarEntry> entries = new ArrayList<>();
        int busiestIdx = -1;
        int maxTx = 0;

        for (int i = 0; i < 12; i++) {
            entries.add(new BarEntry(i, (float) monthRevenue[i]));
            if (monthTx[i] > maxTx) {
                maxTx = monthTx[i];
                busiestIdx = i;
            }
        }

        List<Integer> colors = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            colors.add(i == busiestIdx && maxTx > 0
                    ? Color.parseColor("#D97706")   // Peak month highlight (Gold)
                    : Color.parseColor("#007791")); // Standard month bar (Teal)
        }

        BarDataSet dataSet = new BarDataSet(entries, "Monthly Revenue ($)");
        dataSet.setColors(colors);
        dataSet.setValueTextSize(9f);

        chart.setData(new BarData(dataSet));
        configureAxis(chart, MONTH_NAMES);
        chart.animateY(600);
        chart.invalidate();

        if (busiestIdx >= 0 && maxTx > 0) {
            binding.tvBusiestMonthHighlight.setText(String.format(
                    Locale.getDefault(),
                    "Peak Busiest Month: %s (%d sales, $%.2f)",
                    MONTH_NAMES[busiestIdx],
                    maxTx,
                    monthRevenue[busiestIdx]
            ));
        } else {
            binding.tvBusiestMonthHighlight.setText("Peak Busiest Month: No sales recorded for " + currentYear);
        }
    }

    /**
     * Renders Q1-Q4 profitability bar chart and highlights the highest-revenue quarter in Green.
     */
    private void renderQuarterlyChart(BarChart chart, List<ReportModels.QuarterlyMetric> metrics) {
        double[] qRevenue = new double[4];
        if (metrics != null) {
            for (ReportModels.QuarterlyMetric q : metrics) {
                if (q.quarter >= 1 && q.quarter <= 4) {
                    qRevenue[q.quarter - 1] = q.revenue;
                }
            }
        }

        List<BarEntry> entries = new ArrayList<>();
        int bestQuarterIdx = -1;
        double maxRevenue = 0.0;

        for (int i = 0; i < 4; i++) {
            entries.add(new BarEntry(i, (float) qRevenue[i]));
            if (qRevenue[i] > maxRevenue) {
                maxRevenue = qRevenue[i];
                bestQuarterIdx = i;
            }
        }

        List<Integer> colors = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            colors.add(i == bestQuarterIdx && maxRevenue > 0.0
                    ? Color.parseColor("#15803D")   // Most profitable quarter (Green)
                    : Color.parseColor("#007791"));
        }

        BarDataSet dataSet = new BarDataSet(entries, "Quarterly Net Revenue ($)");
        dataSet.setColors(colors);
        dataSet.setValueTextSize(10f);

        chart.setData(new BarData(dataSet));
        configureAxis(chart, QUARTER_LABELS);
        chart.animateY(600);
        chart.invalidate();

        if (bestQuarterIdx >= 0 && maxRevenue > 0.0) {
            binding.tvBestQuarterHighlight.setText(String.format(
                    Locale.getDefault(),
                    "Most Profitable Quarter: %s ($%.2f)",
                    QUARTER_LABELS[bestQuarterIdx],
                    maxRevenue
            ));
        } else {
            binding.tvBestQuarterHighlight.setText("Most Profitable Quarter: No sales recorded for " + currentYear);
        }
    }

    private void configureAxis(BarChart chart, String[] labels) {
        chart.getDescription().setEnabled(false);
        chart.getAxisRight().setEnabled(false);
        chart.setFitBars(true);

        XAxis xAxis = chart.getXAxis();
        xAxis.setValueFormatter(new IndexAxisValueFormatter(labels));
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        xAxis.setLabelCount(labels.length);
        xAxis.setDrawGridLines(false);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
