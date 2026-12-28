package com.example.ui.state

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.backup.BackupManager
import com.example.core.disc.DolHeaderInfo
import com.example.core.disc.FormatUtils
import com.example.core.disc.FormatUtils.toHexUpper
import com.example.core.disc.ResourceInspectionReport
import com.example.core.iso.GameCubeIsoBuilder
import com.example.core.iso.IsoBuildReport
import com.example.core.mod.AutomaticResourceScanner
import com.example.core.mod.ModConflict
import com.example.core.mod.ModPackageEngine
import com.example.core.mod.ModPackageValidation
import com.example.core.model.BackupRecord
import com.example.core.model.BinaryComparisonResult
import com.example.core.model.BuildHistoryRecord
import com.example.core.model.DiscContainerFormat
import com.example.core.model.DiscImageRecord
import com.example.core.model.DiscVerificationState
import com.example.core.model.FstEntry
import com.example.core.model.FstParseResult
import com.example.core.model.HashProgress
import com.example.core.model.ModProfile
import com.example.core.model.StagedModCategory
import com.example.core.model.StagedModRecord
import com.example.core.model.StagedModStatus
import com.example.core.model.StorageStats
import com.example.core.storage.DiscFileReader
import com.example.data.local.StudioDatabase
import com.example.data.local.StudioRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.zip.CRC32

