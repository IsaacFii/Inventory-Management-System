package com.shopims.app.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.shopims.app.data.local.entity.UserEntity;

import java.util.List;

/**
 * Database access methods for shop users and role-based access control.
 */
@Dao
public interface UserDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insertUser(UserEntity user);

    @Update
    void updateUser(UserEntity user);

    @Query("SELECT * FROM users WHERE LOWER(username) = LOWER(:username) LIMIT 1")
    UserEntity findByUsername(String username);

    @Query("SELECT * FROM users WHERE user_id = :userId LIMIT 1")
    UserEntity findById(long userId);

    @Query("SELECT * FROM users ORDER BY role ASC, full_name ASC")
    LiveData<List<UserEntity>> observeAllUsers();

    @Query("SELECT * FROM users ORDER BY role ASC, full_name ASC")
    List<UserEntity> getAllUsersSync();

    @Query("SELECT COUNT(*) FROM users")
    int countUsers();

    @Query("SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND is_active = 1")
    int countActiveAdmins();
}
