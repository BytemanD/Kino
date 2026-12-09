package com.byteman.kino.ui.navigation

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.byteman.kino.model.GlobalSnackBar
import com.byteman.kino.playback.EchoHubPlaybackSource
import com.byteman.kino.ui.player.PlayerScreen
import com.byteman.kino.ui.screen.DetailScreen
import com.byteman.kino.ui.screen.EchoHubDetailScreen
import com.byteman.kino.ui.screen.EchoHubScreen
import com.byteman.kino.ui.screen.HomeScreen
import com.byteman.kino.ui.screen.LibraryScreen
import com.byteman.kino.ui.screen.SettingsScreen
import com.byteman.kino.ui.theme.CineWallTheme
import com.byteman.kino.ui.viewmodels.AppViewModel
import com.byteman.kino.ui.viewmodels.ConfigViewModel
import com.byteman.kino.ui.viewmodels.activityViewModel

@Composable
fun CineWallNavHost(appViewModel: AppViewModel) {
    val navController = rememberNavController()
    val hostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var lastExitPressAt by remember { mutableLongStateOf(0L) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // 配置 ViewModel 用 Activity 作用域：设置页里的重新刮削等长任务不会因离开页面而中断
    val configViewModel: ConfigViewModel = activityViewModel(factory = ConfigViewModel.factory(appViewModel))
    val echohubEnabled by configViewModel.echohubEnabled.collectAsState()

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
        topBar = { TvTopNavigationBar(navController = navController, onlineEnabled = echohubEnabled) },
        // 播放页要铺满整块屏幕，不能给系统栏留白；其它页面沿用默认安全区域
        contentWindowInsets =
            if (currentRoute == Routes.PLAYER || currentRoute == Routes.ECHOHUB_PLAYER) {
                WindowInsets(0, 0, 0, 0)
            } else {
                ScaffoldDefaults.contentWindowInsets
            },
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
                        appViewModel = appViewModel,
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
                        appViewModel = appViewModel,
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
                        appViewModel = appViewModel,
                        viewModel = configViewModel,
                    )
                }
                composable(Routes.DETAIL) { entry ->
                    DetailScreen(
                        mediaId = entry.arguments?.getString("mediaId").orEmpty(),
                        repository = appViewModel.mediaRepository,
                        onPlay = { item -> navController.navigate(Routes.player(item.id)) },
                        onNavigateBack = { navController.popBackStack() },
                    )
                }
                composable(Routes.ECHOHUB) {
                    EchoHubScreen(
                        appViewModel = appViewModel,
                        onOpenDetail = { movieId -> navController.navigate(Routes.echoHubDetail(movieId)) },
                        onPlay = { movieId, sourceIndex, episodeIndex ->
                            navController.navigate(Routes.echoHubPlayer(movieId, sourceIndex, episodeIndex))
                        },
                    )
                }
                composable(
                    route = Routes.ECHOHUB_DETAIL,
                    arguments = listOf(navArgument("movieId") { type = NavType.StringType }),
                ) { entry ->
                    EchoHubDetailScreen(
                        movieId = entry.arguments?.getString("movieId").orEmpty(),
                        appViewModel = appViewModel,
                        onPlay = { movieId, sourceIndex, episodeIndex ->
                            navController.navigate(Routes.echoHubPlayer(movieId, sourceIndex, episodeIndex))
                        },
                        onNavigateBack = { navController.popBackStack() },
                    )
                }
                composable(
                    route = Routes.ECHOHUB_PLAYER,
                    arguments =
                        listOf(
                            navArgument("movieId") { type = NavType.StringType },
                            navArgument("sourceIndex") { type = NavType.IntType },
                            navArgument("episodeIndex") { type = NavType.IntType },
                        ),
                ) { entry ->
                    val movieId = entry.arguments?.getString("movieId").orEmpty()
                    val sourceIndex = entry.arguments?.getInt("sourceIndex") ?: 0
                    val episodeIndex = entry.arguments?.getInt("episodeIndex") ?: 0
                    val source =
                        remember(movieId, sourceIndex, episodeIndex) {
                            EchoHubPlaybackSource(
                                repository = appViewModel.echoHubRepository,
                                historyStore = appViewModel.echoHubHistory,
                                movieId = movieId,
                                sourceIndex = sourceIndex,
                                episodeIndex = episodeIndex,
                            )
                        }
                    CineWallTheme(configViewModel, darkMode = true) {
                        PlayerScreen(
                            mediaId = source.initialMediaId,
                            appViewModel = appViewModel,
                            playbackSource = source,
                            onNavigateBack = { navController.popBackStack() },
                        )
                    }
                }
                composable(
                    route = Routes.PLAYER,
                    arguments = listOf(navArgument("mediaId") { type = NavType.StringType }),
                ) { entry ->
                    // 播放器固定深色，避免明亮主题在视频周围产生白边
                    CineWallTheme(configViewModel, darkMode = true) {
                        PlayerScreen(
                            mediaId = entry.arguments?.getString("mediaId").orEmpty(),
                            appViewModel = appViewModel,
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
