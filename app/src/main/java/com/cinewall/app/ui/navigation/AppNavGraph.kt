package com.cinewall.app.ui.navigation

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cinewall.app.model.GlobalSnackBar
import com.cinewall.app.repository.ConfigRepository
import com.cinewall.app.repository.MediaRepository
import com.cinewall.app.ui.player.PlayerScreen
import com.cinewall.app.ui.screen.DetailScreen
import com.cinewall.app.ui.screen.HomeScreen
import com.cinewall.app.ui.screen.LibraryScreen
import com.cinewall.app.ui.screen.SettingsScreen
import com.cinewall.app.ui.theme.CineWallTheme
import com.cinewall.app.ui.viewmodels.ConfigViewModel

@Composable
fun CineWallNavHost(
    mediaRepository: MediaRepository,
    configRepository: ConfigRepository,
    configViewModel: ConfigViewModel,
) {
    val navController = rememberNavController()
    val hostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var lastExitPressAt by remember { mutableLongStateOf(0L) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    if (currentRoute == Routes.HOME) {
        BackHandler {
            val now = System.currentTimeMillis()
            if (now - lastExitPressAt < 2000L) {
                (context as? Activity)?.finish()
            } else {
                lastExitPressAt = now
                android.widget.Toast
                    .makeText(context, "再按一次退出应用", android.widget.Toast.LENGTH_SHORT)
                    .show()
            }
        }
    }

    // 主页面
    Scaffold(
        modifier = Modifier.fillMaxWidth(),
        topBar = { TvTopNavigationBar(navController = navController) },
    ) { innerPadding ->
        Box(Modifier.padding(innerPadding).fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                // 1. 正向导航：新页面从右侧滑入
                enterTransition = {
                    slideInHorizontally(
                        initialOffsetX = { fullWidth -> fullWidth },
                        animationSpec = tween(durationMillis = 300),
                    )
                },
                // 2. 正向导航：旧页面向左侧滑出
                exitTransition = {
                    slideOutHorizontally(
                        targetOffsetX = { fullWidth -> -fullWidth },
                        animationSpec = tween(durationMillis = 300),
                    )
                },
                // 3. 反向导航（返回）：前一个页面从左侧滑入
                popEnterTransition = {
                    slideInHorizontally(
                        initialOffsetX = { fullWidth -> -fullWidth },
                        animationSpec = tween(durationMillis = 300),
                    )
                },
                // 4. 反向导航（返回）：当前页面向右侧滑出
                popExitTransition = {
                    slideOutHorizontally(
                        targetOffsetX = { fullWidth -> fullWidth },
                        animationSpec = tween(durationMillis = 300),
                    )
                },
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        repository = mediaRepository,
                        configRepository = configRepository,
                        onOpenDetail = { item -> navController.navigate(Routes.detail(item.id)) },
                        onPlay = { item -> navController.navigate(Routes.player(item.id)) },
                        onNavigateToSetting = {
                            navController.navigate(Routes.SETTINGS) {
                                popUpTo(Routes.HOME) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        onNavigateToLibrary = { kind ->
                            navController.navigate(Routes.library(kind)) {
                                popUpTo(Routes.HOME) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(Routes.LIBRARY) { entry ->
                    LibraryScreen(
                        repository = mediaRepository,
                        configRepository = configRepository,
                        initialKind = entry.arguments?.getString("kind") ?: "all",
                        onOpenDetail = { item -> navController.navigate(Routes.detail(item.id)) },
                        onNavigateToSetting = {
                            navController.navigate(Routes.SETTINGS) {
                                popUpTo(Routes.LIBRARY) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        repository = mediaRepository,
                        configRepository = configRepository,
                        viewModel = configViewModel,
                    )
                }
                composable(Routes.DETAIL) { entry ->
                    DetailScreen(
                        mediaId = entry.arguments?.getString("mediaId").orEmpty(),
                        repository = mediaRepository,
                        onPlay = { item -> navController.navigate(Routes.player(item.id)) },
                        onNavigateBack = { navController.popBackStack() },
                    )
                }
                composable(
                    route = Routes.PLAYER,
                    arguments = listOf(navArgument("mediaId") { type = NavType.StringType }),
                ) { entry ->

                    CineWallTheme(configViewModel, darkMode = true) {
                        PlayerScreen(
                            mediaId = entry.arguments?.getString("mediaId").orEmpty(),
                            repository = mediaRepository,
                            configRepository = configRepository,
                            onNavigateBack = { navController.popBackStack() },
                        )
                    }
                }
            }
            SnackbarHost(
                hostState = hostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // 全局唯一收集点：一条显示完/顶掉，自然串行
        LaunchedEffect(Unit) {
            GlobalSnackBar.requests.collect { req ->
                val result =
                    hostState.showSnackbar(
                        message = req.message,
                        actionLabel = req.actionLabel,
                    )
                if (result == SnackbarResult.ActionPerformed) {
                    req.onAction() // 点了"撤销"才执行
                }
            }
        }
    }
}
