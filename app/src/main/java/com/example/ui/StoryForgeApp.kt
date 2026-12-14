package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.navigation.FrameEditorRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.ProjectCastRoute
import com.example.ui.navigation.ProjectExportRoute
import com.example.ui.navigation.ProjectMediaRoute
import com.example.ui.navigation.ProjectStoryRoute
import com.example.ui.navigation.ProjectStoryboardRoute
import com.example.ui.navigation.ProjectTimelineRoute
import com.example.ui.navigation.ProjectWalkthroughRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.screens.CastAndWorldScreen
import com.example.ui.screens.ExportCenterScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LiveWalkthroughScreen
import com.example.ui.screens.MediaLibraryScreen
import com.example.ui.screens.ProvidersAndSettingsScreen
import com.example.ui.screens.SceneFrameEditorScreen
import com.example.ui.screens.StoryEditorScreen
import com.example.ui.screens.StoryboardStudioScreen
import com.example.ui.screens.TimelineScreen
import com.example.ui.theme.StoryForgeTheme
import com.example.ui.walkthrough.WalkthroughStage

private data class WorkspaceTab(
    val label: String,
    val icon: ImageVector,
    val isSelected: (androidx.navigation.NavDestination?) -> Boolean,
    val navigate: (NavHostController, String) -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryForgeApp(
    currentUserId: String,
    onSignedOut: () -> Unit = {}
) {
    val context = LocalContext.current
    val homeViewModel: HomeViewModel = viewModel(
        key = currentUserId,
        factory = HomeViewModel.provideFactory(context, currentUserId)
    )
    val settings by homeViewModel.settings.collectAsStateWithLifecycle()
    val projects by homeViewModel.projects.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination

    val activeProjectId: String? = when {
        destination?.hasRoute<ProjectStoryRoute>() == true -> backStackEntry?.toRoute<ProjectStoryRoute>()?.projectId
        destination?.hasRoute<ProjectStoryboardRoute>() == true -> backStackEntry?.toRoute<ProjectStoryboardRoute>()?.projectId
        destination?.hasRoute<ProjectCastRoute>() == true -> backStackEntry?.toRoute<ProjectCastRoute>()?.projectId
        destination?.hasRoute<ProjectTimelineRoute>() == true -> backStackEntry?.toRoute<ProjectTimelineRoute>()?.projectId
        destination?.hasRoute<ProjectMediaRoute>() == true -> backStackEntry?.toRoute<ProjectMediaRoute>()?.projectId
        destination?.hasRoute<ProjectExportRoute>() == true -> backStackEntry?.toRoute<ProjectExportRoute>()?.projectId
        destination?.hasRoute<FrameEditorRoute>() == true -> backStackEntry?.toRoute<FrameEditorRoute>()?.projectId
        destination?.hasRoute<ProjectWalkthroughRoute>() == true -> backStackEntry?.toRoute<ProjectWalkthroughRoute>()?.projectId
        else -> null
    }
    val activeProjectTitle = projects.firstOrNull { it.id == activeProjectId }?.title ?: "StoryForge"
    val inSettings = destination?.hasRoute<SettingsRoute>() == true
    val inFrameEditor = destination?.hasRoute<FrameEditorRoute>() == true
    val inWalkthrough = destination?.hasRoute<ProjectWalkthroughRoute>() == true

    val workspaceTabs = listOf(
        WorkspaceTab(
            label = "Story",
            icon = Icons.Default.EditNote,
            isSelected = { it?.hasRoute<ProjectStoryRoute>() == true },
            navigate = { nav, pid -> nav.navigate(ProjectStoryRoute(pid)) { launchSingleTop = true } }
        ),
        WorkspaceTab(
            label = "Board",
            icon = Icons.Default.GridView,
            isSelected = { it?.hasRoute<ProjectStoryboardRoute>() == true || it?.hasRoute<FrameEditorRoute>() == true },
            navigate = { nav, pid -> nav.navigate(ProjectStoryboardRoute(pid)) { launchSingleTop = true } }
        ),
        WorkspaceTab(
            label = "Cast",
            icon = Icons.Default.Group,
            isSelected = { it?.hasRoute<ProjectCastRoute>() == true },
            navigate = { nav, pid -> nav.navigate(ProjectCastRoute(pid)) { launchSingleTop = true } }
        ),
        WorkspaceTab(
            label = "Timeline",
            icon = Icons.Default.Movie,
            isSelected = { it?.hasRoute<ProjectTimelineRoute>() == true },
            navigate = { nav, pid -> nav.navigate(ProjectTimelineRoute(pid)) { launchSingleTop = true } }
        ),
        WorkspaceTab(
            label = "Export",
            icon = Icons.Default.IosShare,
            isSelected = { it?.hasRoute<ProjectExportRoute>() == true },
            navigate = { nav, pid -> nav.navigate(ProjectExportRoute(pid)) { launchSingleTop = true } }
        )
    )

    StoryForgeTheme(darkTheme = settings.darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 840.dp && activeProjectId != null

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    if (activeProjectId != null || inSettings) {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            navigationIcon = {
                                IconButton(
                                    onClick = {
                                        if (inFrameEditor || inSettings || destination?.hasRoute<ProjectMediaRoute>() == true) {
                                            navController.popBackStack()
                                        } else {
                                            navController.popBackStack(HomeRoute, inclusive = false)
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("top_back_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                }
                            },
                            title = {
                                Text(
                                    text = if (inSettings) "Providers & Settings"
                                    else if (inFrameEditor) "Shot & Media Studio"
                                    else if (inWalkthrough) "Live Walkthrough • $activeProjectTitle"
                                    else if (destination?.hasRoute<ProjectMediaRoute>() == true) "Media Library"
                                    else activeProjectTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            actions = {
                                if (activeProjectId != null) {
                                    if (!inWalkthrough) {
                                        IconButton(
                                            onClick = {
                                                navController.navigate(ProjectWalkthroughRoute(activeProjectId)) {
                                                    launchSingleTop = true
                                                }
                                            },
                                            modifier = Modifier.size(48.dp).testTag("open_walkthrough_button")
                                        ) {
                                            Icon(Icons.Default.AutoAwesome, contentDescription = "Live Walkthrough")
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            navController.navigate(ProjectMediaRoute(activeProjectId)) {
                                                launchSingleTop = true
                                            }
                                        },
                                        modifier = Modifier.size(48.dp).testTag("open_media_library_button")
                                    ) {
                                        Icon(Icons.Default.PermMedia, contentDescription = "Media Library")
                                    }
                                    IconButton(
                                        onClick = {
                                            navController.navigate(SettingsRoute) {
                                                launchSingleTop = true
                                            }
                                        },
                                        modifier = Modifier.size(48.dp).testTag("open_settings_button")
                                    ) {
                                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                                    }
                                }
                            }
                        )
                    }
                },
                bottomBar = {
                    if (activeProjectId != null && !useRail) {
                        NavigationBar {
                            workspaceTabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = tab.isSelected(destination),
                                    onClick = { tab.navigate(navController, activeProjectId) },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_tab_${tab.label.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail && activeProjectId != null) {
                        NavigationRail {
                            workspaceTabs.forEach { tab ->
                                NavigationRailItem(
                                    selected = tab.isSelected(destination),
                                    onClick = { tab.navigate(navController, activeProjectId) },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) }
                                )
                            }
                            NavigationRailItem(
                                selected = destination?.hasRoute<ProjectMediaRoute>() == true,
                                onClick = {
                                    navController.navigate(ProjectMediaRoute(activeProjectId)) {
                                        launchSingleTop = true
                                    }
                                },
                                icon = { Icon(Icons.Default.PermMedia, contentDescription = "Media") },
                                label = { Text("Media") }
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = HomeRoute
                        ) {
                            composable<HomeRoute> {
                                HomeScreen(
                                    viewModel = homeViewModel,
                                    onOpenProject = { pid ->
                                        navController.navigate(ProjectStoryRoute(pid))
                                    },
                                    onOpenProvidersSettings = {
                                        navController.navigate(SettingsRoute)
                                    },
                                    onStartLiveWalkthrough = {
                                        homeViewModel.startWalkthroughProject { pid ->
                                            navController.navigate(ProjectWalkthroughRoute(pid))
                                        }
                                    },
                                    onOpenWalkthrough = { pid ->
                                        navController.navigate(ProjectWalkthroughRoute(pid))
                                    }
                                )
                            }
                            composable<SettingsRoute> {
                                ProvidersAndSettingsScreen(
                                    homeViewModel = homeViewModel,
                                    onSignedOut = onSignedOut
                                )
                            }
                            composable<ProjectWalkthroughRoute> { entry ->
                                val route = entry.toRoute<ProjectWalkthroughRoute>()
                                val studioVm: StudioViewModel = viewModel(
                                    key = "${currentUserId}_${route.projectId}",
                                    factory = StudioViewModel.provideFactory(context, route.projectId)
                                )
                                LiveWalkthroughScreen(
                                    viewModel = studioVm,
                                    onOpenStudioStage = { stage ->
                                        val target: Any = when (stage) {
                                            WalkthroughStage.CONCEPT,
                                            WalkthroughStage.STORY_EXPANSION -> ProjectStoryRoute(route.projectId)
                                            WalkthroughStage.STORYBOARD_BREAKDOWN,
                                            WalkthroughStage.FRAME_PHOTOGRAPHY -> ProjectStoryboardRoute(route.projectId)
                                            WalkthroughStage.CAST_AND_WORLD_REFS -> ProjectCastRoute(route.projectId)
                                            WalkthroughStage.AUDIO_AND_MOTION,
                                            WalkthroughStage.TIMELINE_COMPILATION -> ProjectTimelineRoute(route.projectId)
                                            WalkthroughStage.FINAL_EXPORT -> ProjectExportRoute(route.projectId)
                                        }
                                        navController.navigate(target) { launchSingleTop = true }
                                    }
                                )
                            }
                            composable<ProjectStoryRoute> { entry ->
                                val route = entry.toRoute<ProjectStoryRoute>()
                                val studioVm: StudioViewModel = viewModel(
                                    key = "${currentUserId}_${route.projectId}",
                                    factory = StudioViewModel.provideFactory(context, route.projectId)
                                )
                                StoryEditorScreen(
                                    viewModel = studioVm,
                                    onStoryboardReady = {
                                        navController.navigate(ProjectStoryboardRoute(route.projectId)) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenWalkthrough = {
                                        navController.navigate(ProjectWalkthroughRoute(route.projectId)) {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }
                            composable<ProjectStoryboardRoute> { entry ->
                                val route = entry.toRoute<ProjectStoryboardRoute>()
                                val studioVm: StudioViewModel = viewModel(
                                    key = "${currentUserId}_${route.projectId}",
                                    factory = StudioViewModel.provideFactory(context, route.projectId)
                                )
                                StoryboardStudioScreen(
                                    viewModel = studioVm,
                                    onEditFrame = { fid ->
                                        navController.navigate(FrameEditorRoute(route.projectId, fid))
                                    },
                                    onGoToStoryEditor = {
                                        navController.navigate(ProjectStoryRoute(route.projectId)) {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }
                            composable<FrameEditorRoute> { entry ->
                                val route = entry.toRoute<FrameEditorRoute>()
                                val studioVm: StudioViewModel = viewModel(
                                    key = "${currentUserId}_${route.projectId}",
                                    factory = StudioViewModel.provideFactory(context, route.projectId)
                                )
                                SceneFrameEditorScreen(
                                    frameId = route.frameId,
                                    viewModel = studioVm
                                )
                            }
                            composable<ProjectCastRoute> { entry ->
                                val route = entry.toRoute<ProjectCastRoute>()
                                val studioVm: StudioViewModel = viewModel(
                                    key = "${currentUserId}_${route.projectId}",
                                    factory = StudioViewModel.provideFactory(context, route.projectId)
                                )
                                CastAndWorldScreen(viewModel = studioVm)
                            }
                            composable<ProjectTimelineRoute> { entry ->
                                val route = entry.toRoute<ProjectTimelineRoute>()
                                val studioVm: StudioViewModel = viewModel(
                                    key = "${currentUserId}_${route.projectId}",
                                    factory = StudioViewModel.provideFactory(context, route.projectId)
                                )
                                TimelineScreen(viewModel = studioVm)
                            }
                            composable<ProjectMediaRoute> { entry ->
                                val route = entry.toRoute<ProjectMediaRoute>()
                                val studioVm: StudioViewModel = viewModel(
                                    key = "${currentUserId}_${route.projectId}",
                                    factory = StudioViewModel.provideFactory(context, route.projectId)
                                )
                                MediaLibraryScreen(viewModel = studioVm)
                            }
                            composable<ProjectExportRoute> { entry ->
                                val route = entry.toRoute<ProjectExportRoute>()
                                val studioVm: StudioViewModel = viewModel(
                                    key = "${currentUserId}_${route.projectId}",
                                    factory = StudioViewModel.provideFactory(context, route.projectId)
                                )
                                ExportCenterScreen(viewModel = studioVm)
                            }
                        }
                    }
                }
            }
        }
    }
}
