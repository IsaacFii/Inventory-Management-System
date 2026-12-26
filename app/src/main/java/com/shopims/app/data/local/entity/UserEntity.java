package com.shopims.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Represents a shop staff member or administrator in the 'users' table.
 * Role is either "ADMIN" or "STAFF".
 */
@Entity(
        tableName = "users",
        indices = {@Index(value = "username", unique = true)}
)
public class UserEntity {

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_STAFF = "STAFF";

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "user_id")
    public long userId;

    @NonNull
    @ColumnInfo(name = "username")
    public String username = "";

    @NonNull
    @ColumnInfo(name = "password_hash")
    public String passwordHash = "";

    @NonNull
    @ColumnInfo(name = "full_name")
    public String fullName = "";

    @NonNull
    @ColumnInfo(name = "role")
    public String role = ROLE_STAFF;

    // Forces default admin (admin / admin1) to update credentials on first login.
    @ColumnInfo(name = "must_change_password")
    public boolean mustChangePassword;

    // Deactivated users cannot log in, but historical sales still show who attended them.
    @ColumnInfo(name = "is_active")
    public boolean isActive = true;

    @ColumnInfo(name = "created_at")
    public long createdAt;

    public boolean isAdmin() {
        return ROLE_ADMIN.equalsIgnoreCase(role);
    }
}