data class StudioUiState(
    val discs: List<DiscImageRecord> = emptyList(),
    val activeDisc: DiscImageRecord? = null,
    val backups: List<BackupRecord> = emptyList(),
    val stagedMods: List<StagedModRecord> = emptyList(),
    val profiles: List<ModProfile> = emptyList(),
    val buildHistory: List<BuildHistoryRecord> = emptyList(),
    val modConflicts: List<ModConflict> = emptyList(),
    val lastPackageValidation: ModPackageValidation? = null,
    val lastBuildReport: IsoBuildReport? = null,
    val dolHeader: DolHeaderInfo? = null,
    val inspectedResource: ResourceInspectionReport? = null,
    val comparisonResult: BinaryComparisonResult? = null,
    val resourceScanReport: AutomaticResourceScanner.Report? = null,
    val isResourceScanning: Boolean = false,
    val fstResult: FstParseResult? = null,
    val isFstLoading: Boolean = false,
    val fstError: String? = null,
    val storageStats: StorageStats = StorageStats(0L, 0L),
    val activeOperation: HashProgress? = null,
    val isBusy: Boolean = false,
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val discFileReader = DiscFileReader(application)
    private val backupManager = BackupManager(application, discFileReader)
    private val repository: StudioRepository

    private val _fstResult = MutableStateFlow<FstParseResult?>(null)
    private val _isFstLoading = MutableStateFlow(false)
    private val _fstError = MutableStateFlow<String?>(null)
    private val _dolHeader = MutableStateFlow<DolHeaderInfo?>(null)
    private val _inspectedResource = MutableStateFlow<ResourceInspectionReport?>(null)
    private val _comparisonResult = MutableStateFlow<BinaryComparisonResult?>(null)
    private val _resourceScanReport = MutableStateFlow<AutomaticResourceScanner.Report?>(null)
    private val _isResourceScanning = MutableStateFlow(false)
    private val _storageStats = MutableStateFlow(discFileReader.getDeviceStorageStats())
    private val _activeOperation = MutableStateFlow<HashProgress?>(null)
    private val _lastPackageValidation = MutableStateFlow<ModPackageValidation?>(null)
    private val _lastBuildReport = MutableStateFlow<IsoBuildReport?>(null)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var activeJob: Job? = null
    private var lastLoadedFstDiscId: Long? = null

    private var pendingExtractEntry: FstEntry? = null
    private var pendingZipEntries: List<FstEntry> = emptyList()
    private var pendingExportBackup: BackupRecord? = null
    private var pendingExportPackageName: String = "DefJamModPack"
    private var pendingExportPackageVersion: String = "1.0"
    private var pendingExportPackageMods: List<StagedModRecord> = emptyList()
    private var pendingBuildSelectedIds: Set<Long> = emptySet()
    private var pendingBuildOutputFileName: String = "defjam_rebuilt.iso"

    val uiState: StateFlow<StudioUiState>

    init {
        val db = StudioDatabase.getInstance(application)
        repository = StudioRepository(
            db.discImageDao(),
            db.backupDao(),
            db.stagedModDao(),
            db.modProfileDao(),
            db.buildHistoryDao(),
        )

        val modManagerFlow = combine(
            repository.allProfiles,
            repository.allBuildHistory,
            _lastPackageValidation,
            _lastBuildReport,
        ) { profiles, history, pkgVal, buildRep ->
            ModManagerState(profiles, history, pkgVal, buildRep)
        }

        val extrasFlow = combine(
            repository.allStagedMods,
            _dolHeader,
            _inspectedResource,
            _comparisonResult,
            _resourceScanReport,
            _isResourceScanning,
            modManagerFlow,
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            val mods = values[0] as List<StagedModRecord>
            val dol = values[1] as DolHeaderInfo?
            val report = values[2] as ResourceInspectionReport?
            val cmp = values[3] as BinaryComparisonResult?
            val scan = values[4] as AutomaticResourceScanner.Report?
            val scanning = values[5] as Boolean
            val mm = values[6] as ModManagerState
            QuadState(mods, dol, report, cmp, scan, scanning, mm)
        }

        uiState = combine(
            repository.allDiscs,
            repository.activeDisc,
            repository.allBackups,
            _fstResult,
            _isFstLoading,
            _fstError,
            _storageStats,
            _activeOperation,
            extrasFlow,
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            val discs = values[0] as List<DiscImageRecord>
            val active = values[1] as DiscImageRecord?
            @Suppress("UNCHECKED_CAST")
            val backups = values[2] as List<BackupRecord>
            val fst = values[3] as FstParseResult?
            val fstLoading = values[4] as Boolean
            val fstErr = values[5] as String?
            val storage = values[6] as StorageStats
            val op = values[7] as HashProgress?
            val extras = values[8] as QuadState

            StudioUiState(
                discs = discs,
                activeDisc = active ?: discs.firstOrNull(),
                backups = backups,
                stagedMods = extras.mods,
                profiles = extras.mm.profiles,
                buildHistory = extras.mm.history,
                modConflicts = ModPackageEngine.detectConflicts(extras.mods),
                lastPackageValidation = extras.mm.pkgValidation,
                lastBuildReport = extras.mm.buildReport,
                dolHeader = extras.dol,
                inspectedResource = extras.report,
                comparisonResult = extras.comparison,
                resourceScanReport = extras.resourceScan,
                isResourceScanning = extras.isResourceScanning,
                fstResult = fst,
                isFstLoading = fstLoading,
                fstError = fstErr,
                storageStats = storage,
                activeOperation = op,
                isBusy = op != null,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = StudioUiState(storageStats = _storageStats.value),
        )

        viewModelScope.launch {
            repository.activeDisc.collect { disc ->
                if (disc == null) {
                    lastLoadedFstDiscId = null
                    _fstResult.value = null
                    _fstError.value = null
                    _dolHeader.value = null
                } else if (disc.id != lastLoadedFstDiscId) {
                    loadFstInternal(disc)
                }
            }
        }
    }

    private data class ModManagerState(
        val profiles: List<ModProfile>,
        val history: List<BuildHistoryRecord>,
        val pkgValidation: ModPackageValidation?,
        val buildReport: IsoBuildReport?,
    )

    private data class QuadState(
        val mods: List<StagedModRecord>,
        val dol: DolHeaderInfo?,
        val report: ResourceInspectionReport?,
        val comparison: BinaryComparisonResult?,
        val resourceScan: AutomaticResourceScanner.Report?,
        val isResourceScanning: Boolean,
        val mm: ModManagerState,
    )

    fun refreshStorageStats() {
        _storageStats.value = discFileReader.getDeviceStorageStats()
    }

    fun cancelActiveOperation() {
        activeJob?.cancel()
        activeJob = null
        _activeOperation.value = null
        emitMessage("Operación cancelada.")
    }

    fun importDisc(uri: Uri, expectedFormat: DiscContainerFormat) {
        if (activeJob?.isActive == true) {
            emitMessage("Espera a que termine la operación actual o cancélala.")
            return
        }
        activeJob = viewModelScope.launch {
            _activeOperation.value = HashProgress(0L, 100L, "Leyendo cabecera ${expectedFormat.label}")
            try {
                discFileReader.takePersistableReadPermission(uri)
                val result = discFileReader.inspectDiscUri(uri, expectedFormat)
                result.onSuccess { inspection ->
                    val saved = repository.upsertAndActivateDisc(inspection.record)
                    lastLoadedFstDiscId = saved.id
                    _fstResult.value = inspection.fstResult
                    _fstError.value = when {
                        saved.format == DiscContainerFormat.RVZ || saved.format == DiscContainerFormat.WIA ->
                            "Contenedor ${saved.format.label}: lectura FST comprimida pendiente de puente nativo Dolphin (DiscIO/Zstd)."
                        inspection.fstResult == null -> saved.validationNote
                        else -> null
                    }
                    refreshStorageStats()
                    emitMessage("Importado: ${saved.title} (${saved.gameId.ifBlank { saved.format.label }})")
                }.onFailure { err ->
                    emitMessage("Error al importar: ${err.message ?: "archivo inválido"}")
                }
            } catch (_: CancellationException) {
                // handled cleanly
            } finally {
                _activeOperation.value = null
            }
        }
    }

    fun selectActiveDisc(discId: Long) {
        viewModelScope.launch {
            repository.activateDisc(discId)
        }
    }

    fun removeDisc(disc: DiscImageRecord) {
        viewModelScope.launch {
            val remaining = uiState.value.discs.firstOrNull { it.id != disc.id }
            repository.deleteDisc(disc.id)
            if (disc.isActive && remaining != null) {
                repository.activateDisc(remaining.id)
            } else if (lastLoadedFstDiscId == disc.id) {
                lastLoadedFstDiscId = null
                _fstResult.value = null
                _fstError.value = null
            }
            emitMessage("Imagen quitada de la biblioteca (archivo original intacto).")
        }
    }

    fun scanActiveDiscResources() {
        val fst = _fstResult.value
        val disc = uiState.value.activeDisc
        if (disc == null) {
            emitMessage("Importa primero una ISO compatible.")
            return
        }
        if (fst == null) {
            emitMessage("No hay tabla FST disponible. Para RVZ/WIA importa la ISO original.")
            return
        }
        if (_isResourceScanning.value) return
        viewModelScope.launch {
            _isResourceScanning.value = true
            try {
                val report = withContext(Dispatchers.Default) {
                    ensureActive()
                    AutomaticResourceScanner.scan(fst)
                }
                _resourceScanReport.value = report
                emitMessage("Escaneo terminado: ${report.totalFiles} archivos y ${report.candidates.size} candidatos identificados.")
            } catch (_: CancellationException) {
                emitMessage("Escaneo cancelado.")
            } catch (t: Throwable) {
                emitMessage("Error al escanear recursos: ${t.message ?: "desconocido"}")
            } finally {
                _isResourceScanning.value = false
            }
        }
    }

    fun reloadFst() {
        val disc = uiState.value.activeDisc ?: return
        viewModelScope.launch {
            loadFstInternal(disc)
        }
    }

    private suspend fun loadFstInternal(disc: DiscImageRecord) {
        lastLoadedFstDiscId = disc.id
        if (disc.format == DiscContainerFormat.RVZ || disc.format == DiscContainerFormat.WIA) {
            _fstResult.value = null
            _isFstLoading.value = false
            _fstError.value =
                "Contenedor ${disc.format.label} (${disc.rvzCompressionLabel ?: "comprimido"}): para explorar la tabla FST vincula el puente nativo Dolphin (DiscIO/Zstd) o importa el archivo .ISO."
            return
        }
        if (disc.verificationState == DiscVerificationState.INVALID_MAGIC || disc.fstOffset <= 0L) {
            _fstResult.value = null
            _isFstLoading.value = false
            _fstError.value = disc.validationNote
            return
        }

        _isFstLoading.value = true
        _fstError.value = null
        val res = discFileReader.loadFstForDisc(disc)
        _isFstLoading.value = false
        res.onSuccess { parsed ->
            _fstResult.value = parsed
            _fstError.value = null
        }.onFailure { err ->
            _fstResult.value = null
            _fstError.value = err.message ?: "No se pudo leer la tabla FST."
        }
    }

    fun analyzeActiveDiscIntegrity() {
        val disc = uiState.value.activeDisc ?: run {
            emitMessage("Importa una imagen ISO o RVZ primero.")
            return
        }
        if (activeJob?.isActive == true) {
            emitMessage("Ya hay una operación en curso.")
            return
        }

        activeJob = viewModelScope.launch {
            _activeOperation.value = HashProgress(0L, maxOf(disc.fileSizeBytes, 1L), "Iniciando verificación")
            try {
                val res = discFileReader.computeHashes(
                    uri = Uri.parse(disc.uriString),
                    totalBytes = disc.fileSizeBytes,
                    onProgress = { progress -> _activeOperation.value = progress },
                )
                res.onSuccess { hashes ->
                    val newState = when {
                        disc.format == DiscContainerFormat.RVZ || disc.format == DiscContainerFormat.WIA -> {
                            if (disc.rvzHeaderHashValid == true) DiscVerificationState.RVZ_PARTIAL
                            else DiscVerificationState.INVALID_MAGIC
                        }
                        disc.verificationState == DiscVerificationState.INVALID_MAGIC ->
                            DiscVerificationState.INVALID_MAGIC
                        disc.fstFileCount != null && disc.fstFileCount > 0 ->
                            DiscVerificationState.HASH_VERIFIED
                        else -> DiscVerificationState.ERROR
                    }
                    val updated = disc.copy(
                        crc32Hex = hashes.crc32Hex,
                        sha1Hex = hashes.sha1Hex,
                        verificationState = newState,
                        lastAnalyzedAtMillis = System.currentTimeMillis(),
                        validationNote = if (newState == DiscVerificationState.HASH_VERIFIED) {
                            "Verificación completada (${FormatUtils.formatBytes(hashes.bytesHashed)} en ${hashes.elapsedMillis / 1000.0}s). CRC32: ${hashes.crc32Hex}"
                        } else {
                            disc.validationNote
                        },
                    )
                    repository.updateDisc(updated)
                    emitMessage("CRC32: ${hashes.crc32Hex} • SHA-1 calculado.")
                }.onFailure { err ->
                    emitMessage("Error al verificar: ${err.message}")
                }
            } catch (_: CancellationException) {
                // cancelled cleanly
            } finally {
                _activeOperation.value = null
            }
        }
    }

    fun prepareExtractFstEntry(entry: FstEntry) {
        pendingExtractEntry = entry
    }

    fun completeExtractFstEntry(targetUri: Uri) {
        val disc = uiState.value.activeDisc ?: return
        val entry = pendingExtractEntry ?: return
        pendingExtractEntry = null
        if (activeJob?.isActive == true) {
            emitMessage("Espera a que termine la operación actual.")
            return
        }
        activeJob = viewModelScope.launch {
            _activeOperation.value = HashProgress(0L, maxOf(entry.sizeBytes, 1L), "Extrayendo ${entry.name}")
            try {
                val res = discFileReader.extractFstEntryToUri(
                    discUri = Uri.parse(disc.uriString),
                    entry = entry,
                    targetUri = targetUri,
                    onProgress = { progress -> _activeOperation.value = progress },
                )
                res.onSuccess { written ->
                    emitMessage("Extraído ${entry.name} (${FormatUtils.formatBytes(written)}).")
                }.onFailure { err ->
                    emitMessage("Error al extraer: ${err.message}")
                }
            } catch (_: CancellationException) {
                // cancelled
            } finally {
                _activeOperation.value = null
            }
        }
    }

    fun createSnapshotBackup() {
        val disc = uiState.value.activeDisc ?: run {
            emitMessage("Importa una ROM primero para crear respaldo.")
            return
        }
        if (activeJob?.isActive == true) {
            emitMessage("Hay otra operación en curso.")
            return
        }
        activeJob = viewModelScope.launch {
            _activeOperation.value = HashProgress(0L, 100L, "Preparando snapshot")
            try {
                val res = backupManager.createHeaderFstSnapshot(disc) { progress ->
                    _activeOperation.value = progress
                }
                res.onSuccess { record ->
                    repository.insertBackup(record)
                    refreshStorageStats()
                    emitMessage("Snapshot creado (${FormatUtils.formatBytes(record.sizeBytes)}).")
                }.onFailure { err ->
                    emitMessage("Error en snapshot: ${err.message}")
                }
            } catch (_: CancellationException) {
                // cancelled
            } finally {
                _activeOperation.value = null
            }
        }
    }

    fun createFullBackup() {
        val disc = uiState.value.activeDisc ?: run {
            emitMessage("Importa una ROM primero para crear respaldo.")
            return
        }
        if (activeJob?.isActive == true) {
            emitMessage("Hay otra operación en curso.")
            return
        }
        activeJob = viewModelScope.launch {
            _activeOperation.value = HashProgress(0L, maxOf(disc.fileSizeBytes, 1L), "Iniciando copia completa")
            try {
                val res = backupManager.createFullDiscBackup(disc) { progress ->
                    _activeOperation.value = progress
                }
                res.onSuccess { record ->
                    repository.insertBackup(record)
                    refreshStorageStats()
                    emitMessage("Respaldo completo verificado (${FormatUtils.formatBytes(record.sizeBytes)}).")
                }.onFailure { err ->
                    emitMessage("Error al respaldar: ${err.message}")
                }
            } catch (_: CancellationException) {
                // cancelled
            } finally {
                _activeOperation.value = null
            }
        }
    }

    fun verifyBackup(record: BackupRecord) {
        if (activeJob?.isActive == true) {
            emitMessage("Hay otra operación en curso.")
            return
        }
        activeJob = viewModelScope.launch {
            _activeOperation.value = HashProgress(0L, maxOf(record.sizeBytes, 1L), "Verificando ${record.fileName}")
            try {
                val res = backupManager.verifyBackup(record) { progress ->
                    _activeOperation.value = progress
                }
                res.onSuccess { state ->
                    repository.updateBackupVerification(record.id, state)
                    emitMessage("Integridad de ${record.fileName}: ${state.label}")
                }.onFailure { err ->
                    emitMessage("Error verificando respaldo: ${err.message}")
                }
            } catch (_: CancellationException) {
                // cancelled
            } finally {
                _activeOperation.value = null
            }
        }
    }

    fun prepareExportBackup(record: BackupRecord) {
        pendingExportBackup = record
    }

    fun completeExportBackup(targetUri: Uri) {
        val record = pendingExportBackup ?: return
        pendingExportBackup = null
        if (activeJob?.isActive == true) {
            emitMessage("Hay otra operación en curso.")
            return
        }
        activeJob = viewModelScope.launch {
            _activeOperation.value = HashProgress(0L, maxOf(record.sizeBytes, 1L), "Exportando ${record.fileName}")
            try {
                val res = backupManager.exportBackupToUri(record, targetUri) { progress ->
                    _activeOperation.value = progress
                }
                res.onSuccess { written ->
                    emitMessage("Respaldo exportado (${FormatUtils.formatBytes(written)}).")
                }.onFailure { err ->
                    emitMessage("Error al exportar: ${err.message}")
                }
            } catch (_: CancellationException) {
                // cancelled
            } finally {
                _activeOperation.value = null
            }
        }
    }

    fun deleteBackup(record: BackupRecord) {
        viewModelScope.launch {
            backupManager.deleteBackupFile(record)
            repository.deleteBackup(record.id)
            refreshStorageStats()
            emitMessage("Respaldo eliminado: ${record.fileName}")
        }
    }

    fun inspectFstEntry(entry: FstEntry) {
        val disc = uiState.value.activeDisc ?: return
        _inspectedResource.value = null
        _comparisonResult.value = null
        viewModelScope.launch {
            val res = discFileReader.inspectFstEntryHeader(disc, entry, maxBytes = 4096)
            res.onSuccess { report ->
                _inspectedResource.value = report
            }.onFailure { err ->
                emitMessage("No se pudo inspeccionar: ${err.message}")
            }
        }
    }

    fun clearInspector() {
        _inspectedResource.value = null
        _comparisonResult.value = null
    }

    fun compareFstEntryWithUri(entry: FstEntry, externalUri: Uri) {
        val disc = uiState.value.activeDisc ?: return
        if (activeJob?.isActive == true) {
            emitMessage("Espera a que termine la operación actual.")
            return
        }
        activeJob = viewModelScope.launch {
            _activeOperation.value = HashProgress(0L, maxOf(entry.sizeBytes, 1L), "Comparando ${entry.name}")
            try {
                val res = discFileReader.compareFstEntryWithExternalUri(
                    discUri = Uri.parse(disc.uriString),
                    entry = entry,
                    externalUri = externalUri,
                    onProgress = { _activeOperation.value = it },
                )
                res.onSuccess { cmp ->
                    _comparisonResult.value = cmp
                    emitMessage(
                        if (cmp.isIdentical) "Archivos idénticos (100%)."
                        else "Diferencia detectada (${"%.1f".format(cmp.similarityPercent)}% similar)."
                    )
                }.onFailure { err ->
                    emitMessage("Error comparando: ${err.message}")
                }
            } catch (_: CancellationException) {
                // cancelled cleanly
            } finally {
                _activeOperation.value = null
            }
        }
    }

    fun prepareZipExport(entries: List<FstEntry>) {
        pendingZipEntries = entries.filter { !it.isDirectory }
    }

    fun completeZipExport(targetUri: Uri) {
        val disc = uiState.value.activeDisc ?: return
        val entries = pendingZipEntries
        pendingZipEntries = emptyList()
        if (entries.isEmpty()) return
        if (activeJob?.isActive == true) {
            emitMessage("Espera a que termine la operación actual.")
            return
        }
        activeJob = viewModelScope.launch {
            _activeOperation.value = HashProgress(0L, 100L, "Preparando exportación ZIP")
            try {
                val res = discFileReader.exportMultipleFstEntriesToZip(
                    discUri = Uri.parse(disc.uriString),
                    entries = entries,
                    targetUri = targetUri,
                    onProgress = { _activeOperation.value = it },
                )
                res.onSuccess { bytes ->
                    emitMessage("Exportados ${entries.size} archivos (${FormatUtils.formatBytes(bytes)}).")
                }.onFailure { err ->
                    emitMessage("Error en exportación ZIP: ${err.message}")
                }
            } catch (_: CancellationException) {
                // cancelled
            } finally {
                _activeOperation.value = null
            }
        }
    }

    fun stageFstReplacement(
        entry: FstEntry,
        externalUri: Uri,
        category: StagedModCategory = StagedModCategory.FST_FILE,
        note: String? = null,
    ) {
        val disc = uiState.value.activeDisc ?: run {
            emitMessage("Importa una ROM primero.")
            return
        }
        if (activeJob?.isActive == true) {
            emitMessage("Espera a que termine la operación actual.")
            return
        }
        activeJob = viewModelScope.launch {
            _activeOperation.value = HashProgress(0L, maxOf(entry.sizeBytes, 1L), "Preparando sustitución segura")
            try {
                // Auto-snapshot backup before staging if none exists yet for safety
                val hasBackup = uiState.value.backups.any { it.sourceDiscId == disc.id }
                if (!hasBackup) {
                    backupManager.createHeaderFstSnapshot(disc) { _activeOperation.value = it }
                        .onSuccess { repository.insertBackup(it) }
                }
                val staged = discFileReader.stageExternalFile(externalUri, "fst_replacements", entry.name)
                    .getOrThrow()
                val file = staged.first
                val crc = staged.second
                val sha1 = staged.third
                val size = file.length()
                val fits = size <= entry.sizeBytes
                val aligned = (size % 32L) == 0L
                val record = StagedModRecord(
                    sourceDiscId = disc.id,
                    gameId = disc.gameId,
                    category = category,
                    targetFstPath = entry.fullPath,
                    targetLabel = entry.name,
                    originalSizeBytes = entry.sizeBytes,
                    originalCrc32 = _comparisonResult.value?.originalCrc32,
                    replacementLocalPath = file.absolutePath,
                    replacementFileName = file.name,
                    replacementSizeBytes = size,
                    replacementCrc32 = crc,
                    replacementSha1 = sha1,
                    sizeFitsOriginalSlot = fits,
                    isAligned32Bytes = aligned,
                    loopMetadataNote = note,
                    status = StagedModStatus.NEEDS_REBUILD,
                    createdAtMillis = System.currentTimeMillis(),
                )
                repository.insertStagedMod(record)
                refreshStorageStats()
                emitMessage("Sustitución registrada (original intacto). Rebuild ISO pendiente.")
            } catch (_: CancellationException) {
                // cancelled
            } catch (e: Exception) {
                emitMessage("Error registrando sustitución: ${e.message}")
            } finally {
                _activeOperation.value = null
            }
        }
    }

    fun registerStagedLocalFile(
        localFile: File,
        category: StagedModCategory,
        targetPath: String,
        targetLabel: String,
        originalSizeBytes: Long = 0L,
        loopNote: String? = null,
    ) {
        val disc = uiState.value.activeDisc
        viewModelScope.launch {
            val (crcHex, sha1Hex) = withContext(Dispatchers.IO) {
                val crc = CRC32()
                val sha = MessageDigest.getInstance("SHA-1")
                val buf = ByteArray(64 * 1024)
                FileInputStream(localFile).use { fis ->
                    while (true) {
                        val n = fis.read(buf)
                        if (n <= 0) break
                        crc.update(buf, 0, n)
                        sha.update(buf, 0, n)
                    }
                }
                "%08X".format(crc.value) to sha.digest().toHexUpper()
            }
            val size = localFile.length()
            repository.insertStagedMod(
                StagedModRecord(
                    sourceDiscId = disc?.id ?: 0L,
                    gameId = disc?.gameId.orEmpty().ifBlank { "LOCAL" },
                    category = category,
                    targetFstPath = targetPath,
                    targetLabel = targetLabel,
                    originalSizeBytes = originalSizeBytes,
                    originalCrc32 = null,
                    replacementLocalPath = localFile.absolutePath,
                    replacementFileName = localFile.name,
                    replacementSizeBytes = size,
                    replacementCrc32 = crcHex,
                    replacementSha1 = sha1Hex,
                    sizeFitsOriginalSlot = originalSizeBytes <= 0L || size <= originalSizeBytes,
                    isAligned32Bytes = (size % 32L) == 0L,
                    loopMetadataNote = loopNote,
                    status = StagedModStatus.STAGED_ACTIVE,
                    createdAtMillis = System.currentTimeMillis(),
                )
            )
            refreshStorageStats()
            emitMessage("Guardado: ${localFile.name} (CRC32 $crcHex)")
        }
    }

    fun toggleStagedModStatus(record: StagedModRecord) {
        val next = when (record.status) {
            StagedModStatus.STAGED_ACTIVE -> StagedModStatus.DISABLED
            StagedModStatus.DISABLED -> StagedModStatus.STAGED_ACTIVE
            StagedModStatus.NEEDS_REBUILD -> StagedModStatus.DISABLED
            StagedModStatus.RESTORED -> StagedModStatus.STAGED_ACTIVE
        }
        viewModelScope.launch {
            repository.updateStagedModStatus(record.id, next)
            emitMessage("${record.targetLabel}: ${next.label}")
        }
    }

    fun restoreAndDeleteStagedMod(record: StagedModRecord) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { File(record.replacementLocalPath).delete() }
            }
            repository.deleteStagedMod(record.id)
            refreshStorageStats()
            emitMessage("Restaurado al original: ${record.targetLabel}")
        }
    }

    fun notifyMessage(text: String) {
        emitMessage(text)
    }

    // ---- Phase 8: Mod Manager & Profiles ----

    fun createModProfile(name: String, description: String) {
        val cleanName = name.trim().ifBlank { "Perfil ${uiState.value.profiles.size + 1}" }
        val activeMods = uiState.value.stagedMods
            .filter { it.status == StagedModStatus.STAGED_ACTIVE || it.status == StagedModStatus.NEEDS_REBUILD }
        viewModelScope.launch {
            repository.insertProfile(
                ModProfile(
                    name = cleanName,
                    description = description.trim(),
                    gameId = uiState.value.activeDisc?.gameId.orEmpty().ifBlank { "LOCAL" },
                    enabledModIds = activeMods.map { it.id },
                    loadOrderIds = activeMods.map { it.id },
                    isActive = uiState.value.profiles.isEmpty(),
                    createdAtMillis = System.currentTimeMillis(),
                )
            )
            emitMessage("Perfil guardado: $cleanName (${activeMods.size} mods)")
        }
    }

    fun duplicateModProfile(profile: ModProfile) {
        viewModelScope.launch {
            repository.insertProfile(
                profile.copy(
                    id = 0,
                    name = "${profile.name} (Copia)",
                    isActive = false,
                    createdAtMillis = System.currentTimeMillis(),
                )
            )
            emitMessage("Perfil duplicado: ${profile.name}")
        }
    }

    fun renameModProfile(profile: ModProfile, newName: String) {
        val clean = newName.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            repository.updateProfile(profile.copy(name = clean))
            emitMessage("Perfil renombrado: $clean")
        }
    }

    fun applyModProfile(profile: ModProfile) {
        val enabledSet = profile.enabledModIds.toSet()
        viewModelScope.launch {
            repository.activateProfile(profile.id)
            uiState.value.stagedMods.forEach { mod ->
                val target = if (mod.id in enabledSet) StagedModStatus.STAGED_ACTIVE else StagedModStatus.DISABLED
                if (mod.status != target) {
                    repository.updateStagedModStatus(mod.id, target)
                }
            }
            emitMessage("Perfil aplicado: ${profile.name}")
        }
    }

    fun deleteModProfile(profile: ModProfile) {
        viewModelScope.launch {
            repository.deleteProfile(profile.id)
            emitMessage("Perfil eliminado: ${profile.name}")
        }
    }

    fun prepareExportDjMod(packageName: String, version: String, mods: List<StagedModRecord>) {
        pendingExportPackageName = packageName.trim().ifBlank { "DefJamModPack" }
        pendingExportPackageVersion = version.trim().ifBlank { "1.0" }
        pendingExportPackageMods = mods
    }

    fun completeExportDjMod(targetUri: Uri) {
        val mods = pendingExportPackageMods
        pendingExportPackageMods = emptyList()
        if (mods.isEmpty()) return
        viewModelScope.launch {
            _activeOperation.value = HashProgress(0L, 100L, "Empaquetando .djmod (SHA-256)")
            try {
                ModPackageEngine.exportModPackageToUri(
                    context = getApplication(),
                    packageName = pendingExportPackageName,
                    version = pendingExportPackageVersion,
                    mods = mods,
                    targetUri = targetUri,
                ).onSuccess { count ->
                    emitMessage("Paquete .djmod exportado ($count archivo(s) con SHA-256).")
                }.onFailure { err ->
                    emitMessage("Error exportando paquete: ${err.message}")
                }
            } finally {
                _activeOperation.value = null
            }
        }
    }

    fun importDjModPackage(sourceUri: Uri) {
        val activeDiscId = uiState.value.activeDisc?.id ?: 0L
        viewModelScope.launch {
            _activeOperation.value = HashProgress(0L, 100L, "Validando paquete .djmod")
            try {
                ModPackageEngine.importAndValidatePackage(
                    context = getApplication(),
                    sourceUri = sourceUri,
                    activeDiscId = activeDiscId,
                ).onSuccess { validation ->
                    _lastPackageValidation.value = validation
                    validation.importedRecords.forEach { rec ->
                        repository.insertStagedMod(rec)
                    }
                    refreshStorageStats()
                    emitMessage(
                        "Paquete \"${validation.packageName}\": ${validation.importedCount} OK, ${validation.rejectedCount} rechazados."
                    )
                }.onFailure { err ->
                    emitMessage("Paquete rechazado: ${err.message}")
                }
            } finally {
                _activeOperation.value = null
            }
        }
    }

    fun clearPackageValidation() {
        _lastPackageValidation.value = null
    }

    // ---- Phase 9: GameCube ISO Builder ----

    fun prepareIsoBuild(selectedModIds: Set<Long>, outputFileName: String) {
        pendingBuildSelectedIds = selectedModIds
        pendingBuildOutputFileName = outputFileName
    }

    fun completeIsoBuildToUri(targetUri: Uri) {
        val disc = uiState.value.activeDisc ?: run {
            emitMessage("Importa una ISO GameCube válida primero.")
            return
        }
        if (disc.format != DiscContainerFormat.ISO) {
            emitMessage("El constructor ISO requiere origen .ISO (decodificación RVZ Zstd pendiente).")
            return
        }
        if (activeJob?.isActive == true) {
            emitMessage("Hay otra operación en curso.")
            return
        }
        val selectedMods = uiState.value.stagedMods.filter { it.id in pendingBuildSelectedIds }
        val conflicts = ModPackageEngine.detectConflicts(selectedMods)
        if (conflicts.isNotEmpty()) {
            emitMessage("Conflicto: ${conflicts.size} ruta(s) FST duplicada(s). Resuélvelo antes de compilar.")
            return
        }
        val app = getApplication<Application>()
        val stats = discFileReader.getDeviceStorageStats()
        val requiredFree = disc.fileSizeBytes * 2L + 128L * 1024L * 1024L
        if (stats.freeBytes < requiredFree) {
            emitMessage(
                "Espacio insuficiente: se requieren ~${FormatUtils.formatBytes(requiredFree)} libres para construir de forma segura sin tocar el original."
            )
            return
        }

        val outName = pendingBuildOutputFileName
        pendingBuildSelectedIds = emptySet()

        activeJob = viewModelScope.launch(Dispatchers.IO) {
            val cacheBuildDir = File(app.cacheDir, "iso_build_${System.currentTimeMillis()}").apply { mkdirs() }
            val tempSrc = File(cacheBuildDir, "source.iso")
            val tempOut = File(cacheBuildDir, "output.iso")
            try {
                _activeOperation.value = HashProgress(0L, maxOf(disc.fileSizeBytes, 1L), "Copiando ISO a área temporal segura")
                val srcStream = app.contentResolver.openInputStream(Uri.parse(disc.uriString))
                    ?: throw IllegalStateException("No se pudo abrir la ISO original.")
                srcStream.use { input ->
                    tempSrc.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var copied = 0L
                        var lastReport = 0L
                        while (true) {
                            ensureActive()
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            copied += n
                            val now = System.currentTimeMillis()
                            if (now - lastReport >= 120L || copied >= disc.fileSizeBytes) {
                                lastReport = now
                                _activeOperation.value = HashProgress(
                                    copied.coerceAtMost(disc.fileSizeBytes),
                                    maxOf(disc.fileSizeBytes, 1L),
                                    "Leyendo ISO origen (original intacto)"
                                )
                            }
                        }
                        output.flush()
                    }
                }

                val replacementMap = selectedMods
                    .filter { it.targetFstPath.startsWith("/") && File(it.replacementLocalPath).exists() }
                    .associate { it.targetFstPath to File(it.replacementLocalPath) }

                val report = GameCubeIsoBuilder.rebuildIsoFromFile(
                    sourceIso = tempSrc,
                    outputIso = tempOut,
                    replacementsByFstPath = replacementMap,
                    onProgress = { progress -> _activeOperation.value = progress },
                ).getOrThrow()

                _activeOperation.value = HashProgress(0L, maxOf(tempOut.length(), 1L), "Exportando ISO final")
                val outStream = app.contentResolver.openOutputStream(targetUri)
                    ?: throw IllegalStateException("No se pudo escribir el archivo de destino.")
                outStream.use { out ->
                    tempOut.inputStream().use { inp ->
                        val buf = ByteArray(64 * 1024)
                        var written = 0L
                        var lastReport = 0L
                        val total = maxOf(tempOut.length(), 1L)
                        while (true) {
                            ensureActive()
                            val n = inp.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            written += n
                            val now = System.currentTimeMillis()
                            if (now - lastReport >= 120L || written >= total) {
                                lastReport = now
                                _activeOperation.value = HashProgress(written, total, "Guardando ISO en destino SAF")
                            }
                        }
                        out.flush()
                    }
                }

                _lastBuildReport.value = report
                repository.insertBuildHistory(
                    BuildHistoryRecord(
                        sourceDiscId = disc.id,
                        gameId = disc.gameId,
                        outputFileName = outName,
                        outputSizeBytes = report.outputSizeBytes,
                        sha256Hex = report.sha256Hex,
                        replacedFileCount = report.replacedFileCount,
                        totalFileCount = report.totalFileCount,
                        integrityValid = report.integrityValid,
                        warningsSummary = report.warnings.joinToString(" | "),
                        createdAtMillis = System.currentTimeMillis(),
                    )
                )
                refreshStorageStats()
                emitMessage(
                    if (report.integrityValid) "ISO generada y verificada (${report.replacedFileCount} arch. sustituidos)."
                    else "ISO generada con advertencias — revisa el reporte."
                )
            } catch (_: CancellationException) {
                emitMessage("Construcción de ISO cancelada.")
            } catch (t: Throwable) {
                emitMessage("Error en construcción ISO: ${t.message}")
            } finally {
                cacheBuildDir.deleteRecursively()
                _activeOperation.value = null
            }
        }
    }

    fun deleteBuildHistory(record: BuildHistoryRecord) {
        viewModelScope.launch {
            repository.deleteBuildHistory(record.id)
        }
    }

    suspend fun readFstEntryBytesForAudio(entry: FstEntry, maxBytes: Int = 20 * 1024 * 1024): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val disc = uiState.value.activeDisc ?: throw IllegalStateException("Sin ROM activa.")
                require(disc.format == DiscContainerFormat.ISO) { "Lectura directa solo disponible en ISO." }
                require(entry.sizeBytes in 1..maxBytes.toLong()) {
                    "Archivo demasiado grande para cargar en reproductor (${FormatUtils.formatBytes(entry.sizeBytes)})."
                }
                discFileReader.readRange(Uri.parse(disc.uriString), entry.discOffset, entry.sizeBytes.toInt())
            }
        }

    suspend fun readFstEntryBytesForGraphics(entry: FstEntry, maxBytes: Int = 16 * 1024 * 1024): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val disc = uiState.value.activeDisc ?: throw IllegalStateException("Sin ROM activa.")
                require(disc.format == DiscContainerFormat.ISO) { "Lectura directa solo disponible en ISO." }
                require(entry.sizeBytes in 1..maxBytes.toLong()) {
                    "Archivo demasiado grande para previsualizar (${FormatUtils.formatBytes(entry.sizeBytes)})."
                }
                discFileReader.readRange(Uri.parse(disc.uriString), entry.discOffset, entry.sizeBytes.toInt())
            }
        }

    private fun emitMessage(text: String) {
        _messages.tryEmit(text)
    }
}
