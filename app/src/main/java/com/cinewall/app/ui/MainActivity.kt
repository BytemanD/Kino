package com.cinewall.app.ui

import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.MaterialTheme
import com.cinewall.app.config.ConfigLoader
import com.cinewall.app.ui.components.CineWallMark
import com.cinewall.app.ui.navigation.CineWallNavHost
import com.cinewall.app.ui.navigation.LoadingPage
import com.cinewall.app.ui.screen.WelcomeScreen
import com.cinewall.app.ui.theme.LocalThemePalette
import com.cinewall.app.ui.theme.ThemeMode
import com.cinewall.app.ui.theme.ThemePalette
import com.cinewall.app.ui.theme.getSizedTypography
import com.cinewall.app.ui.theme.rememberThemeColorScheme
import com.cinewall.app.ui.viewmodels.AppViewModel
import com.cinewall.app.utils.StoragePermissions
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        var isThemeReady = false

        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { !isThemeReady }

        setContent {
            RequestMediaPermissionsIfNeeded()

            // 应用级 ViewModel：经 viewModel() 获取，跨 Activity 重建存活
            val appViewModel: AppViewModel = viewModel()

            val themeMode by appViewModel.themeMode.collectAsStateWithLifecycle()
            val themePalette by appViewModel.themePalette.collectAsStateWithLifecycle()
            val textSizeAlias by appViewModel.textSize.collectAsStateWithLifecycle()
            val textSize = ConfigLoader.CONF.ui.textSizes[textSizeAlias] ?: 1.0f
            val completeOnboarding by appViewModel.completeOnboarding.collectAsStateWithLifecycle(null)
            Log.i("MainActivity", "xxx ${completeOnboarding}")

            if (themeMode != null && themePalette != null && completeOnboarding != null) {
                val mode = ThemeMode.entries.getOrElse(themeMode!!) { ThemeMode.DARK }
                val darkMode =
                    when (mode) {
                        ThemeMode.LIGHT -> false
                        ThemeMode.DARK -> true
                        ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    }
                val palette = ThemePalette.fromId(themePalette)

                CompositionLocalProvider(LocalThemePalette provides palette) {
                    MaterialTheme(
                        colorScheme = rememberThemeColorScheme(palette, darkMode),
                        typography = getSizedTypography(textSize),
                    ) {
                        val backgroundColor = MaterialTheme.colorScheme.background

                        SideEffect {
                            isThemeReady = true
                        }
                        // 系统栏（含平板底部的手势条区域）跟随应用主题背景色，
                        // 避免浅色模式下底部出现一条突兀的白色操作栏。
                        SideEffect {
                            val window = this@MainActivity.window
                            applySystemBarColors(window, backgroundColor.toArgb(), darkMode)
                        }
                        // 首次进入主页后按设置执行「启动后自动扫描 / 自动刮削」
                        LaunchedEffect(completeOnboarding) {
                            if (completeOnboarding == true) appViewModel.autoStartIfNeeded()
                        }
                        Application(appViewModel)
                    }
                }
            } else {
                // 主题/配置仍在读取：显示 LOGO，避免启动时长时间黑屏
                Box(
                    Modifier.fillMaxSize().background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    CineWallMark(size = 160.dp, bgColor = Color.Black)
                }
            }
        }
    }
}

/**
 * 让状态栏 / 导航栏（平板底部手势条区域）使用应用主题背景色，
 * 并根据深浅主题切换系统栏图标颜色。
 */
@Suppress("DEPRECATION")
private fun applySystemBarColors(
    window: Window,
    color: Int,
    darkTheme: Boolean,
) {
    window.statusBarColor = color
    window.navigationBarColor = color
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        // 关闭系统自动加的对比度蒙层，否则浅色背景上会多出一条灰/白底
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
    }
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = !darkTheme
        isAppearanceLightNavigationBars = !darkTheme
    }
}

/** 首次启动申请读取媒体文件权限；所有文件访问在设置页引导用户跳转系统设置 */
@Composable
private fun RequestMediaPermissionsIfNeeded() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { /* 结果会在设置页状态中刷新 */ }

    val needed = remember { !StoragePermissions.hasMediaPermissions(context) }
    LaunchedEffect(needed) {
        if (needed) launcher.launch(StoragePermissions.mediaPermissions())
    }
}

@Composable
fun Application(appViewModel: AppViewModel) {
    val completeOnboarding by appViewModel.completeOnboarding.collectAsStateWithLifecycle(null)

    if (completeOnboarding == null) {
        LoadingPage()
        return
    }
    if (completeOnboarding != true) {
        WelcomeScreen(appViewModel.configRepository)
        return
    }

    val mediaReady by appViewModel.mediaReady.collectAsStateWithLifecycle()
//    if (!mediaReady) {
//        LoadingPage()
//        return
//    }
    CineWallNavHost(appViewModel)
}
