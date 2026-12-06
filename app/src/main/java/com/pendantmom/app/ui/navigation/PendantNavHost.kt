package com.pendantmom.app.ui.navigation

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.AppBarDefaults
import androidx.compose.material.BottomNavigation
import androidx.compose.material.BottomNavigationDefaults
import androidx.compose.material.BottomNavigationItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Scaffold
import androidx.compose.material.ScaffoldDefaults
import androidx.compose.material.Text
import androidx.compose.material.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pendantmom.app.PendantMomApplication
import com.pendantmom.app.data.preferences.ThemeMode
import com.pendantmom.app.ui.components.EvaLogo
import com.pendantmom.app.ui.screens.DeviceSettingsScreen
import com.pendantmom.app.ui.screens.HomeScreen
import com.pendantmom.app.ui.screens.MeetingDetailScreen
import com.pendantmom.app.ui.screens.MeetingsScreen
import com.pendantmom.app.ui.screens.RemindersScreen
import com.pendantmom.app.ui.screens.SettingsScreen
import com.pendantmom.app.ui.theme.EvaTheme
import com.pendantmom.app.ui.theme.PendantMoMTheme
import com.pendantmom.app.ui.viewmodel.MainViewModel
import com.pendantmom.app.ui.viewmodel.MeetingDetailViewModel

sealed class PendantTab(val route: String, val label: String, val icon: ImageVector) {
    data object Home : PendantTab("home", "Home", Icons.Default.Home)
    data object Meetings : PendantTab("meetings", "Meetings", Icons.Default.ListAlt)
    data object Reminders : PendantTab("reminders", "Reminders", Icons.Default.CheckCircle)
    data object Device : PendantTab("device", "Device", Icons.Default.Bluetooth)
}

private val BottomTabs = listOf(
    PendantTab.Home,
    PendantTab.Meetings,
    PendantTab.Reminders,
    PendantTab.Device
)

@Composable
fun PendantNavHost(app: PendantMomApplication) {
    val navController = rememberNavController()
    val mainViewModel: MainViewModel = viewModel(factory = MainViewModel.Factory(app))
    val settings by mainViewModel.settings.collectAsState()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val showBottomBar = BottomTabs.any { it.route == currentRoute }
    val systemIsDark = isSystemInDarkTheme()
    val useDarkTheme = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemIsDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    PendantMoMTheme(darkTheme = useDarkTheme) {
        Scaffold(
            backgroundColor = EvaTheme.colors.mainBackground,
            contentWindowInsets = if (showBottomBar) {
                ScaffoldDefaults.contentWindowInsets
            } else {
                WindowInsets(0.dp)
            },
            topBar = {
                if (showBottomBar) {
                    TopAppBar(
                        windowInsets = AppBarDefaults.topAppBarWindowInsets,
                        backgroundColor = EvaTheme.colors.cardSurface,
                        contentColor = EvaTheme.colors.primaryInk,
                        elevation = 1.dp,
                        title = { EvaLogo(iconSize = 28.dp) },
                        actions = {
                            IconButton(
                                onClick = {
                                    navController.navigate("settings") {
                                        launchSingleTop = true
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Open Settings",
                                    tint = EvaTheme.colors.primaryInk
                                )
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (showBottomBar) {
                    BottomNavigation(
                        windowInsets = BottomNavigationDefaults.windowInsets,
                        backgroundColor = EvaTheme.colors.cardSurface,
                        contentColor = EvaTheme.colors.primaryInk,
                        elevation = 4.dp
                    ) {
                        BottomTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            BottomNavigationItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(PendantTab.Home.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        tint = if (selected) EvaTheme.colors.primaryInk else EvaTheme.colors.secondaryText
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) EvaTheme.colors.primaryInk else EvaTheme.colors.secondaryText
                                    )
                                },
                                selectedContentColor = EvaTheme.colors.primaryInk,
                                unselectedContentColor = EvaTheme.colors.secondaryText
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = PendantTab.Home.route,
                modifier = Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                composable(PendantTab.Home.route) {
                    HomeScreen(
                        viewModel = mainViewModel,
                        onOpenMeeting = { id -> navController.navigate("meeting/$id?tab=0") },
                        onOpenMeetingTasks = { meetingId ->
                            navController.navigate("meeting/$meetingId?tab=1")
                        },
                        onNavigateToMeetings = { navController.navigate(PendantTab.Meetings.route) },
                        onNavigateToReminders = { navController.navigate(PendantTab.Reminders.route) }
                    )
                }
                composable(PendantTab.Meetings.route) {
                    MeetingsScreen(
                        viewModel = mainViewModel,
                        onOpenMeeting = { id -> navController.navigate("meeting/$id?tab=0") },
                        onOpenMeetingTasks = { id -> navController.navigate("meeting/$id?tab=1") }
                    )
                }
                composable(PendantTab.Reminders.route) {
                    RemindersScreen(
                        viewModel = mainViewModel,
                        onOpenMeeting = { id -> navController.navigate("meeting/$id?tab=0") }
                    )
                }
                composable(PendantTab.Device.route) {
                    DeviceSettingsScreen(viewModel = mainViewModel)
                }
                composable("settings") {
                    SettingsScreen(
                        viewModel = mainViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(
                    route = "meeting/{meetingId}?tab={tabIndex}",
                    arguments = listOf(
                        navArgument("meetingId") { type = NavType.LongType },
                        navArgument("tabIndex") {
                            type = NavType.IntType
                            defaultValue = 0
                        }
                    )
                ) { entry ->
                    val meetingId = entry.arguments?.getLong("meetingId") ?: 1L
                    val tabIndex = entry.arguments?.getInt("tabIndex") ?: 0
                    val detailViewModel: MeetingDetailViewModel = viewModel(
                        factory = MeetingDetailViewModel.Factory(meetingId, app)
                    )
                    MeetingDetailScreen(
                        viewModel = detailViewModel,
                        initialTabIndex = tabIndex,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
