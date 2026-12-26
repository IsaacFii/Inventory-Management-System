package com.shopims.app.domain.security;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import com.shopims.app.data.local.entity.UserEntity;

/**
 * Stores the logged-in user's active session securely in EncryptedSharedPreferences.
 * Falls back gracefully to private SharedPreferences if Android Keystore is unavailable on an emulator.
 */
public class SessionManager {

    private static final String PREF_NAME = "shop_ims_secure_session";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_FULL_NAME = "full_name";
    private static final String KEY_ROLE = "role";
    private static final String KEY_MUST_CHANGE_PWD = "must_change_password";
    private static final String KEY_COACH_MARKS_SEEN = "coach_marks_seen";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        this.prefs = createEncryptedPrefs(context.getApplicationContext());
    }

    private SharedPreferences createEncryptedPrefs(Context appContext) {
        try {
            MasterKey masterKey = new MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            return EncryptedSharedPreferences.create(
                    appContext,
                    PREF_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
        } catch (Exception e) {
            // Safe fallback so the app still runs cleanly on devices without hardware keystore support.
            return appContext.getSharedPreferences(PREF_NAME + "_fallback", Context.MODE_PRIVATE);
        }
    }

    public void saveSession(UserEntity user) {
        prefs.edit()
                .putLong(KEY_USER_ID, user.userId)
                .putString(KEY_USERNAME, user.username)
                .putString(KEY_FULL_NAME, user.fullName)
                .putString(KEY_ROLE, user.role)
                .putBoolean(KEY_MUST_CHANGE_PWD, user.mustChangePassword)
                .apply();
    }

    public void clearSession() {
        boolean seenCoach = hasSeenCoachMarks();
        prefs.edit()
                .clear()
                .putBoolean(KEY_COACH_MARKS_SEEN, seenCoach)
                .apply();
    }

    public boolean isLoggedIn() {
        return getUserId() > 0 && !mustChangePassword();
    }

    public long getUserId() {
        return prefs.getLong(KEY_USER_ID, -1L);
    }

    public String getUsername() {
        return prefs.getString(KEY_USERNAME, "");
    }

    public String getFullName() {
        return prefs.getString(KEY_FULL_NAME, "Staff");
    }

    public String getRole() {
        return prefs.getString(KEY_ROLE, UserEntity.ROLE_STAFF);
    }

    public boolean isAdmin() {
        return UserEntity.ROLE_ADMIN.equalsIgnoreCase(getRole());
    }

    public boolean mustChangePassword() {
        return prefs.getBoolean(KEY_MUST_CHANGE_PWD, false);
    }

    public boolean hasSeenCoachMarks() {
        return prefs.getBoolean(KEY_COACH_MARKS_SEEN, false);
    }

    public void markCoachMarksSeen() {
        prefs.edit().putBoolean(KEY_COACH_MARKS_SEEN, true).apply();
    }
}
