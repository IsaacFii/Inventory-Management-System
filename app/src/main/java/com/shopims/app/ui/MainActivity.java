package com.shopims.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.shopims.app.R;
import com.shopims.app.ShopImsApplication;
import com.shopims.app.databinding.ActivityMainBinding;
import com.shopims.app.domain.security.SessionManager;
import com.shopims.app.ui.admin.AdminDashboardActivity;
import com.shopims.app.ui.auth.LoginActivity;
import com.shopims.app.ui.home.HomeDashboardFragment;
import com.shopims.app.ui.inventory.InventoryFragment;
import com.shopims.app.ui.returns.ReturnedGoodsFragment;
import com.shopims.app.ui.sales.SalesAnalyticsFragment;

/**
 * Main app shell hosting the 4 bottom navigation tabs (Home/Sell, Inventory, Returns, Sales)
 * plus the Admin-only panel icon and interactive 3-step first-launch coach marks.
 */
public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private SessionManager sessionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ShopImsApplication app = (ShopImsApplication) getApplication();
        sessionManager = app.getSessionManager();

        // Guard against unauthenticated entry or unrotated default credentials.
        if (!sessionManager.isLoggedIn()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setupTopAppBar();
        setupBottomNavigation();

        if (savedInstanceState == null) {
            loadFragment(new HomeDashboardFragment(), "Home / Quick Sell");
        }

        // HCI Learnability: 3-step interactive onboarding walkthrough on first launch.
        if (!sessionManager.hasSeenCoachMarks()) {
            showCoachMarkStep(1);
        }
    }

    private void setupTopAppBar() {
        // Hide Admin Panel icon from Regular Staff (RBAC TC-08).
        MenuItem adminMenuItem = binding.topAppBar.getMenu().findItem(R.id.action_admin_panel);
        if (adminMenuItem != null) {
            adminMenuItem.setVisible(sessionManager.isAdmin());
        }

        binding.topAppBar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_admin_panel) {
                if (sessionManager.isAdmin()) {
                    startActivity(new Intent(this, AdminDashboardActivity.class));
                }
                return true;
            } else if (id == R.id.action_logout) {
                sessionManager.clearSession();
                startActivity(new Intent(this, LoginActivity.class));
                finish();
                return true;
            }
            return false;
        });
    }

    private void setupBottomNavigation() {
        binding.bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home) {
                loadFragment(new HomeDashboardFragment(), "Home / Quick Sell");
                return true;
            } else if (id == R.id.nav_inventory) {
                loadFragment(new InventoryFragment(), "Inventory Catalog");
                return true;
            } else if (id == R.id.nav_returns) {
                loadFragment(new ReturnedGoodsFragment(), "Returned Goods");
                return true;
            } else if (id == R.id.nav_sales) {
                loadFragment(new SalesAnalyticsFragment(), "Sales & Analytics");
                return true;
            }
            return false;
        });
    }

    private void loadFragment(Fragment fragment, String title) {
        binding.topAppBar.setTitle(title);
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, fragment)
                .commit();
    }

    /**
     * Simple 3-step interactive walkthrough introducing new shop staff to the app.
     */
    private void showCoachMarkStep(int step) {
        String title;
        String body;
        String positiveText;

        if (step == 1) {
            title = "Step 1 of 3: Fast Haste-Mode Sales";
            body = "Use the teal 'Haste-Mode Camera Sell' button or floating camera button during rush hours to point at a product label and sell in seconds.";
            positiveText = "Next";
        } else if (step == 2) {
            title = "Step 2 of 3: Standard Price & Overrides";
            body = "Every product requires a Standard Price. At checkout, keep 'Sold at Standard Price?' checked—or uncheck it to enter a negotiated discount.";
            positiveText = "Next";
        } else {
            title = "Step 3 of 3: Safe Returned Goods";
            body = "Returned products always go into the 'Returns' tab first so defective items are flagged red and never accidentally mix back into good stock.";
            positiveText = "Got It!";
        }

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(body)
                .setNegativeButton("Skip", (d, w) -> sessionManager.markCoachMarksSeen())
                .setPositiveButton(positiveText, (d, w) -> {
                    if (step < 3) {
                        showCoachMarkStep(step + 1);
                    } else {
                        sessionManager.markCoachMarksSeen();
                    }
                })
                .setCancelable(false)
                .show();
    }
}
