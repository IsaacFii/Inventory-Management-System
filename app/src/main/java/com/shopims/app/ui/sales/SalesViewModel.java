package com.shopims.app.ui.sales;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.data.repository.SalesRepository;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * ViewModel for Daily, Weekly, Monthly, and Yearly sales reporting & analytics.
 */
public class SalesViewModel extends AndroidViewModel {

    private final SalesRepository repository;

    private final MutableLiveData<String> selectedDateIso = new MutableLiveData<>();
    private final MutableLiveData<String> selectedMonthIso = new MutableLiveData<>();
    private final MutableLiveData<Integer> selectedYear = new MutableLiveData<>();

    private final LiveData<List<ReportModels.SaleFeedRow>> dailySales;
    private final LiveData<ReportModels.SalesSummary> dailySummary;
    private final LiveData<ReportModels.SalesSummary> weeklySummary;
    private final LiveData<ReportModels.SalesSummary> monthlySummary;
    private final LiveData<List<ReportModels.TopSellerRow>> monthlyTopSellers;
    private final LiveData<ReportModels.SalesSummary> yearlySummary;
    private final LiveData<List<ReportModels.MonthlyMetric>> annualMonthlyMetrics;
    private final LiveData<List<ReportModels.QuarterlyMetric>> annualQuarterlyMetrics;

    private final String weekStartIso;
    private final String weekEndIso;

    public SalesViewModel(@NonNull Application application) {
        super(application);
        this.repository = ((ShopImsApplication) application).getSalesRepository();

        SimpleDateFormat dateFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat monthFmt = new SimpleDateFormat("yyyy-MM", Locale.US);
        Calendar cal = Calendar.getInstance();

        String today = dateFmt.format(cal.getTime());
        String currentMonth = monthFmt.format(cal.getTime());
        int currentYear = cal.get(Calendar.YEAR);

        this.weekEndIso = today;
        cal.add(Calendar.DAY_OF_YEAR, -6);
        this.weekStartIso = dateFmt.format(cal.getTime());

        selectedDateIso.setValue(today);
        selectedMonthIso.setValue(currentMonth);
        selectedYear.setValue(currentYear);

        this.dailySales = Transformations.switchMap(selectedDateIso, repository::observeSalesByDate);
        this.dailySummary = Transformations.switchMap(selectedDateIso, repository::observeDailySummary);
        this.weeklySummary = repository.observeRangeSummary(weekStartIso, weekEndIso);
        this.monthlySummary = Transformations.switchMap(selectedMonthIso, repository::observeMonthlySummary);
        this.monthlyTopSellers = Transformations.switchMap(selectedMonthIso, repository::observeMonthlyTopSellers);
        this.yearlySummary = Transformations.switchMap(selectedYear, repository::observeYearlySummary);
        this.annualMonthlyMetrics = Transformations.switchMap(selectedYear, repository::observeAnnualMonthlyMetrics);
        this.annualQuarterlyMetrics = Transformations.switchMap(selectedYear, repository::observeAnnualQuarterlyMetrics);
    }

    public void setDateIso(String dateIso) {
        selectedDateIso.setValue(dateIso);
    }

    public LiveData<String> getSelectedDateIso() {
        return selectedDateIso;
    }

    public void setMonthIso(String monthIso) {
        selectedMonthIso.setValue(monthIso);
    }

    public LiveData<String> getSelectedMonthIso() {
        return selectedMonthIso;
    }

    public void setYear(int year) {
        selectedYear.setValue(year);
    }

    public LiveData<Integer> getSelectedYear() {
        return selectedYear;
    }

    public String getWeekRangeLabel() {
        return "Rolling 7-Day Window (" + weekStartIso + " to " + weekEndIso + ")";
    }

    public LiveData<List<ReportModels.SaleFeedRow>> getDailySales() {
        return dailySales;
    }

    public LiveData<ReportModels.SalesSummary> getDailySummary() {
        return dailySummary;
    }

    public LiveData<ReportModels.SalesSummary> getWeeklySummary() {
        return weeklySummary;
    }

    public LiveData<ReportModels.SalesSummary> getMonthlySummary() {
        return monthlySummary;
    }

    public LiveData<List<ReportModels.TopSellerRow>> getMonthlyTopSellers() {
        return monthlyTopSellers;
    }

    public LiveData<ReportModels.SalesSummary> getYearlySummary() {
        return yearlySummary;
    }

    public LiveData<List<ReportModels.MonthlyMetric>> getAnnualMonthlyMetrics() {
        return annualMonthlyMetrics;
    }

    public LiveData<List<ReportModels.QuarterlyMetric>> getAnnualQuarterlyMetrics() {
        return annualQuarterlyMetrics;
    }
}
