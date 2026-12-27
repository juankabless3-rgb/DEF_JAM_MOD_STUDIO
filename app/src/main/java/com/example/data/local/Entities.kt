package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.core.model.BackupRecord
import com.example.core.model.BackupType
import com.example.core.model.BackupVerificationState
import com.example.core.model.DiscContainerFormat
import com.example.core.model.DiscImageRecord
import com.example.core.model.DiscVerificationState

@Entity(tableName = "disc_images")
data class DiscImageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uriString: String,
    val fileName: String,
    val formatName: String,
    val fileSizeBytes: Long,
    val verificationStateName: String,
    val gameId: String,
    val title: String,
    val regionCode: String,
    val regionLabel: String,
    val consoleLabel: String,
    val makerCode: String,
    val makerName: String,
    val revision: Int,
    val discNumber: Int,
    val dolOffset: Long,
    val fstOffset: Long,
    val fstSize: Long,
    val fstFileCount: Int?,
    val fstDirectoryCount: Int?,
    val crc32Hex: String?,
    val sha1Hex: String?,
    val rvzCompressionLabel: String?,
    val rvzOriginalSizeBytes: Long?,
    val rvzChunkSizeBytes: Long?,
    val rvzVersionLabel: String?,
    val rvzHeaderHashValid: Boolean?,
    val validationNote: String,
    val lastAnalyzedAtMillis: Long?,
    val importedAtMillis: Long,
    val isDefJamTitle: Boolean,
    val isActive: Boolean,
) {
    fun toDomain(): DiscImageRecord = DiscImageRecord(
        id = id,
        uriString = uriString,
        fileName = fileName,
        format = runCatching { DiscContainerFormat.valueOf(formatName) }.getOrDefault(DiscContainerFormat.UNKNOWN),
        fileSizeBytes = fileSizeBytes,
        verificationState = runCatching { DiscVerificationState.valueOf(verificationStateName) }
            .getOrDefault(DiscVerificationState.UNVERIFIED),
        gameId = gameId,
        title = title,
        regionCode = regionCode,
        regionLabel = regionLabel,
        consoleLabel = consoleLabel,
        makerCode = makerCode,
        makerName = makerName,
        revision = revision,
        discNumber = discNumber,
        dolOffset = dolOffset,
        fstOffset = fstOffset,
        fstSize = fstSize,
        fstFileCount = fstFileCount,
        fstDirectoryCount = fstDirectoryCount,
        crc32Hex = crc32Hex,
        sha1Hex = sha1Hex,
        rvzCompressionLabel = rvzCompressionLabel,
        rvzOriginalSizeBytes = rvzOriginalSizeBytes,
        rvzChunkSizeBytes = rvzChunkSizeBytes,
        rvzVersionLabel = rvzVersionLabel,
        rvzHeaderHashValid = rvzHeaderHashValid,
        validationNote = validationNote,
        lastAnalyzedAtMillis = lastAnalyzedAtMillis,
        importedAtMillis = importedAtMillis,
        isDefJamTitle = isDefJamTitle,
        isActive = isActive,
    )

    companion object {
        fun fromDomain(record: DiscImageRecord): DiscImageEntity = DiscImageEntity(
            id = record.id,
            uriString = record.uriString,
            fileName = record.fileName,
            formatName = record.format.name,
            fileSizeBytes = record.fileSizeBytes,
            verificationStateName = record.verificationState.name,
            gameId = record.gameId,
            title = record.title,
            regionCode = record.regionCode,
            regionLabel = record.regionLabel,
            consoleLabel = record.consoleLabel,
            makerCode = record.makerCode,
            makerName = record.makerName,
            revision = record.revision,
            discNumber = record.discNumber,
            dolOffset = record.dolOffset,
            fstOffset = record.fstOffset,
            fstSize = record.fstSize,
            fstFileCount = record.fstFileCount,
            fstDirectoryCount = record.fstDirectoryCount,
            crc32Hex = record.crc32Hex,
            sha1Hex = record.sha1Hex,
            rvzCompressionLabel = record.rvzCompressionLabel,
            rvzOriginalSizeBytes = record.rvzOriginalSizeBytes,
            rvzChunkSizeBytes = record.rvzChunkSizeBytes,
            rvzVersionLabel = record.rvzVersionLabel,
            rvzHeaderHashValid = record.rvzHeaderHashValid,
            validationNote = record.validationNote,
            lastAnalyzedAtMillis = record.lastAnalyzedAtMillis,
            importedAtMillis = record.importedAtMillis,
            isDefJamTitle = record.isDefJamTitle,
            isActive = record.isActive,
        )
    }
}

