package com.shopims.app.ui.admin;

import android.content.Intent;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.AppDatabase;
import com.shopims.app.data.local.entity.ReportModels;
import com.shopims.app.data.repository.SalesRepository;
import com.shopims.app.databinding.ActivityAdminDashboardBinding;
import com.shopims.app.domain.security.SessionManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Admin-Only Control Panel:
 * - User Management (create accounts, grant/revoke Admin, reset passwords)
 * - Groups, Models & OCR Classification Rules Setup
 * - One-tap Local SQLite Database Backup & CSV Sales Summary Export
 */
public class AdminDashboardActivity extends AppCompatActivity {

    private ActivityAdminDashboardBinding binding;
    private SalesRepository salesRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ShopImsApplication app = (ShopImsApplication) getApplication();
        SessionManager session = app.getSessionManager();

        // Strict RBAC guard (TC-08): never allow Regular Staff to open Admin Control Panel.
        if (!session.isAdmin()) {
            Toast.makeText(this, "Admin access required.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        salesRepository = app.getSalesRepository();
        binding = ActivityAdminDashboardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        binding.toolbar.setNavigationOnClickListener(v -> finish());

        binding.cardManageUsers.setOnClickListener(v ->
                startActivity(new Intent(this, UserManagementActivity.class)));

        binding.cardManageRules.setOnClickListener(v ->
                startActivity(new Intent(this, RulesSetupActivity.class)));

        binding.btnBackupDb.setOnClickListener(v -> exportDatabaseBackup());
        binding.btnExportCsv.setOnClickListener(v -> exportSalesCsv());
    }

    /**
     * Copies the local Room SQLite database file into the app's Documents folder for safe offline backup.
     */
    private void exportDatabaseBackup() {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            try {
                // Flush pending WAL frames before copying the DB file.
                AppDatabase.getInstance(this).getOpenHelper().getWritableDatabase()
                        .query("PRAGMA wal_checkpoint(FULL)").close();

                File dbFile = getDatabasePath(AppDatabase.DATABASE_NAME);
                File exportDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                if (exportDir != null && !exportDir.exists()) exportDir.mkdirs();

                String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
                File backupFile = new File(exportDir, "shop_ims_backup_" + stamp + ".db");

                try (FileInputStream in = new FileInputStream(dbFile);
                     FileOutputStream out = new FileOutputStream(backupFile)) {
                    byte[] buffer = new byte[4096];
                    int bytesRead;
                    while ((bytesRead = in.read(buffer)) != -1) {
                        out.write(buffer, 0, bytesRead);
                    }
                }

                runOnUiThread(() -> showBackupMessage("SQLite backup saved to:\n" + backupFile.getAbsolutePath()));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Backup failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    /**
     * Generates a CSV sales summary report (including attending staff and price overrides)
     * in the app's Documents folder.
     */
    private void exportSalesCsv() {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            try {
                List<ReportModels.SaleFeedRow> rows = salesRepository.getAllSalesForExportSync();
                File exportDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                if (exportDir != null && !exportDir.exists()) exportDir.mkdirs();

                String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
                File csvFile = new File(exportDir, "shop_sales_report_" + stamp + ".csv");

                try (FileWriter writer = new FileWriter(csvFile)) {
                    writer.append("SaleID,Date,Item,Qty,StandardPrice,SoldAtStandard,ActualUnitPrice,LineTotal,Attendant,Mode\n");
                    for (ReportModels.SaleFeedRow r : rows) {
                        writer.append(String.format(
                                Locale.US,
                                "%d,%s,\"%s\",%d,%.2f,%s,%.2f,%.2f,\"%s\",%s\n",
                                r.saleId,
                                r.saleDateIso,
                                r.itemNameSnapshot.replace("\"", "\"\""),
                                r.quantity,
                                r.standardUnitPrice,
                                r.isStandardPrice ? "YES" : "NO",
                                r.actualSoldUnitPrice,
                                r.lineTotal,
                                r.attendantName.replace("\"", "\"\""),
                                r.captureMode
                        ));
                    }
                }

                runOnUiThread(() -> showBackupMessage("CSV report exported (" + rows.size() + " rows):\n" + csvFile.getAbsolutePath()));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "CSV export failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void showBackupMessage(String message) {
        binding.tvBackupStatus.setText(message);
        binding.tvBackupStatus.setVisibility(View.VISIBLE);
        Toast.makeText(this, "Export completed!", Toast.LENGTH_SHORT).show();
    }
}
