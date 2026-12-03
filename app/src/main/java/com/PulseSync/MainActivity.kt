package com.PulseSync

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.PulseSync.ui.screens.LiveStudioScreen
import com.PulseSync.ui.screens.SessionInspectorScreen
import com.PulseSync.ui.screens.SessionsHistoryScreen
import com.PulseSync.ui.theme.ObsidianCanvas
import com.PulseSync.ui.theme.PulseSyncTheme
import com.PulseSync.ui.theme.StudioSurface
import com.PulseSync.ui.viewmodel.LiveSessionViewModel
import com.PulseSync.ui.viewmodel.SessionsViewModel

object PulseSyncRoutes {
    const val STUDIO = "studio"
    const val SESSIONS = "sessions"
    const val SESSION_DETAIL = "session_detail/{sessionId}"
    fun sessionDetail(sessionId: Long) = "session_detail/$sessionId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            PulseSyncTheme {
                PulseSyncAppShell()
            }
        }
    }
}

@Composable
fun PulseSyncAppShell() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val liveViewModel: LiveSessionViewModel = viewModel()
    val sessionsViewModel: SessionsViewModel = viewModel()

    val liveState by liveViewModel.uiState.collectAsStateWithLifecycle()
    val sessions by sessionsViewModel.sessions.collectAsStateWithLifecycle()
    val searchQuery by sessionsViewModel.searchQuery.collectAsStateWithLifecycle()
    val detailState by sessionsViewModel.detailState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(liveState.statusMessage) {
        val msg = liveState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        liveViewModel.consumeStatusMessage()
    }

    val isTopLevelRoute = currentRoute == PulseSyncRoutes.STUDIO || currentRoute == PulseSyncRoutes.SESSIONS

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            containerColor = ObsidianCanvas,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (isTopLevelRoute && !useRail) {
                    NavigationBar(containerColor = StudioSurface) {
                        NavigationBarItem(
                            selected = currentRoute == PulseSyncRoutes.STUDIO,
                            onClick = {
                                navController.navigate(PulseSyncRoutes.STUDIO) {
                                    launchSingleTop = true
                                    popUpTo(PulseSyncRoutes.STUDIO) { saveState = true }
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == PulseSyncRoutes.STUDIO) {
                                        Icons.Rounded.GraphicEq
                                    } else {
                                        Icons.Outlined.GraphicEq
                                    },
                                    contentDescription = stringResource(R.string.nav_studio)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_studio)) },
                            modifier = Modifier.testTag("nav_studio_tab")
                        )
                        NavigationBarItem(
                            selected = currentRoute == PulseSyncRoutes.SESSIONS,
                            onClick = {
                                navController.navigate(PulseSyncRoutes.SESSIONS) {
                                    launchSingleTop = true
                                    popUpTo(PulseSyncRoutes.STUDIO) { saveState = true }
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == PulseSyncRoutes.SESSIONS) {
                                        Icons.Rounded.FolderOpen
                                    } else {
                                        Icons.Outlined.FolderOpen
                                    },
                                    contentDescription = stringResource(R.string.nav_sessions)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_sessions)) },
                            modifier = Modifier.testTag("nav_sessions_tab")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevelRoute && useRail) {
                    NavigationRail(containerColor = StudioSurface) {
                        NavigationRailItem(
                            selected = currentRoute == PulseSyncRoutes.STUDIO,
                            onClick = {
                                navController.navigate(PulseSyncRoutes.STUDIO) {
                                    launchSingleTop = true
                                    popUpTo(PulseSyncRoutes.STUDIO) { saveState = true }
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = stringResource(R.string.nav_studio))
                            },
                            label = { Text(stringResource(R.string.nav_studio)) },
                            modifier = Modifier.testTag("rail_studio_tab")
                        )
                        NavigationRailItem(
                            selected = currentRoute == PulseSyncRoutes.SESSIONS,
                            onClick = {
                                navController.navigate(PulseSyncRoutes.SESSIONS) {
                                    launchSingleTop = true
                                    popUpTo(PulseSyncRoutes.STUDIO) { saveState = true }
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = stringResource(R.string.nav_sessions))
                            },
                            label = { Text(stringResource(R.string.nav_sessions)) },
                            modifier = Modifier.testTag("rail_sessions_tab")
                        )
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = PulseSyncRoutes.STUDIO,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(PulseSyncRoutes.STUDIO) {
                        LiveStudioScreen(
                            uiState = liveState,
                            quickLaunchApps = liveViewModel.quickLaunchApps,
                            viewModel = liveViewModel,
                            onNavigateToSession = { sessionId ->
                                navController.navigate(PulseSyncRoutes.sessionDetail(sessionId))
                            }
                        )
                    }
                    composable(PulseSyncRoutes.SESSIONS) {
                        SessionsHistoryScreen(
                            sessions = sessions,
                            searchQuery = searchQuery,
                            onSearchQueryChange = sessionsViewModel::updateSearchQuery,
                            onOpenSession = { sessionId ->
                                navController.navigate(PulseSyncRoutes.sessionDetail(sessionId))
                            },
                            onDeleteSession = sessionsViewModel::deleteSession
                        )
                    }
                    composable(
                        route = PulseSyncRoutes.SESSION_DETAIL,
                        arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
                    ) { backStack ->
                        val sessionId = backStack.arguments?.getLong("sessionId") ?: 0L
                        SessionInspectorScreen(
                            sessionId = sessionId,
                            detailState = detailState,
                            viewModel = sessionsViewModel,
                            onBack = {
                                sessionsViewModel.clearSelectedSession()
                                navController.popBackStack()
                            }
                        )
                    }
                }
            }
        }
    }
}
