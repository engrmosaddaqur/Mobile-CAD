package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.cad.engine.CadWorkspaceViewModel
import com.example.cad.engine.HomeViewModel
import com.example.cad.model.CadSourceFormat
import com.example.data.UserPreferencesRepository
import com.example.ui.home.HomeScreen
import com.example.ui.screens.HelpScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MobileCadTheme
import com.example.ui.workspace.CadWorkspaceScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val incomingUri: Uri? = if (intent?.action == Intent.ACTION_VIEW) intent.data else null

        setContent {
            val homeViewModel: HomeViewModel = viewModel()
            val prefs by homeViewModel.preferences.collectAsStateWithLifecycle()
            val recentDrawings by homeViewModel.recentDrawings.collectAsStateWithLifecycle()
            val pendingRecovery by homeViewModel.pendingRecovery.collectAsStateWithLifecycle()
            val backupIds by homeViewModel.backupIds.collectAsStateWithLifecycle()
            val importError by homeViewModel.importError.collectAsStateWithLifecycle()
            val statusMessage by homeViewModel.statusMessage.collectAsStateWithLifecycle()
            val isHomeBusy by homeViewModel.isBusy.collectAsStateWithLifecycle()

            val navController = rememberNavController()
            val prefsRepo = UserPreferencesRepository(applicationContext)
            var handledIncomingUriStr by rememberSaveable { mutableStateOf<String?>(null) }

            val openFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                uri?.let {
                    homeViewModel.importFile(it) { importedId ->
                        navController.navigate("workspace/$importedId?recover=false")
                    }
                }
            }

            LaunchedEffect(incomingUri) {
                val uriStr = incomingUri?.toString()
                if (incomingUri != null && uriStr != handledIncomingUriStr) {
                    handledIncomingUriStr = uriStr
                    homeViewModel.importFile(incomingUri) { importedId ->
                        navController.navigate("workspace/$importedId?recover=false")
                    }
                }
            }

            MobileCadTheme(themeMode = prefs.themeMode) {
                NavHost(navController = navController, startDestination = ROUTE_HOME) {
                    composable(ROUTE_HOME) {
                        LaunchedEffect(Unit) {
                            homeViewModel.refreshRecoveryStatus()
                        }
                        HomeScreen(
                            recentDrawings = recentDrawings,
                            pendingRecovery = pendingRecovery,
                            backupIds = backupIds,
                            importError = importError,
                            statusMessage = statusMessage,
                            isBusy = isHomeBusy,
                            defaultUnits = prefs.defaultUnits,
                            workspaceViewMode = prefs.workspaceViewMode,
                            onSelectWorkspaceViewMode = homeViewModel::setWorkspaceViewMode,
                            computerModeEnabled = prefs.computerModeEnabled,
                            onToggleComputerMode = homeViewModel::setComputerMode,
                            onNewDrawing = {
                                homeViewModel.createNewDrawing(
                                    name = "Drawing_${System.currentTimeMillis() % 10000}",
                                    projectGroup = "Default Project",
                                    units = prefs.defaultUnits,
                                    sourceFormat = CadSourceFormat.DWG
                                ) { id ->
                                    navController.navigate("workspace/$id?recover=false")
                                }
                            },
                            onNewDwgDrawing = {
                                homeViewModel.createNewDrawing(
                                    name = "DWG_Drawing_${System.currentTimeMillis() % 10000}",
                                    projectGroup = "Default Project",
                                    units = prefs.defaultUnits,
                                    sourceFormat = CadSourceFormat.DWG
                                ) { id ->
                                    navController.navigate("workspace/$id?recover=false")
                                }
                            },
                            onOpenDrawingPicker = {
                                openFileLauncher.launch(arrayOf("*/*"))
                            },
                            onCreateProject = { name, group, units, format, template ->
                                homeViewModel.createNewDrawing(name, group, units, format, template) { id ->
                                    navController.navigate("workspace/$id?recover=false")
                                }
                            },
                            onOpenRecent = { id, recover ->
                                navController.navigate("workspace/$id?recover=$recover")
                            },
                            onDiscardRecovery = homeViewModel::discardRecovery,
                            onRenameDrawing = homeViewModel::renameDrawing,
                            onDuplicateDrawing = homeViewModel::duplicateDrawing,
                            onRestoreBackup = homeViewModel::restoreBackup,
                            onDeleteDrawing = homeViewModel::deleteDrawing,
                            onNavigateSettings = { navController.navigate(ROUTE_SETTINGS) },
                            onNavigateHelp = { navController.navigate(ROUTE_HELP) },
                            onDismissImportError = homeViewModel::dismissImportError,
                            onDismissStatusMessage = homeViewModel::dismissStatusMessage
                        )
                    }

                    composable(
                        route = "workspace/{drawingId}?recover={recover}",
                        arguments = listOf(
                            navArgument("drawingId") { type = NavType.StringType },
                            navArgument("recover") { type = NavType.BoolType; defaultValue = false }
                        )
                    ) { backStackEntry ->
                        val drawingId = backStackEntry.arguments?.getString("drawingId") ?: "new_blank"
                        val recover = backStackEntry.arguments?.getBoolean("recover") ?: false
                        val workspaceVm: CadWorkspaceViewModel = viewModel()

                        LaunchedEffect(drawingId, recover) {
                            workspaceVm.loadDrawing(drawingId, recoverAutosave = recover)
                        }

                        CadWorkspaceScreen(
                            viewModel = workspaceVm,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateHelp = { navController.navigate(ROUTE_HELP) }
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            preferences = prefs,
                            prefsRepo = prefsRepo,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    composable(ROUTE_HELP) {
                        HelpScreen(onNavigateBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }

    companion object {
        const val ROUTE_HOME = "home"
        const val ROUTE_SETTINGS = "settings"
        const val ROUTE_HELP = "help"
    }
}
