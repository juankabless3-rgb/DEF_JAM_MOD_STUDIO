package com.example.ui

import android.annotation.SuppressLint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.core.disc.FormatUtils
import com.example.core.model.BackupRecord
import com.example.core.model.DiscContainerFormat
import com.example.core.model.FstEntry
import com.example.editors.contract.EditorModuleId
import com.example.editors.contract.EditorRegistry
import com.example.ui.screens.BackupsScreen
import com.example.ui.screens.EditorDetailScreen
import com.example.ui.screens.FstExplorerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ModulesHubScreen
import com.example.ui.state.StudioViewModel
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.ObsidianVoid

private object StudioRoutes {
    const val HOME = "home"
    const val FST = "fst"
    const val BACKUPS = "backups"
    const val MODULES = "modules"
    const val MOD_MANAGER = "mod_manager"
    const val ISO_BUILDER = "iso_builder"
    const val EDITOR_DETAIL = "editor/{moduleKey}"

    fun editor(id: EditorModuleId): String = "editor/${id.routeKey}"
}

private data class StudioNavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val studioTabs = listOf(
    StudioNavTab(StudioRoutes.HOME, R.string.nav_home, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_home"),
    StudioNavTab(StudioRoutes.FST, R.string.nav_fst, Icons.Rounded.FolderOpen, Icons.Outlined.FolderOpen, "nav_fst"),
    StudioNavTab(StudioRoutes.BACKUPS, R.string.nav_backups, Icons.Rounded.Backup, Icons.Outlined.Backup, "nav_backups"),
    StudioNavTab(StudioRoutes.MODULES, R.string.nav_modules, Icons.Rounded.Widgets, Icons.Outlined.Widgets, "nav_modules"),
)

@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
fun DefJamStudioApp(
    viewModel: StudioViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // SAF OpenDocument launchers (zero broad storage permissions — Google Play compliant)
    val openIsoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importDisc(uri, DiscContainerFormat.ISO)
        }
    }
    val openRvzLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importDisc(uri, DiscContainerFormat.RVZ)
        }
    }
    // SAF CreateDocument launchers for real FST extraction & backup export
    val extractFstLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            viewModel.completeExtractFstEntry(uri)
        }
    }
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            viewModel.completeExportBackup(uri)
        }
    }
    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            viewModel.completeZipExport(uri)
        }
    }
    val importDjModLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importDjModPackage(uri)
        }
    }
    val exportDjModLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            viewModel.completeExportDjMod(uri)
        }
    }
    val buildIsoOutputLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            viewModel.completeIsoBuildToUri(uri)
        }
    }

    val launchImportIso = {
        openIsoLauncher.launch(arrayOf("*/*"))
    }
    val launchImportRvz = {
        openRvzLauncher.launch(arrayOf("*/*"))
    }
    val launchExtractEntry: (FstEntry) -> Unit = { entry ->
        viewModel.prepareExtractFstEntry(entry)
        extractFstLauncher.launch(FormatUtils.sanitizeFileName(entry.name))
    }
    val launchExportZip: (List<FstEntry>) -> Unit = { entries ->
        viewModel.prepareZipExport(entries)
        val gid = uiState.activeDisc?.gameId.orEmpty().ifBlank { "fst" }
        exportZipLauncher.launch("${FormatUtils.sanitizeFileName(gid)}_selected_fst.zip")
    }
    val launchExportBackup: (BackupRecord) -> Unit = { record ->
        viewModel.prepareExportBackup(record)
        exportBackupLauncher.launch(FormatUtils.sanitizeFileName(record.fileName))
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val isTopLevelRoute = studioTabs.any { it.route == currentRoute }
    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }
    val openEditor: (EditorModuleId) -> Unit = { id ->
        navController.navigate(StudioRoutes.editor(id)) {
            launchSingleTop = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase),
    ) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBase,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ObsidianElevated,
                        contentColor = InkPrimary,
                        actionColor = AmberPrimary,
                    )
                }
            },
            bottomBar = {
                if (!useNavRail && isTopLevelRoute) {
                    ColumnNavBar(
                        currentRoute = currentRoute,
                        onNavigate = navigateToTab,
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail && isTopLevelRoute) {
                    NavigationRail(
                        containerColor = ObsidianVoid,
                        contentColor = InkSecondary,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        studioTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AmberPrimary,
                                    selectedTextColor = AmberPrimary,
                                    indicatorColor = AmberContainer,
                                    unselectedIconColor = InkSecondary,
                                    unselectedTextColor = InkSecondary,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                    VerticalDivider(color = ObsidianStroke)
                }

                NavHost(
                    navController = navController,
                    startDestination = StudioRoutes.HOME,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    composable(StudioRoutes.HOME) {
                        HomeScreen(
                            uiState = uiState,
                            onImportIso = launchImportIso,
                            onImportRvz = launchImportRvz,
                            onAnalyzeRom = { viewModel.analyzeActiveDiscIntegrity() },
                            onCancelOperation = { viewModel.cancelActiveOperation() },
                            onSelectDisc = { id -> viewModel.selectActiveDisc(id) },
                            onRemoveDisc = { disc -> viewModel.removeDisc(disc) },
                            onOpenEditor = openEditor,
                            onOpenFst = { navigateToTab(StudioRoutes.FST) },
                            onScanResources = { viewModel.scanActiveDiscResources() },
                        )
                    }

                    composable(StudioRoutes.FST) {
                        FstExplorerScreen(
                            uiState = uiState,
                            onImportIso = launchImportIso,
                            onReloadFst = { viewModel.reloadFst() },
                            onExtractEntry = launchExtractEntry,
                            onExportZip = launchExportZip,
                            onInspectEntry = { entry -> viewModel.inspectFstEntry(entry) },
                            onClearInspector = { viewModel.clearInspector() },
                            onCompareEntry = { entry, uri -> viewModel.compareFstEntryWithUri(entry, uri) },
                            onStageReplacement = { entry, uri -> viewModel.stageFstReplacement(entry, uri) },
                            onCancelOperation = { viewModel.cancelActiveOperation() },
                        )
                    }

                    composable(StudioRoutes.BACKUPS) {
                        BackupsScreen(
                            uiState = uiState,
                            onCreateSnapshot = { viewModel.createSnapshotBackup() },
                            onCreateFullBackup = { viewModel.createFullBackup() },
                            onVerifyBackup = { record -> viewModel.verifyBackup(record) },
                            onExportBackup = launchExportBackup,
                            onDeleteBackup = { record -> viewModel.deleteBackup(record) },
                            onImportIso = launchImportIso,
                            onCancelOperation = { viewModel.cancelActiveOperation() },
                        )
                    }

                    composable(StudioRoutes.MODULES) {
                        ModulesHubScreen(
                            uiState = uiState,
                            onOpenEditor = openEditor,
                            onOpenModManager = { navController.navigate(StudioRoutes.MOD_MANAGER) { launchSingleTop = true } },
                            onOpenIsoBuilder = { navController.navigate(StudioRoutes.ISO_BUILDER) { launchSingleTop = true } },
                        )
                    }

                    composable(StudioRoutes.MOD_MANAGER) {
                        com.example.ui.screens.ModManagerScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onImportPackage = { importDjModLauncher.launch(arrayOf("*/*")) },
                            onExportPackage = { name, ver, mods ->
                                viewModel.prepareExportDjMod(name, ver, mods)
                                exportDjModLauncher.launch("${FormatUtils.sanitizeFileName(name)}.djmod")
                            },
                            onToggleMod = { viewModel.toggleStagedModStatus(it) },
                            onDeleteMod = { viewModel.restoreAndDeleteStagedMod(it) },
                            onCreateProfile = { name, desc -> viewModel.createModProfile(name, desc) },
                            onDuplicateProfile = { viewModel.duplicateModProfile(it) },
                            onRenameProfile = { p, n -> viewModel.renameModProfile(p, n) },
                            onApplyProfile = { viewModel.applyModProfile(it) },
                            onDeleteProfile = { viewModel.deleteModProfile(it) },
                            onOpenBackups = { navigateToTab(StudioRoutes.BACKUPS) },
                            onOpenIsoBuilder = { navController.navigate(StudioRoutes.ISO_BUILDER) { launchSingleTop = true } },
                            onCancelOperation = { viewModel.cancelActiveOperation() },
                            onClearValidation = { viewModel.clearPackageValidation() },
                        )
                    }

                    composable(StudioRoutes.ISO_BUILDER) {
                        com.example.ui.screens.IsoBuilderScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onImportIso = launchImportIso,
                            onStartBuild = { selectedIds, outName ->
                                viewModel.prepareIsoBuild(selectedIds, outName)
                                buildIsoOutputLauncher.launch(outName)
                            },
                            onCancelOperation = { viewModel.cancelActiveOperation() },
                            onDeleteHistory = { viewModel.deleteBuildHistory(it) },
                        )
                    }

                    composable(
                        route = StudioRoutes.EDITOR_DETAIL,
                        arguments = listOf(navArgument("moduleKey") { type = NavType.StringType }),
                    ) { entry ->
                        val key = entry.arguments?.getString("moduleKey")
                        val module = remember(key) { EditorRegistry.byRouteKey(key) }
                        when (module.id) {
                            EditorModuleId.CHARACTER -> {
                                com.example.ui.screens.CharacterEditorScreen(
                                    uiState = uiState,
                                    onBack = { navController.popBackStack() },
                                    onExtractEntry = launchExtractEntry,
                                    onSaveVariant = { file, category, targetPath, label ->
                                        viewModel.registerStagedLocalFile(file, category, targetPath, label)
                                    },
                                    onToggleMod = { mod -> viewModel.toggleStagedModStatus(mod) },
                                    onRestoreMod = { mod -> viewModel.restoreAndDeleteStagedMod(mod) },
                                    onNotify = { msg -> viewModel.notifyMessage(msg) },
                                )
                            }
                            EditorModuleId.MUSIC -> {
                                com.example.ui.screens.MusicStudioScreen(
                                    uiState = uiState,
                                    onBack = { navController.popBackStack() },
                                    onReadFstAudio = { fstEntry -> viewModel.readFstEntryBytesForAudio(fstEntry) },
                                    onExtractEntry = launchExtractEntry,
                                    onSaveStagedAudio = { file, targetPath, label, origSize, loopNote ->
                                        viewModel.registerStagedLocalFile(
                                            localFile = file,
                                            category = com.example.core.model.StagedModCategory.AUDIO_TRACK,
                                            targetPath = targetPath,
                                            targetLabel = label,
                                            originalSizeBytes = origSize,
                                            loopNote = loopNote,
                                        )
                                    },
                                    onToggleMod = { mod -> viewModel.toggleStagedModStatus(mod) },
                                    onRestoreMod = { mod -> viewModel.restoreAndDeleteStagedMod(mod) },
                                    onNotify = { msg -> viewModel.notifyMessage(msg) },
                                )
                            }
                            EditorModuleId.STYLE -> {
                                com.example.ui.screens.StyleEditorScreen(
                                    uiState = uiState,
                                    onBack = { navController.popBackStack() },
                                    onExtractEntry = launchExtractEntry,
                                    onSaveVariant = { file, category, targetPath, label, note ->
                                        viewModel.registerStagedLocalFile(
                                            localFile = file,
                                            category = category,
                                            targetPath = targetPath,
                                            targetLabel = label,
                                            loopNote = note,
                                        )
                                    },
                                    onToggleMod = { viewModel.toggleStagedModStatus(it) },
                                    onRestoreMod = { viewModel.restoreAndDeleteStagedMod(it) },
                                    onNotify = { viewModel.notifyMessage(it) },
                                )
                            }
                            EditorModuleId.GRAPHICS -> {
                                com.example.ui.screens.GraphicsEngineScreen(
                                    uiState = uiState,
                                    onBack = { navController.popBackStack() },
                                    onReadFstBytes = { entry -> viewModel.readFstEntryBytesForGraphics(entry) },
                                    onExtractEntry = launchExtractEntry,
                                    onSaveGraphicsVariant = { file, category, targetPath, label, note ->
                                        viewModel.registerStagedLocalFile(
                                            localFile = file,
                                            category = category,
                                            targetPath = targetPath,
                                            targetLabel = label,
                                            loopNote = note,
                                        )
                                    },
                                    onToggleMod = { viewModel.toggleStagedModStatus(it) },
                                    onRestoreMod = { viewModel.restoreAndDeleteStagedMod(it) },
                                    onNotify = { viewModel.notifyMessage(it) },
                                )
                            }
                            else -> {
                                EditorDetailScreen(
                                    module = module,
                                    uiState = uiState,
                                    onBack = { navController.popBackStack() },
                                    onImportIso = launchImportIso,
                                    onOpenFullFst = { navigateToTab(StudioRoutes.FST) },
                                    onCreateSnapshot = { viewModel.createSnapshotBackup() },
                                    onExtractEntry = launchExtractEntry,
                                    onCancelOperation = { viewModel.cancelActiveOperation() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnNavBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
) {
    androidx.compose.foundation.layout.Column(
        modifier = Modifier.background(ObsidianVoid),
    ) {
        HorizontalDivider(color = ObsidianStroke, thickness = 1.dp)
        NavigationBar(
            containerColor = ObsidianVoid,
            contentColor = InkSecondary,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets.navigationBars,
        ) {
            studioTabs.forEach { tab ->
                val selected = currentRoute == tab.route
                NavigationBarItem(
                    selected = selected,
                    onClick = { onNavigate(tab.route) },
                    icon = {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = stringResource(tab.labelRes),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(tab.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AmberPrimary,
                        selectedTextColor = AmberPrimary,
                        indicatorColor = AmberContainer,
                        unselectedIconColor = InkSecondary,
                        unselectedTextColor = InkSecondary,
                    ),
                    modifier = Modifier.testTag(tab.testTag),
                )
            }
        }
    }
}
