package com.byteman.kino.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.FilterChipDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.byteman.kino.ui.components.CineWallLogo
import com.byteman.kino.ui.components.tvTouchClick

object Routes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val LIBRARY = "library/{kind}"
    const val DETAIL = "detail/{mediaId}"
    const val PLAYER = "player/{mediaId}"
    const val ECHOHUB = "echohub"
    const val ECHOHUB_DETAIL = "echohub/detail/{movieId}"
    const val ECHOHUB_PLAYER = "echohub/player/{movieId}/{sourceIndex}/{episodeIndex}"

    fun library(kind: String) = "library/$kind"

    fun detail(mediaId: String) = "detail/$mediaId"

    fun player(mediaId: String) = "player/$mediaId"

    fun echoHubDetail(movieId: String) = "echohub/detail/$movieId"

    fun echoHubPlayer(
        movieId: String,
        sourceIndex: Int,
        episodeIndex: Int,
    ) = "echohub/player/$movieId/$sourceIndex/$episodeIndex"
}

// 1. 定义菜单数据模型
data class TopMenuItem(
    val route: String,
    var icon: ImageVector,
    var selectedIcon: ImageVector? = null,
    val label: String? = null,
)

val menuItems =
    listOf(
        TopMenuItem(Routes.HOME, Icons.Outlined.Home, selectedIcon = Icons.Filled.Home, label = "首页"),
        TopMenuItem(
            Routes.LIBRARY,
            Icons.Outlined.VideoLibrary,
            selectedIcon = Icons.Filled.VideoLibrary,
            label = "媒体库",
        ),
        TopMenuItem(Routes.ECHOHUB, Icons.Outlined.Tv, selectedIcon = Icons.Filled.LiveTv, label = "在线"),
        TopMenuItem(Routes.SETTINGS, Icons.Outlined.Settings, selectedIcon = Icons.Filled.Settings),
    )

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvTopNavigationBar(
    navController: NavController,
    onlineEnabled: Boolean = true,
) {
    // 监听当前路由，用于高亮选中的菜单
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    if (currentBackStackEntry?.destination?.route == Routes.PLAYER ||
        currentBackStackEntry?.destination?.route == Routes.ECHOHUB_PLAYER
    ) {
        return
    }
    val visibleMenuItems =
        if (onlineEnabled) menuItems else menuItems.filterNot { it.route == Routes.ECHOHUB }
    // 使用 Surface 包裹 TopAppBar，设置背景色
    Surface(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(top = 40.dp, bottom = 16.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CineWallLogo(
                Modifier.padding(start = 16.dp),
                markSize = 46.dp,
                markColor = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(24.dp))
            visibleMenuItems.forEach { item ->
                val isSelected = currentRoute == item.route
                if (item.route == Routes.SETTINGS) {
                    Spacer(Modifier.weight(1f))
                }

                fun navigate() {
                    if (currentRoute != item.route) {
                        navController.navigate(item.route) {
                            popUpTo(navController.graph.startDestinationId) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
                FilterChip(
                    selected = currentRoute == item.route,
                    onClick = { navigate() },
                    modifier = Modifier.tvTouchClick { navigate() },
                    colors =
                        FilterChipDefaults.colors(
//                        containerColor = primary.copy(alpha = 0.7f),
                            contentColor = secondary,
                            selectedContainerColor = primary,
                            selectedContentColor = secondary,
//                        focusedContainerColor = primary,
                            focusedContentColor = secondary,
                            focusedSelectedContainerColor = primary,
                            focusedSelectedContentColor = secondary,
                        ),
                    glow = FilterChipDefaults.glow(focusedGlow = Glow(MaterialTheme.colorScheme.secondary, 16.dp)),
                ) {
                    Icon(
                        imageVector = if (isSelected) item.selectedIcon ?: item.icon else item.icon,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                    )
                    if (item.label != null) {
                        Text(item.label, style = MaterialTheme.typography.titleLarge)
                    }
                }
                Spacer(Modifier.width(14.dp))
            }
        }
    }
}
