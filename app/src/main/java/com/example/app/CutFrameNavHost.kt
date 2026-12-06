package com.example.app

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.feature.editor.EditorScreen
import com.example.feature.editor.EditorViewModel
import com.example.feature.export.ExportScreen
import com.example.feature.export.ExportViewModel
import com.example.feature.home.HomeScreen
import com.example.feature.home.HomeViewModel
import com.example.feature.media.MediaImportScreen
import com.example.feature.media.MediaImportViewModel
import com.example.feature.settings.SettingsScreen
import com.example.feature.settings.SettingsViewModel

@Composable
fun CutFrameNavHost(
    container: AppContainer,
    navController: NavHostController = rememberNavController()
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute
    ) {
        composable<HomeRoute> {
            val viewModel: HomeViewModel = viewModel(
                factory = HomeViewModel.Factory(
                    observeProjectsUseCase = container.observeProjectsUseCase,
                    createProjectUseCase = container.createProjectUseCase,
                    renameProjectUseCase = container.renameProjectUseCase,
                    duplicateProjectUseCase = container.duplicateProjectUseCase,
                    deleteProjectUseCase = container.deleteProjectUseCase,
                    preferencesRepository = container.preferencesRepository
                )
            )
            HomeScreen(
                viewModel = viewModel,
                onOpenEditor = { projectId ->
                    navController.navigate(EditorRoute(projectId))
                },
                onOpenMediaImport = {
                    navController.navigate(MediaImportRoute(projectId = null))
                },
                onOpenSettings = {
                    navController.navigate(SettingsRoute)
                }
            )
        }

        composable<MediaImportRoute> { backStackEntry ->
            val route: MediaImportRoute = backStackEntry.toRoute()
            val viewModel: MediaImportViewModel = viewModel(
                factory = MediaImportViewModel.Factory(
                    projectId = route.projectId,
                    projectRepository = container.projectRepository,
                    preferencesRepository = container.preferencesRepository,
                    mediaStorageManager = container.mediaStorageManager
                )
            )
            MediaImportScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onOpenEditor = { projectId ->
                    navController.navigate(EditorRoute(projectId)) {
                        popUpTo<HomeRoute>()
                    }
                }
            )
        }

        composable<EditorRoute> { backStackEntry ->
            val route: EditorRoute = backStackEntry.toRoute()
            val viewModel: EditorViewModel = viewModel(
                factory = EditorViewModel.Factory(
                    appContext = container.appContext,
                    projectId = route.projectId,
                    projectRepository = container.projectRepository,
                    preferencesRepository = container.preferencesRepository,
                    mediaStorageManager = container.mediaStorageManager,
                    soundEffectGenerator = container.soundEffectGenerator
                )
            )
            EditorScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onAddMedia = { projectId ->
                    navController.navigate(MediaImportRoute(projectId = projectId))
                },
                onOpenExport = { projectId ->
                    navController.navigate(ExportRoute(projectId = projectId))
                }
            )
        }

        composable<ExportRoute> { backStackEntry ->
            val route: ExportRoute = backStackEntry.toRoute()
            val viewModel: ExportViewModel = viewModel(
                factory = ExportViewModel.Factory(
                    appContext = container.appContext,
                    projectId = route.projectId,
                    projectRepository = container.projectRepository,
                    preferencesRepository = container.preferencesRepository,
                    exportEngine = container.media3ExportEngine
                )
            )
            ExportScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable<SettingsRoute> {
            val viewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.Factory(
                    preferencesRepository = container.preferencesRepository
                )
            )
            SettingsScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
