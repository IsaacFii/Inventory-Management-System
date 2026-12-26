package com.shopims.app;

import android.app.Application;

import com.shopims.app.data.local.AppDatabase;
import com.shopims.app.data.repository.AuthRepository;
import com.shopims.app.data.repository.InventoryRepository;
import com.shopims.app.data.repository.ReturnRepository;
import com.shopims.app.data.repository.SalesRepository;
import com.shopims.app.domain.security.SessionManager;

/**
 * Custom Application class acting as a simple, beginner-friendly service locator
 * (no complex DI framework needed) for Room database, repositories, and session storage.
 */
public class ShopImsApplication extends Application {

    private AppDatabase database;
    private AuthRepository authRepository;
    private InventoryRepository inventoryRepository;
    private SalesRepository salesRepository;
    private ReturnRepository returnRepository;
    private SessionManager sessionManager;

    @Override
    public void onCreate() {
        super.onCreate();
        database = AppDatabase.getInstance(this);
        authRepository = new AuthRepository(database);
        inventoryRepository = new InventoryRepository(database);
        salesRepository = new SalesRepository(database);
        returnRepository = new ReturnRepository(database);
        sessionManager = new SessionManager(this);

        // Warm up database and ensure default admin (admin / admin1) exists on first install.
        AppDatabase.DATABASE_EXECUTOR.execute(() -> AppDatabase.seedDefaultAdminIfEmpty(database));
    }

    public AppDatabase getDatabase() {
        return database;
    }

    public AuthRepository getAuthRepository() {
        return authRepository;
    }

    public InventoryRepository getInventoryRepository() {
        return inventoryRepository;
    }

    public SalesRepository getSalesRepository() {
        return salesRepository;
    }

    public ReturnRepository getReturnRepository() {
        return returnRepository;
    }

    public SessionManager getSessionManager() {
        return sessionManager;
    }
}
