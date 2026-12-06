package com.cinewall.app.ui.screen

import android.annotation.SuppressLint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.cinewall.app.config.ConfigLoader
import com.cinewall.app.model.TmdbLanguage
import com.cinewall.app.repository.ConfigRepository
import com.cinewall.app.repository.MediaRepository
import com.cinewall.app.ui.components.Alert
import com.cinewall.app.ui.components.AlertType
import com.cinewall.app.ui.components.ConfirmDialog
import com.cinewall.app.ui.components.DefaultBtn
import com.cinewall.app.ui.components.FolderPickerDialog
import com.cinewall.app.ui.components.SettingButtonRow
import com.cinewall.app.ui.components.SettingCardListRow
import com.cinewall.app.ui.components.SettingRadioGroupRow
import com.cinewall.app.ui.components.SettingSwitchRow
import com.cinewall.app.ui.components.tvTouchClick
import com.cinewall.app.ui.theme.LocalThemePalette
import com.cinewall.app.ui.theme.ThemePalette
import com.cinewall.app.ui.viewmodels.ConfigViewModel
import com.cinewall.app.utils.FriendlyPath
import com.cinewall.app.utils.StoragePermissions

@SuppressLint("ViewModelConstructorInComposable")
@Composable
fun SettingsScreen(
    repository: MediaRepository,
    configRepository: ConfigRepository,
    modifier: Modifier = Modifier,
    viewModel: ConfigViewModel = ConfigViewModel(configRepository, repository),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // —— 媒体库文件夹（数据状态，保留本地） ——
    var folders by remember { mutableStateOf(repository.loadScanFolders()) }

    // —— 权限状态（UI 状态，保留本地） ——
    var status by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var mediaGranted by remember { mutableStateOf(StoragePermissions.hasMediaPermissions(context)) }
    var allFilesGranted by remember { mutableStateOf(StoragePermissions.hasAllFilesAccess(context)) }

    // —— 文件夹选择/移除（UI 状态，保留本地） ——
    var showFolderPicker by remember { mutableStateOf(false) }
    var pendingRemoveFolder by remember { mutableStateOf<String?>(null) }
    var pendingClearFolders by remember { mutableStateOf(false) }

    // —— 配置值：从 ConfigRepository 的 DataStore 收集，随存储值自动更新 ——
    val themeMode by viewModel.themeMode.collectAsState()
    val themePalette by viewModel.themePalette.collectAsState()

    val autoScanAfterStarted by viewModel.autoScanAfterStarted.collectAsState()
    val autoScrapAfterScan by viewModel.autoScrapAfterScan.collectAsState()
    val autoScrollDelay by viewModel.autoScrollDelay.collectAsState()

    val tmdbLanguage by viewModel.tmdbLanguage.collectAsState()
    val playbackAutoNext by viewModel.playbackAutoNext.collectAsState()
    val playbackRememberSpeed by viewModel.playbackRememberSpeed.collectAsState()
    val playbackSpeed by viewModel.playbackSpeed.collectAsState()
    val playbackLongPressSpeed by viewModel.playbackLongPressSpeed.collectAsState()
    val playbackSeekStepSeconds by viewModel.playbackSeekStepSeconds.collectAsState()
    val playbackScaleMode by viewModel.playbackScaleMode.collectAsState()
    val playbackShowCurrentTime by viewModel.playbackShowCurrentTime.collectAsState()
    val playbackShowProgressInfo by viewModel.playbackShowProgressInfo.collectAsState()
    val autoSubtitle by viewModel.autoSubtitle.collectAsState(initial = configRepository.autoSubtitle.default)

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { result ->
            mediaGranted = result.values.all { it }
            allFilesGranted = StoragePermissions.hasAllFilesAccess(context)
            status = if (mediaGranted) "媒体文件读取权限已授予" else "未授予媒体文件读取权限"
        }

    // 从系统设置页返回后自动刷新权限状态，不需要用户手动重进设置页
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val newMedia = StoragePermissions.hasMediaPermissions(context)
        val newAllFiles = StoragePermissions.hasAllFilesAccess(context)
        if (newMedia != mediaGranted || newAllFiles != allFilesGranted) {
            mediaGranted = newMedia
            allFilesGranted = newAllFiles
            if (newAllFiles) status = "所有文件访问已授予"
        }
    }

    fun applyPalette(palette: String) {
        viewModel.updateThemePalette(palette)
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 56.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // —— 外观：主题模式 + 主题配色置于同一张卡片 ——
            SettingsCard(title = "主题", subtitle = "明暗 & 配色，立即生效") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingRadioGroupRow(
                        title = "模式",
                        subtitle = "明亮 / 夜间 / 跟随系统",
                        items = viewModel.themeModes,
                        selected = themeMode,
                        onSelect = { viewModel.updateThemeMode(it) },
                    )
                    val palettes = ThemePalette.entries.toList()
                    SettingCardListRow(
                        label = "配色",
                        subtitle = "内置 TV 配色",
                        items = palettes,
                        selected = palettes.indexOfFirst { it.id == themePalette },
                        onSelect = { v -> viewModel.updateThemePalette(palettes[v].id) },
                    ) { option, selected, onClick ->
                        Card(
                            onClick = onClick,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .tvTouchClick(onClick),
                            scale = CardDefaults.scale(focusedScale = 1.02f),
                            glow = CardDefaults.glow(focusedGlow = Glow(MaterialTheme.colorScheme.secondary, 16.dp)),
                        ) {
                            Row(Modifier.padding(16.dp)) {
                                Column {
                                    Text(
                                        option.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        option.hint,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Box(
                                    Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(option.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "当前使用",
                                            tint = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    SettingRadioGroupRow(
                        title = "字体大小",
                        subtitle = "设置应用字体大小",
                        items = viewModel.textSizes.keys.map { it to it },
                        selected = viewModel.textSize.collectAsState().value,
                        onSelect = { v -> viewModel.updateTextSize(v) },
                    )
                }
            }

            val posterScrollDelay =
                ConfigLoader.CONF.ui.posterScrollDelay.map {
                    "${it / 1000}秒" to it
                }
            SettingsCard(title = "应用", subtitle = "应用配置") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingRadioGroupRow(
                        title = "轮播间隔",
                        subtitle = "海报墙轮播间隔时间",
                        items = posterScrollDelay,
                        selected = autoScrollDelay,
                        onSelect = { v -> viewModel.updateAutoScrollDelay(v) },
                    )
                    SettingSwitchRow(
                        label = "启动后自动扫描",
                        subtitle = "打开应用检查所有媒体目录是否有新文件",
                        checked = autoScanAfterStarted,
                        onCheckedChange = { checked ->
                            viewModel.updateAutoScanAfterStarted(checked)
                        },
                    )
                    SettingSwitchRow(
                        label = "扫描后自动刮削",
                        subtitle = "发现新视频后自动获取海报和元数据",
                        checked = autoScrapAfterScan,
                        onCheckedChange = { checked ->
                            viewModel.updateAutoScrapAfterScan(checked)
                        },
                    )
                }
            }

            // —— 播放偏好 ——
            SettingsCard(title = "播放设置", subtitle = "字幕、连续播放与播放速度会立即用于下一次播放") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingSwitchRow(
                        label = "自动加载同名字幕",
                        subtitle = "播放视频时自动挂载同目录、同名字幕文件",
                        checked = autoSubtitle,
                        onCheckedChange = { checked ->
                            viewModel.updateAutoSubtitle(checked)
                        },
                    )
                    SettingSwitchRow(
                        label = "自动播放下一集",
                        subtitle = "剧集播完后自动切换到下一集",
                        checked = playbackAutoNext,
                        onCheckedChange = { checked ->
                            viewModel.updatePlaybackAutoNext(checked)
                        },
                    )
                    SettingSwitchRow(
                        label = "记住播放速度",
                        subtitle = "把播放器里调整过的倍速保存下来",
                        checked = playbackRememberSpeed,
                        onCheckedChange = { checked -> viewModel.updatePlaybackRememberSpeed(checked) },
                    )
                    SettingRadioGroupRow(
                        title = "默认播放速度",
                        subtitle = "当前 $playbackSpeed x",
                        items = viewModel.speeds,
                        selected = playbackSpeed,
                        onSelect = { viewModel.updatePlaybackSpeed(it) },
                    )
                }
            }

            // —— 媒体库：目录管理 + 扫描/刮削 ——
            SettingsCard(title = "媒体库", subtitle = "添加本地磁盘 / U 盘目录，扫描视频并刮削元数据") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (folders.isEmpty()) {
                        Text(
                            "还没有添加任何文件夹",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        folders.forEach { uri: String ->
                            val requestRemove: () -> Unit = { pendingRemoveFolder = uri }
                            val danger = MaterialTheme.colorScheme.error
                            Card(
                                requestRemove,
                                scale = CardDefaults.scale(focusedScale = 1.02f),
                                glow = CardDefaults.glow(focusedGlow = Glow(MaterialTheme.colorScheme.secondary, 16.dp)),
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .tvTouchClick(requestRemove),
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(imageVector = Icons.Outlined.Folder, contentDescription = "")
                                    Text(
                                        text = FriendlyPath.folderLabel(uri),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .padding(vertical = 4.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Icon(
                                        Icons.Filled.RemoveCircleOutline,
                                        contentDescription = "移除文件夹",
                                        tint = danger,
                                    )
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Spacer(Modifier.weight(1f))
                        DefaultBtn(
                            { pendingClearFolders = true },
                            label = "清空",
                            color = Color.White,
                            bgColor = MaterialTheme.colorScheme.error,
                            enabled = folders.isNotEmpty(),
                        )
                        DefaultBtn(
                            onClick = { showFolderPicker = true },
                            label = "文件夹",
                            icon = Icons.Filled.Add,
                        )
                    }
                }
            }

            // 权限状态：浏览本地磁盘/U盘必须授予

            fun requestAllFilesGranted() {
                val result = StoragePermissions.openAllFilesAccessSettings(context)
                status = StoragePermissions.allFilesAccessMessage(result)
            }

            SettingsCard(
                title = "存储权限",
                subtitle = "扫描本地磁盘和 U 盘中的视频需要以下权限",
            ) {
                Alert(
                    "${ if (mediaGranted) "已" else "未" }获取媒体文件读取权限",
                    type = if (mediaGranted) AlertType.SUCCESS else AlertType.ERROR,
                    onClick =
                        if (!mediaGranted) {
                            {
                                permissionLauncher.launch(StoragePermissions.mediaPermissions())
                            }
                        } else {
                            null
                        },
                )
                Alert(
                    "${ if (allFilesGranted) "已" else "未" }获取所有文件访问权限",
                    type = if (allFilesGranted) AlertType.SUCCESS else AlertType.ERROR,
                    onClick =
                        if (!allFilesGranted) {
                            { requestAllFilesGranted() }
                        } else {
                            null
                        },
                )
            }

            SettingsCard(
                title = "刮削",
                subtitle = "元数据来源：TMDB 优先，失败时自动改用豆瓣 · 语言：${TmdbLanguage.fromCode(tmdbLanguage).label}",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Alert("TMDb API", type = if (ConfigLoader.CONF.tmdb.apiKey != null) AlertType.SUCCESS else AlertType.ERROR)
                    Alert("豆瓣 API", type = if (ConfigLoader.CONF.douban.apiKey != null) AlertType.SUCCESS else AlertType.ERROR)
                    SettingRadioGroupRow(
                        title = "TMDb 元数据语言",
                        subtitle = "下一次刮削生效",
                        items = TmdbLanguage.entries.map { it.label to it.code },
                        selected = TmdbLanguage.fromCode(tmdbLanguage).code,
                        onSelect = { code ->
                            viewModel.updateTmdbLanguage(code)
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(Modifier.weight(1f))
                        SettingButtonRow("重新刮削全部", subtitle = "覆盖现有元数据") {
                            DefaultBtn(
                                { viewModel.resetCompleteOnboarding() },
                                label = "执行",
                            )
                        }
                    }
                }
            }
            SettingsCard(title = "帮助") {
                SettingButtonRow("欢迎页") {
                    DefaultBtn(
                        { viewModel.resetCompleteOnboarding() },
                        label = "进入",
                    )
                }
            }
            if (status.isNotBlank()) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(bottom = 32.dp),
                )
            }
        }
    }

    if (pendingRemoveFolder != null) {
        val folder = pendingRemoveFolder as String
        ConfirmDialog(
            title = "移除媒体目录？",
            message = "将从 CineWall 中移除「${FriendlyPath.folderLabel(folder)}」，不会删除硬盘上的文件。",
            confirmLabel = "移除",
            onConfirm = {
                repository.removeScanFolder(folder)
                folders = repository.loadScanFolders()
                status = "已移除：${FriendlyPath.folderLabel(folder)}"
                pendingRemoveFolder = null
            },
            onDismiss = { pendingRemoveFolder = null },
        )
    }

    if (pendingClearFolders) {
        ConfirmDialog(
            title = "清空文件夹列表？",
            message = "将移除所有已添加的媒体目录，相关访问权限也会一并释放。不会删除硬盘上的文件。",
            confirmLabel = "清空",
            onConfirm = {
                repository.saveScanFolders(emptyList())
                folders = emptyList()
                status = "已清空文件夹列表"
                pendingClearFolders = false
            },
            onDismiss = { pendingClearFolders = false },
        )
    }

    if (showFolderPicker) {
        FolderPickerDialog(
            allFilesGranted = allFilesGranted,
            onDismiss = { showFolderPicker = false },
            onRequestAccess = {
                val result = StoragePermissions.openAllFilesAccessSettings(context)
                status = StoragePermissions.allFilesAccessMessage(result)
            },
            onPick = { path ->
                val current = repository.loadScanFolders().toMutableSet()
                if (current.add(path)) {
                    repository.saveScanFolders(current.toList())
                    folders = repository.loadScanFolders()
                }
                status = "已添加：${FriendlyPath.folderLabel(path)}"
                showFolderPicker = false
            },
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    content: (@Composable () -> Unit)? = null,
) {
    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
        Column(
            modifier = Modifier.padding(8.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
            if (content != null) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    content()
                }
            }
        }
    }
}

/** 刮削配置项：左侧名称，右侧 icon + 可用状态。 */
@Composable
private fun ConfigStatusRow(
    label: String,
    available: Boolean,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        ConfigStatus(available)
    }
}

/** 配置状态：右侧一行 icon + 文案，用 success/danger 区分可用与否。 */
@Composable
private fun ConfigStatus(available: Boolean) {
    val semantic = LocalThemePalette.current
    val color = if (available) semantic.success else semantic.danger
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = if (available) Icons.Filled.Check else Icons.Filled.Close,
            contentDescription = if (available) "可用" else "不可用",
            modifier = Modifier.size(20.dp),
            tint = color,
        )
        Text(
            text = if (available) "可用" else "不可用",
            style = MaterialTheme.typography.labelLarge,
            color = color,
        )
    }
}
