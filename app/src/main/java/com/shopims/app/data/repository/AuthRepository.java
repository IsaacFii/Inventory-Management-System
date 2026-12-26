package com.shopims.app.data.repository;

import androidx.lifecycle.LiveData;

import com.shopims.app.data.local.AppDatabase;
import com.shopims.app.data.local.dao.UserDao;
import com.shopims.app.data.local.entity.UserEntity;
import com.shopims.app.domain.security.PasswordHasher;

import java.util.List;

/**
 * Coordinates authentication, forced first-login password rotation, and Admin user management.
 */
public class AuthRepository {

    public interface AuthCallback {
        void onSuccess(UserEntity user);
        void onError(String message);
    }

    public interface ActionCallback {
        void onSuccess(String message);
        void onError(String message);
    }

    private final AppDatabase db;
    private final UserDao userDao;

    public AuthRepository(AppDatabase db) {
        this.db = db;
        this.userDao = db.userDao();
    }

    public LiveData<List<UserEntity>> observeAllUsers() {
        return userDao.observeAllUsers();
    }

    /**
     * Authenticates a username + password off the main thread.
     * Also guarantees default admin seeding has finished before checking credentials.
     */
    public void login(String username, String password, AuthCallback callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            AppDatabase.seedDefaultAdminIfEmpty(db);

            String cleanUser = username == null ? "" : username.trim();
            if (cleanUser.isEmpty() || password == null || password.isEmpty()) {
                callback.onError("Please enter both username and password.");
                return;
            }

            UserEntity user = userDao.findByUsername(cleanUser);
            if (user == null || !PasswordHasher.verifyPassword(password, user.passwordHash)) {
                callback.onError("Invalid username or password.");
                return;
            }

            if (!user.isActive) {
                callback.onError("This account has been deactivated by an Admin.");
                return;
            }

            callback.onSuccess(user);
        });
    }

    /**
     * Completes mandatory first-login credential update (new optional username + new password >= 6 chars).
     */
    public void updateFirstLoginCredentials(
            long userId,
            String newUsername,
            String newPassword,
            AuthCallback callback
    ) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            UserEntity user = userDao.findById(userId);
            if (user == null) {
                callback.onError("User account not found.");
                return;
            }
            if (newPassword == null || newPassword.length() < 6) {
                callback.onError("New password must be at least 6 characters.");
                return;
            }
            if ("admin1".equals(newPassword)) {
                callback.onError("Please choose a stronger password different from the default 'admin1'.");
                return;
            }

            String trimmedUsername = newUsername == null ? "" : newUsername.trim();
            if (!trimmedUsername.isEmpty() && !trimmedUsername.equalsIgnoreCase(user.username)) {
                UserEntity conflict = userDao.findByUsername(trimmedUsername);
                if (conflict != null) {
                    callback.onError("That username is already taken.");
                    return;
                }
                user.username = trimmedUsername;
            }

            user.passwordHash = PasswordHasher.hashPassword(newPassword);
            user.mustChangePassword = false;
            userDao.updateUser(user);
            callback.onSuccess(user);
        });
    }

    /**
     * Admin-only: creates a new STAFF or ADMIN account.
     */
    public void createUser(
            String fullName,
            String username,
            String password,
            String role,
            ActionCallback callback
    ) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            if (fullName == null || fullName.trim().isEmpty()) {
                callback.onError("Full name is required.");
                return;
            }
            if (username == null || username.trim().isEmpty()) {
                callback.onError("Username is required.");
                return;
            }
            if (password == null || password.length() < 6) {
                callback.onError("Password must be at least 6 characters.");
                return;
            }

            String cleanUsername = username.trim();
            if (userDao.findByUsername(cleanUsername) != null) {
                callback.onError("Username '" + cleanUsername + "' already exists.");
                return;
            }

            UserEntity user = new UserEntity();
            user.fullName = fullName.trim();
            user.username = cleanUsername;
            user.passwordHash = PasswordHasher.hashPassword(password);
            user.role = UserEntity.ROLE_ADMIN.equals(role) ? UserEntity.ROLE_ADMIN : UserEntity.ROLE_STAFF;
            user.mustChangePassword = false;
            user.isActive = true;
            user.createdAt = System.currentTimeMillis();

            userDao.insertUser(user);
            callback.onSuccess("User '" + user.fullName + "' created.");
        });
    }

    /**
     * Admin-only: grants or revokes ADMIN privileges while preventing lockout of the last active Admin.
     */
    public void toggleAdminRole(UserEntity targetUser, long currentAdminId, ActionCallback callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            if (targetUser.userId == currentAdminId && targetUser.isAdmin()) {
                callback.onError("You cannot revoke your own Admin access.");
                return;
            }
            if (targetUser.isAdmin() && userDao.countActiveAdmins() <= 1) {
                callback.onError("At least one active Admin must remain.");
                return;
            }
            targetUser.role = targetUser.isAdmin() ? UserEntity.ROLE_STAFF : UserEntity.ROLE_ADMIN;
            userDao.updateUser(targetUser);
            callback.onSuccess(targetUser.fullName + " is now " + targetUser.role + ".");
        });
    }

    /**
     * Admin-only: activates or deactivates a user without deleting historical sales attribution.
     */
    public void toggleUserActive(UserEntity targetUser, long currentAdminId, ActionCallback callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            if (targetUser.userId == currentAdminId) {
                callback.onError("You cannot deactivate your own account.");
                return;
            }
            if (targetUser.isAdmin() && targetUser.isActive && userDao.countActiveAdmins() <= 1) {
                callback.onError("Cannot deactivate the last active Admin.");
                return;
            }
            targetUser.isActive = !targetUser.isActive;
            userDao.updateUser(targetUser);
            callback.onSuccess(targetUser.fullName + (targetUser.isActive ? " activated." : " deactivated."));
        });
    }

    /**
     * Admin-only: resets a staff member's password and forces password rotation if desired.
     */
    public void resetPassword(UserEntity targetUser, String newPassword, ActionCallback callback) {
        AppDatabase.DATABASE_EXECUTOR.execute(() -> {
            if (newPassword == null || newPassword.length() < 6) {
                callback.onError("New password must be at least 6 characters.");
                return;
            }
            targetUser.passwordHash = PasswordHasher.hashPassword(newPassword);
            targetUser.mustChangePassword = true;
            userDao.updateUser(targetUser);
            callback.onSuccess("Password reset for " + targetUser.fullName + ".");
        });
    }
}
