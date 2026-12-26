package com.shopims.app.ui.returns;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.data.repository.ReturnRepository;

import java.util.List;

/**
 * ViewModel for the Returned Goods Quarantine & History screen.
 */
public class ReturnViewModel extends AndroidViewModel {

    private final ReturnRepository repository;
    private final LiveData<List<ReportModels.ReturnDisplayRow>> allReturns;

    public ReturnViewModel(@NonNull Application application) {
        super(application);
        this.repository = ((ShopImsApplication) application).getReturnRepository();
        this.allReturns = repository.observeAllReturns();
    }

    public LiveData<List<ReportModels.ReturnDisplayRow>> getAllReturns() {
        return allReturns;
    }

    public ReturnRepository getRepository() {
        return repository;
    }
}