@Entity(tableName = "backups")
data class BackupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceDiscId: Long,
    val gameId: String,
    val gameTitle: String,
    val typeName: String,
    val localFilePath: String,
    val fileName: String,
    val sizeBytes: Long,
    val crc32Hex: String,
    val sha1Hex: String,
    val verificationStateName: String,
    val createdAtMillis: Long,
) {
    fun toDomain(): BackupRecord = BackupRecord(
        id = id,
        sourceDiscId = sourceDiscId,
        gameId = gameId,
        gameTitle = gameTitle,
        type = runCatching { BackupType.valueOf(typeName) }.getOrDefault(BackupType.HEADER_FST_SNAPSHOT),
        localFilePath = localFilePath,
        fileName = fileName,
        sizeBytes = sizeBytes,
        crc32Hex = crc32Hex,
        sha1Hex = sha1Hex,
        verificationState = runCatching { BackupVerificationState.valueOf(verificationStateName) }
            .getOrDefault(BackupVerificationState.UNVERIFIED),
        createdAtMillis = createdAtMillis,
    )

    companion object {
        fun fromDomain(record: BackupRecord): BackupEntity = BackupEntity(
            id = record.id,
            sourceDiscId = record.sourceDiscId,
            gameId = record.gameId,
            gameTitle = record.gameTitle,
            typeName = record.type.name,
            localFilePath = record.localFilePath,
            fileName = record.fileName,
            sizeBytes = record.sizeBytes,
            crc32Hex = record.crc32Hex,
            sha1Hex = record.sha1Hex,
            verificationStateName = record.verificationState.name,
            createdAtMillis = record.createdAtMillis,
        )
    }
}

@androidx.room.Entity(tableName = "mod_records")
data class StagedModEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceDiscId: Long,
    val gameId: String,
    val categoryName: String,
    val targetFstPath: String,
    val targetLabel: String,
    val originalSizeBytes: Long,
    val originalCrc32: String?,
    val replacementLocalPath: String,
    val replacementFileName: String,
    val replacementSizeBytes: Long,
    val replacementCrc32: String,
    val replacementSha1: String,
    val sizeFitsOriginalSlot: Boolean,
    val isAligned32Bytes: Boolean,
    val loopMetadataNote: String?,
    val statusName: String,
    val createdAtMillis: Long,
) {
    fun toDomain(): com.example.core.model.StagedModRecord = com.example.core.model.StagedModRecord(
        id = id,
        sourceDiscId = sourceDiscId,
        gameId = gameId,
        category = runCatching { com.example.core.model.StagedModCategory.valueOf(categoryName) }
            .getOrDefault(com.example.core.model.StagedModCategory.FST_FILE),
        targetFstPath = targetFstPath,
        targetLabel = targetLabel,
        originalSizeBytes = originalSizeBytes,
        originalCrc32 = originalCrc32,
        replacementLocalPath = replacementLocalPath,
        replacementFileName = replacementFileName,
        replacementSizeBytes = replacementSizeBytes,
        replacementCrc32 = replacementCrc32,
        replacementSha1 = replacementSha1,
        sizeFitsOriginalSlot = sizeFitsOriginalSlot,
        isAligned32Bytes = isAligned32Bytes,
        loopMetadataNote = loopMetadataNote,
        status = runCatching { com.example.core.model.StagedModStatus.valueOf(statusName) }
            .getOrDefault(com.example.core.model.StagedModStatus.STAGED_ACTIVE),
        createdAtMillis = createdAtMillis,
    )

    companion object {
        fun fromDomain(r: com.example.core.model.StagedModRecord): StagedModEntity = StagedModEntity(
            id = r.id,
            sourceDiscId = r.sourceDiscId,
            gameId = r.gameId,
            categoryName = r.category.name,
            targetFstPath = r.targetFstPath,
            targetLabel = r.targetLabel,
            originalSizeBytes = r.originalSizeBytes,
            originalCrc32 = r.originalCrc32,
            replacementLocalPath = r.replacementLocalPath,
            replacementFileName = r.replacementFileName,
            replacementSizeBytes = r.replacementSizeBytes,
            replacementCrc32 = r.replacementCrc32,
            replacementSha1 = r.replacementSha1,
            sizeFitsOriginalSlot = r.sizeFitsOriginalSlot,
            isAligned32Bytes = r.isAligned32Bytes,
            loopMetadataNote = r.loopMetadataNote,
            statusName = r.status.name,
            createdAtMillis = r.createdAtMillis,
        )
    }
}

