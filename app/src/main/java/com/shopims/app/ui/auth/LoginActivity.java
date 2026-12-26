package com.shopims.app.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.UserEntity;
import com.shopims.app.data.repository.AuthRepository;
import com.shopims.app.databinding.ActivityLoginBinding;
import com.shopims.app.domain.security.SessionManager;
import com.shopims.app.ui.MainActivity;

/**
 * Entry screen for Shop Inventory Management System.
 * Detects default admin/admin1 login (must_change_password = true) and routes directly to
 * ForcePasswordChangeActivity before unlocking the dashboard.
 */
public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;
    private AuthRepository authRepository;
    private SessionManager sessionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ShopImsApplication app = (ShopImsApplication) getApplication();
        authRepository = app.getAuthRepository();
        sessionManager = app.getSessionManager();

        // Skip login if a verified session is already active.
        if (sessionManager.isLoggedIn()) {
            openDashboard();
            return;
        }

        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnLogin.setOnClickListener(v -> attemptLogin());
    }

    private void attemptLogin() {
        String username = binding.etUsername.getText() != null
                ? binding.etUsername.getText().toString().trim() : "";
        String password = binding.etPassword.getText() != null
                ? binding.etPassword.getText().toString() : "";

        binding.tvLoginError.setVisibility(View.GONE);
        binding.btnLogin.setEnabled(false);

        authRepository.login(username, password, new AuthRepository.AuthCallback() {
            @Override
            public void onSuccess(UserEntity user) {
                runOnUiThread(() -> {
                    binding.btnLogin.setEnabled(true);
                    sessionManager.saveSession(user);

                    // Security Gate (TC-01): block dashboard until default password is changed.
                    if (user.mustChangePassword) {
                        Intent intent = new Intent(LoginActivity.this, ForcePasswordChangeActivity.class);
                        intent.putExtra(ForcePasswordChangeActivity.EXTRA_USER_ID, user.userId);
                        intent.putExtra(ForcePasswordChangeActivity.EXTRA_CURRENT_USERNAME, user.username);
                        startActivity(intent);
                        finish();
                    } else {
                        openDashboard();
                    }
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    binding.btnLogin.setEnabled(true);
                    binding.tvLoginError.setText(message);
                    binding.tvLoginError.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void openDashboard() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
