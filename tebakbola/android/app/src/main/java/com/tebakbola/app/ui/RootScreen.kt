package com.tebakbola.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tebakbola.app.AppContainer
import com.tebakbola.app.ui.auth.AuthViewModel
import com.tebakbola.app.ui.auth.ProfileSetupScreen
import com.tebakbola.app.ui.auth.SignInScreen
import com.tebakbola.app.ui.components.CenteredLoading
import com.tebakbola.app.ui.components.CenteredMessage
import com.tebakbola.app.ui.home.HomeScreen
import com.tebakbola.app.ui.home.HomeViewModel
import com.tebakbola.app.ui.leaderboard.LeaderboardScreen
import com.tebakbola.app.ui.leaderboard.LeaderboardViewModel
import com.tebakbola.app.ui.profile.ProfileScreen
import com.tebakbola.app.ui.profile.ProfileViewModel
import com.tebakbola.app.ui.quiz.QuizListScreen
import com.tebakbola.app.ui.quiz.QuizListViewModel
import com.tebakbola.app.ui.quiz.QuizPlayScreen
import com.tebakbola.app.ui.quiz.QuizPlayViewModel
import com.tebakbola.app.ui.shop.ShopScreen
import com.tebakbola.app.ui.shop.ShopViewModel

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Beranda", Icons.Default.Home),
    QUIZ("quiz", "Kuis", Icons.Default.PlayArrow),
    LEADERBOARD("leaderboard", "Klasemen", Icons.Default.Star),
    SHOP("shop", "Toko", Icons.Default.ShoppingCart),
}

private const val PROFILE = "profile"
private const val PLAY = "play"

@Composable
fun RootScreen(container: AppContainer) {
    val viewModel = viewModel { RootViewModel(container.auth, container.game) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val current = state) {
        RootState.Loading -> CenteredLoading()
        is RootState.Failed -> CenteredMessage(current.error.message, onRetry = viewModel::refresh)
        RootState.SignedOut -> SignInScreen(viewModel { AuthViewModel(container.auth, container.game) })
        RootState.NeedsProfile ->
            ProfileSetupScreen(viewModel { AuthViewModel(container.auth, container.game) }, viewModel::refresh)
        is RootState.Ready -> MainNavigation(container, current.userId)
    }
}

@Composable
private fun MainNavigation(container: AppContainer, userId: String) {
    val nav = rememberNavController()
    val activity = checkNotNull(LocalActivity.current)
    val ads = remember(activity, userId) { container.ads.gate(activity, userId) }
    val snackbar = remember { SnackbarHostState() }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route

    val askNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(userId) {
        container.ads.start()
        container.syncFcmToken()
        if (Build.VERSION.SDK_INT >= 33) askNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    fun openTab(tab: Tab) = nav.navigate(tab.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (Tab.entries.any { it.route == route }) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = tab.route == route,
                            onClick = { openTab(tab) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, Tab.HOME.route, Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable(Tab.HOME.route) {
                HomeScreen(
                    viewModel { HomeViewModel(container.game, container.clock) }, ads, snackbar,
                    onProfile = { nav.navigate(PROFILE) { launchSingleTop = true } },
                    onPlayQuiz = { nav.navigate("$PLAY/$it") { launchSingleTop = true } },
                )
            }
            composable(Tab.QUIZ.route) {
                QuizListScreen(
                    viewModel { QuizListViewModel(container.game) }, ads, snackbar,
                    onPlay = { nav.navigate("$PLAY/$it") { launchSingleTop = true } },
                )
            }
            composable(Tab.LEADERBOARD.route) {
                LeaderboardScreen(viewModel { LeaderboardViewModel(container.game, container.clock) })
            }
            composable(Tab.SHOP.route) { ShopScreen(viewModel { ShopViewModel(container.game) }) }
            composable(PROFILE) {
                ProfileScreen(
                    viewModel { ProfileViewModel(container.auth, container.game) }, snackbar,
                    onBack = nav::popBackStack,
                )
            }
            composable("$PLAY/{quizId}") { entry ->
                val quizId = checkNotNull(entry.arguments?.getString("quizId"))
                QuizPlayScreen(
                    viewModel { QuizPlayViewModel(quizId, container.game, createSavedStateHandle()) },
                    ads, snackbar,
                    onClose = nav::popBackStack,
                )
            }
        }
    }
}
