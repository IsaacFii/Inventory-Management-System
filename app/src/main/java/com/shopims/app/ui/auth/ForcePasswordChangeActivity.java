package com.shopims.app.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.UserEntity;
import com.shopims.app.data.repository.AuthRepository;
import com.shopims.app.databinding.ActivityForcePasswordChangeBinding;
import com.shopims.app.domain.security.SessionManager;
import com.shopims.app.ui.MainActivity;

/**
 * Mandatory first-login security gate for the default admin/admin1 account
 * (and any user whose password was reset by an Admin).
 */
public class ForcePasswordChangeActivity extends AppCompatActivity {

    public static final String EXTRA_USER_ID = "extra_user_id";
    public static final String EXTRA_CURRENT_USERNAME = "extra_current_username";

    private ActivityForcePasswordChangeBinding binding;
    private AuthRepository authRepository;
    private SessionManager sessionManager;
    private long userId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityForcePasswordChangeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ShopImsApplication app = (ShopImsApplication) getApplication();
        authRepository = app.getAuthRepository();
        sessionManager = app.getSessionManager();

        userId = getIntent().getLongExtra(EXTRA_USER_ID, sessionManager.getUserId());
        String currentUsername = getIntent().getStringExtra(EXTRA_CURRENT_USERNAME);
        if (currentUsername != null && !currentUsername.isEmpty()) {
            binding.etNewUsername.setText(currentUsername);
        }

        binding.btnSaveCredentials.setOnClickListener(v -> submitCredentialUpdate());
    }

    private void submitCredentialUpdate() {
        String newUsername = binding.etNewUsername.getText() != null
                ? binding.etNewUsername.getText().toString().trim() : "";
        String newPassword = binding.etNewPassword.getText() != null
                ? binding.etNewPassword.getText().toString() : "";
        String confirmPassword = binding.etConfirmPassword.getText() != null
                ? binding.etConfirmPassword.getText().toString() : "";

        binding.tvError.setVisibility(View.GONE);

        if (newPassword.length() < 6) {
            showError("Password must be at least 6 characters long.");
            return;
        }
        if (!newPassword.equals(confirmPassword)) {
            showError("Passwords do not match. Please re-enter both.");
            return;
        }

        binding.btnSaveCredentials.setEnabled(false);
        authRepository.updateFirstLoginCredentials(
                userId,
                newUsername,
                newPassword,
                new AuthRepository.AuthCallback() {
                    @Override
                    public void onSuccess(UserEntity updatedUser) {
                        runOnUiThread(() -> {
                            sessionManager.saveSession(updatedUser);
                            Toast.makeText(
                                    ForcePasswordChangeActivity.this,
                                    "Credentials updated! Welcome, " + updatedUser.fullName,
                                    Toast.LENGTH_SHORT
                            ).show();
                            startActivity(new Intent(ForcePasswordChangeActivity.this, MainActivity.class));
                            finish();
                        });
                    }

                    @Override
                    public void onError(String message) {
                        runOnUiThread(() -> {
                            binding.btnSaveCredentials.setEnabled(true);
                            showError(message);
                        });
                    }
                }
        );
    }

    private void showError(String message) {
        binding.tvError.setText(message);
        binding.tvError.setVisibility(View.VISIBLE);
    }
}
