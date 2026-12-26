package com.shopims.app.data.local;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.shopims.app.data.local.dao.InventoryDao;
import com.shopims.app.data.local.dao.ReturnDao;
import com.shopims.app.data.local.dao.RuleDao;
import com.shopims.app.data.local.dao.SalesDao;
import com.shopims.app.data.local.dao.UserDao;
import com.shopims.app.data.local.entity.ClassificationRuleEntity;
import com.shopims.app.data.local.entity.ItemEntity;
import com.shopims.app.data.local.entity.ItemGroupEntity;
import com.shopims.app.data.local.entity.ItemModelEntity;
import com.shopims.app.data.local.entity.ReturnedGoodEntity;
import com.shopims.app.data.local.entity.SaleEntity;
import com.shopims.app.data.local.entity.SaleItemEntity;
import com.shopims.app.data.local.entity.UserEntity;
import com.shopims.app.domain.security.PasswordHasher;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Singleton Room SQLite database for Shop Inventory Management System (Version 1.0).
 * Automatically seeds the default administrator (admin / admin1) with must_change_password = true.
 */
@Database(
        entities = {
                UserEntity.class,
                ItemGroupEntity.class,
                ItemModelEntity.class,
                ItemEntity.class,
                ClassificationRuleEntity.class,
                SaleEntity.class,
                SaleItemEntity.class,
                ReturnedGoodEntity.class
        },
        version = 1,
        exportSchema = true
)
public abstract class AppDatabase extends RoomDatabase {

    public static final String DATABASE_NAME = "shop_ims_v1.db";

    private static volatile AppDatabase INSTANCE;

    // Shared background thread pool for all database write operations (never block UI thread).
    public static final ExecutorService DATABASE_EXECUTOR = Executors.newFixedThreadPool(4);

    public abstract UserDao userDao();
    public abstract InventoryDao inventoryDao();
    public abstract SalesDao salesDao();
    public abstract ReturnDao returnDao();
    public abstract RuleDao ruleDao();

    public static AppDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    DATABASE_NAME
                            )
                            .addCallback(new Callback() {
                                @Override
                                public void onCreate(@NonNull SupportSQLiteDatabase db) {
                                    super.onCreate(db);
                                    // Seed default admin on a background thread immediately after DB creation.
                                    DATABASE_EXECUTOR.execute(() -> seedDefaultAdminIfEmpty(INSTANCE));
                                }
                            })
                            .build();
                }
            }
        }
        return INSTANCE;
    }

    /**
     * Inserts the initial default admin (admin / admin1) if no users exist yet.
     * Password is stored as a salted PBKDF2 hash—never plain text.
     */
    public static void seedDefaultAdminIfEmpty(AppDatabase db) {
        if (db == null) {
            return;
        }
        UserDao dao = db.userDao();
        if (dao.countUsers() == 0) {
            UserEntity admin = new UserEntity();
            admin.username = "admin";
            admin.passwordHash = PasswordHasher.hashPassword("admin1");
            admin.fullName = "Shop Administrator";
            admin.role = UserEntity.ROLE_ADMIN;
            admin.mustChangePassword = true; // Enforces mandatory first-login password change
            admin.isActive = true;
            admin.createdAt = System.currentTimeMillis();
            dao.insertUser(admin);
        }
    }
}