@Entity(tableName = "mod_profiles")
data class ModProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val gameId: String,
    val enabledModIdsCsv: String,
    val loadOrderCsv: String,
    val isActive: Boolean,
    val createdAtMillis: Long,
) {
    fun toDomain(): com.example.core.model.ModProfile = com.example.core.model.ModProfile(
        id = id,
        name = name,
        description = description,
        gameId = gameId,
        enabledModIds = enabledModIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() },
        loadOrderIds = loadOrderCsv.split(",").mapNotNull { it.trim().toLongOrNull() },
        isActive = isActive,
        createdAtMillis = createdAtMillis,
    )

    companion object {
        fun fromDomain(p: com.example.core.model.ModProfile): ModProfileEntity = ModProfileEntity(
            id = p.id,
            name = p.name,
            description = p.description,
            gameId = p.gameId,
            enabledModIdsCsv = p.enabledModIds.joinToString(","),
            loadOrderCsv = p.loadOrderIds.joinToString(","),
            isActive = p.isActive,
            createdAtMillis = p.createdAtMillis,
        )
    }
}

@Entity(tableName = "build_history")
data class BuildHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceDiscId: Long,
    val gameId: String,
    val outputFileName: String,
    val outputSizeBytes: Long,
    val sha256Hex: String,
    val replacedFileCount: Int,
    val totalFileCount: Int,
    val integrityValid: Boolean,
    val warningsSummary: String,
    val createdAtMillis: Long,
) {
    fun toDomain(): com.example.core.model.BuildHistoryRecord = com.example.core.model.BuildHistoryRecord(
        id = id,
        sourceDiscId = sourceDiscId,
        gameId = gameId,
        outputFileName = outputFileName,
        outputSizeBytes = outputSizeBytes,
        sha256Hex = sha256Hex,
        replacedFileCount = replacedFileCount,
        totalFileCount = totalFileCount,
        integrityValid = integrityValid,
        warningsSummary = warningsSummary,
        createdAtMillis = createdAtMillis,
    )

    companion object {
        fun fromDomain(b: com.example.core.model.BuildHistoryRecord): BuildHistoryEntity = BuildHistoryEntity(
            id = b.id,
            sourceDiscId = b.sourceDiscId,
            gameId = b.gameId,
            outputFileName = b.outputFileName,
            outputSizeBytes = b.outputSizeBytes,
            sha256Hex = b.sha256Hex,
            replacedFileCount = b.replacedFileCount,
            totalFileCount = b.totalFileCount,
            integrityValid = b.integrityValid,
            warningsSummary = b.warningsSummary,
            createdAtMillis = b.createdAtMillis,
        )
    }
}

