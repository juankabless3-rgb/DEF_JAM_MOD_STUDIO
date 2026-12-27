package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DiscImageDao {
    @Query("SELECT * FROM disc_images ORDER BY isActive DESC, importedAtMillis DESC")
    fun observeAll(): Flow<List<DiscImageEntity>>

    @Query("SELECT * FROM disc_images WHERE isActive = 1 LIMIT 1")
    fun observeActive(): Flow<DiscImageEntity?>

    @Query("SELECT * FROM disc_images WHERE uriString = :uriString LIMIT 1")
    suspend fun findByUri(uriString: String): DiscImageEntity?

    @Query("UPDATE disc_images SET isActive = 0")
    suspend fun clearActive()

    @Query("UPDATE disc_images SET isActive = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setActiveById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DiscImageEntity): Long

    @Update
    suspend fun update(entity: DiscImageEntity)

    @Query("DELETE FROM disc_images WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BackupDao {
    @Query("SELECT * FROM backups ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<BackupEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BackupEntity): Long

    @Query("UPDATE backups SET verificationStateName = :stateName WHERE id = :id")
    suspend fun updateVerificationState(id: Long, stateName: String)

    @Query("DELETE FROM backups WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface StagedModDao {
    @Query("SELECT * FROM mod_records ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<StagedModEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: StagedModEntity): Long

    @Query("UPDATE mod_records SET statusName = :statusName WHERE id = :id")
    suspend fun updateStatus(id: Long, statusName: String)

    @Query("DELETE FROM mod_records WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ModProfileDao {
    @Query("SELECT * FROM mod_profiles ORDER BY isActive DESC, createdAtMillis DESC")
    fun observeAll(): Flow<List<ModProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ModProfileEntity): Long

    @Update
    suspend fun update(entity: ModProfileEntity)

    @Query("UPDATE mod_profiles SET isActive = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setActiveById(id: Long)

    @Query("DELETE FROM mod_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BuildHistoryDao {
    @Query("SELECT * FROM build_history ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<BuildHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BuildHistoryEntity): Long

    @Query("DELETE FROM build_history WHERE id = :id")
    suspend fun deleteById(id: Long)
}

