package com.example.data.local

import com.example.core.model.BackupRecord
import com.example.core.model.BackupVerificationState
import com.example.core.model.BuildHistoryRecord
import com.example.core.model.DiscImageRecord
import com.example.core.model.ModProfile
import com.example.core.model.StagedModRecord
import com.example.core.model.StagedModStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StudioRepository(
    private val discDao: DiscImageDao,
    private val backupDao: BackupDao,
    private val stagedModDao: StagedModDao,
    private val modProfileDao: ModProfileDao,
    private val buildHistoryDao: BuildHistoryDao,
) {
    val allDiscs: Flow<List<DiscImageRecord>> =
        discDao.observeAll().map { list -> list.map { it.toDomain() } }

    val activeDisc: Flow<DiscImageRecord?> =
        discDao.observeActive().map { it?.toDomain() }

    val allBackups: Flow<List<BackupRecord>> =
        backupDao.observeAll().map { list -> list.map { it.toDomain() } }

    val allStagedMods: Flow<List<StagedModRecord>> =
        stagedModDao.observeAll().map { list -> list.map { it.toDomain() } }

    val allProfiles: Flow<List<ModProfile>> =
        modProfileDao.observeAll().map { list -> list.map { it.toDomain() } }

    val allBuildHistory: Flow<List<BuildHistoryRecord>> =
        buildHistoryDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun upsertAndActivateDisc(record: DiscImageRecord): DiscImageRecord {
        discDao.clearActive()
        val existing = discDao.findByUri(record.uriString)
        return if (existing != null) {
            val updated = DiscImageEntity.fromDomain(
                record.copy(
                    id = existing.id,
                    isActive = true,
                    crc32Hex = record.crc32Hex ?: existing.crc32Hex,
                    sha1Hex = record.sha1Hex ?: existing.sha1Hex,
                )
            )
            discDao.update(updated)
            updated.toDomain()
        } else {
            val newId = discDao.insert(DiscImageEntity.fromDomain(record.copy(isActive = true)))
            record.copy(id = newId, isActive = true)
        }
    }

    suspend fun updateDisc(record: DiscImageRecord) {
        discDao.update(DiscImageEntity.fromDomain(record))
    }

    suspend fun activateDisc(id: Long) {
        discDao.setActiveById(id)
    }

    suspend fun deleteDisc(id: Long) {
        discDao.deleteById(id)
    }

    suspend fun insertBackup(record: BackupRecord): BackupRecord {
        val id = backupDao.insert(BackupEntity.fromDomain(record))
        return record.copy(id = id)
    }

    suspend fun updateBackupVerification(id: Long, state: BackupVerificationState) {
        backupDao.updateVerificationState(id, state.name)
    }

    suspend fun deleteBackup(id: Long) {
        backupDao.deleteById(id)
    }

    suspend fun insertStagedMod(record: StagedModRecord): StagedModRecord {
        val id = stagedModDao.insert(StagedModEntity.fromDomain(record))
        return record.copy(id = id)
    }

    suspend fun updateStagedModStatus(id: Long, status: StagedModStatus) {
        stagedModDao.updateStatus(id, status.name)
    }

    suspend fun deleteStagedMod(id: Long) {
        stagedModDao.deleteById(id)
    }

    suspend fun insertProfile(profile: ModProfile): ModProfile {
        val id = modProfileDao.insert(ModProfileEntity.fromDomain(profile))
        return profile.copy(id = id)
    }

    suspend fun updateProfile(profile: ModProfile) {
        modProfileDao.update(ModProfileEntity.fromDomain(profile))
    }

    suspend fun activateProfile(id: Long) {
        modProfileDao.setActiveById(id)
    }

    suspend fun deleteProfile(id: Long) {
        modProfileDao.deleteById(id)
    }

    suspend fun insertBuildHistory(record: BuildHistoryRecord): BuildHistoryRecord {
        val id = buildHistoryDao.insert(BuildHistoryEntity.fromDomain(record))
        return record.copy(id = id)
    }

    suspend fun deleteBuildHistory(id: Long) {
        buildHistoryDao.deleteById(id)
    }
}
