package com.shopims.app.ui.admin;

import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.shopims.app.ShopImsApplication;
import com.shopims.app.data.local.entity.UserEntity;
import com.shopims.app.data.repository.AuthRepository;
import com.shopims.app.databinding.ActivityUserManagementBinding;
import com.shopims.app.databinding.ItemUserRowBinding;
import com.shopims.app.domain.security.SessionManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Admin-only User Management screen:
 * Create new Staff/Admin accounts, promote/demote Admin rights, reset passwords,
 * and deactivate users while preserving historical sales records.
 */
public class UserManagementActivity extends AppCompatActivity {

    private ActivityUserManagementBinding binding;
    private AuthRepository authRepository;
    private SessionManager sessionManager;
    private UserAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ShopImsApplication app = (ShopImsApplication) getApplication();
        sessionManager = app.getSessionManager();
        if (!sessionManager.isAdmin()) {
            finish();
            return;
        }
        authRepository = app.getAuthRepository();

        binding = ActivityUserManagementBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        binding.toolbar.setNavigationOnClickListener(v -> finish());

        adapter = new UserAdapter();
        binding.rvUsers.setLayoutManager(new LinearLayoutManager(this));
        binding.rvUsers.setAdapter(adapter);

        authRepository.observeAllUsers().observe(this, adapter::submitList);
        binding.fabAddUser.setOnClickListener(v -> showCreateUserDialog());
    }

    private void showCreateUserDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(48, 24, 48, 8);

        EditText etFullName = new EditText(this);
        etFullName.setHint("Full Name (e.g., Mary Johnson)");
        container.addView(etFullName);

        EditText etUsername = new EditText(this);
        etUsername.setHint("Username (e.g., mary)");
        container.addView(etUsername);

        EditText etPassword = new EditText(this);
        etPassword.setHint("Temporary Password (min 6 chars)");
        etPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        container.addView(etPassword);

        CheckBox chkAdmin = new CheckBox(this);
        chkAdmin.setText("Grant Admin Privileges");
        container.addView(chkAdmin);

        new AlertDialog.Builder(this)
                .setTitle("Add New Shop User")
                .setView(container)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Create", (d, w) -> {
                    String role = chkAdmin.isChecked() ? UserEntity.ROLE_ADMIN : UserEntity.ROLE_STAFF;
                    authRepository.createUser(
                            etFullName.getText().toString(),
                            etUsername.getText().toString(),
                            etPassword.getText().toString(),
                            role,
                            simpleToastCallback()
                    );
                })
                .show();
    }

    private void showResetPasswordDialog(UserEntity user) {
        EditText etPwd = new EditText(this);
        etPwd.setHint("New temporary password (min 6 chars)");
        etPwd.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etPwd.setPadding(48, 32, 48, 16);

        new AlertDialog.Builder(this)
                .setTitle("Reset Password: " + user.fullName)
                .setView(etPwd)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", (d, w) ->
                        authRepository.resetPassword(user, etPwd.getText().toString(), simpleToastCallback()))
                .show();
    }

    private AuthRepository.ActionCallback simpleToastCallback() {
        return new AuthRepository.ActionCallback() {
            @Override
            public void onSuccess(String message) {
                runOnUiThread(() -> Toast.makeText(UserManagementActivity.this, message, Toast.LENGTH_SHORT).show());
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> Toast.makeText(UserManagementActivity.this, message, Toast.LENGTH_LONG).show());
            }
        };
    }

    private class UserAdapter extends RecyclerView.Adapter<UserAdapter.Holder> {
        private final List<UserEntity> users = new ArrayList<>();

        void submitList(List<UserEntity> list) {
            users.clear();
            if (list != null) users.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemUserRowBinding b = ItemUserRowBinding.inflate(
                    LayoutInflater.from(parent.getContext()),
                    parent,
                    false
            );
            return new Holder(b);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            UserEntity user = users.get(position);
            holder.binding.tvUserFullName.setText(user.fullName);
            holder.binding.tvUserRoleBadge.setText(user.role);
            holder.binding.tvUserMeta.setText("@" + user.username + "  •  " + (user.isActive ? "Active" : "Deactivated"));

            holder.binding.btnToggleRole.setText(user.isAdmin() ? "Set Staff" : "Make Admin");
            holder.binding.btnToggleActive.setText(user.isActive ? "Deactivate" : "Activate");

            holder.binding.btnToggleRole.setOnClickListener(v ->
                    authRepository.toggleAdminRole(user, sessionManager.getUserId(), simpleToastCallback()));

            holder.binding.btnResetPwd.setOnClickListener(v -> showResetPasswordDialog(user));

            holder.binding.btnToggleActive.setOnClickListener(v ->
                    authRepository.toggleUserActive(user, sessionManager.getUserId(), simpleToastCallback()));
        }

        @Override
        public int getItemCount() {
            return users.size();
        }

        class Holder extends RecyclerView.ViewHolder {
            final ItemUserRowBinding binding;

            Holder(ItemUserRowBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }
    }
}
