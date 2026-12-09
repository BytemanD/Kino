# Kino

安卓电视优先本地视频播放器（TV-first Android Video Player）。

![kino-1024-black.png](docs/logo/png/kino-1024-black.png)

## 预览

![预览](docs/preview1.png)

- **Kotlin + Compose for TV** 界面，遥控器/手柄导航优先，同时支持触摸
- **多本地目录扫描**：应用内自绘目录浏览器，可选择多个本地磁盘/U盘文件夹（很多 Android TV 没有系统文件选择器，所以不依赖 SAF）
- **自动识别视频**：按扩展名识别，自动分为“电影”和“剧集”两类（文件名匹配 `SxxExx` / `1x01` / `第xx季第xx集` / `第xx集` / `EPxx`；没有季标记的集号归入第 1 季）
- **自动刮削元数据**：TMDb 抓取海报、概述、评分、年份、类型；找不到时自动用豆瓣兜底；元数据语言可选
- **搜索 / 筛选 / 收藏**：媒体库按片名搜索（匹配刮削标题和文件名），按「未看完 / 已看完 / 收藏」筛选；详情页一键收藏，剧集以整部剧为单位，海报卡显示 ♥ 角标
- **海报墙**：同一部剧的多集聚合为一张卡片，支持聚焦放大与发光
- **主题切换**：明亮 / 夜间 / 跟随系统 + 6 套 TV 配色（经典黑金 / 拜占庭 / 豆沙墨 / 松针琥珀 / 石榴奶杏 / 藤紫），字体大小可调
- **本地播放**：media3（ExoPlayer）全屏播放，纯黑背景不跟随主题；自动加载外挂字幕（同名或 `片名.zh.srt` 这类语言后缀，支持 Subs/ 等字幕子目录，srt / ass / ssa / vtt）、自动下一集、记住速度、音轨/字幕切换、画面比例、亮度/音量调节、字幕时间轴微调（±30 秒，外挂和内嵌字幕都生效）；播放时保持亮屏并隐藏系统栏
- **媒体信息**：播放设置面板显示视频分辨率/编码/帧率/HDR 与音频编码/声道/采样率/码率
- **手势操作**：单击显示/隐藏控制条，双击中间暂停、双击左右快退快进（步长可配）；左侧上下拖动调亮度、右侧上下拖动调音量，中间左右拖动预览快进/快退（松手才跳转）；长按临时倍速
- **遥控器**：左右键长按连续快进/快退，菜单键打开设置面板，下键开关控制条，返回键先关弹层、再按两次退出播放
- **播放进度**：定时保存，首页显示「最近播放」；剧集卡片显示整部剧的平均进度
- **增量扫描**：文件消失只标记为不可用，重新出现时恢复并保留已刮削的数据
- **本地数据库**：Room 存储媒体元数据，Flow 响应式刷新 UI

## 项目结构

```
app/src/main/java/com/byteman/kino/
├── config/          # YAML 配置：CineWallConfig, ConfigLoader（Hoplite）
├── db/              # Room：AppDatabase, MediaDao, TvSeasonDao, TypeConverters
├── model/           # 数据模型：MediaItem, MediaType, PlaybackProgress, ScanResult；PrefsOption（DataStore 封装）
├── repository/      # MediaRepository 接口 + LocalMediaRepository（Room + SharedPreferences + DataStore）
├── scanner/         # MediaScanner, TvShowMatcher, LocalFolderBrowser（自绘目录浏览器用的磁盘/目录信息）
├── scraper/         # TmdbScraper, DoubanScraper, FallbackScraper, TitleMatcher
├── ui/
│   ├── MainActivity.kt
│   ├── navigation/  # AppNavGraph（路由 + 顶部导航）
│   ├── screen/      # HomeScreen, LibraryScreen, DetailScreen, SettingsScreen, WelcomeScreen
│   ├── player/      # PlayerScreen, PlayerOverlay（手势 / 控制条 / 面板）, PlayerController（ExoPlayer 封装）, VideoPlayer
│   ├── viewmodels/  # AppViewModel, HomeViewModel, LibraryViewModel, DetailViewModel, PlayerViewModel, ConfigViewModel
│   ├── components/  # TV 风格通用组件
│   └── theme/
└── utils/           # 路径、权限、字幕查找、海报聚合等工具
```

单元测试在 `app/src/test`，覆盖文件名识别、搜索标题清洗与打分、海报墙聚合。

## 架构约定

- **非 UI 逻辑放在 ViewModel**：页面只从 ViewModel 读状态、调用动作，Composable 里只做渲染和平台调用（窗口、权限启动器等）。
- **`AppViewModel` 是应用级单例**（Activity 作用域）：持有仓库，并统一执行扫描 / 刮削 / 清空这类长任务，切换页面或转屏都不会中断。
- **作用域**：`HomeViewModel` / `LibraryViewModel` / `ConfigViewModel` 挂在 Activity 上，跨页面保留状态；`DetailViewModel` / `PlayerViewModel` 跟随各自的路由条目，离开即销毁。
- **播放器由 `PlayerViewModel` 持有**（而不是 `remember`）：转屏等 Activity 重建时播放不中断，离开播放页时统一释放。

## 环境要求

- Android Studio / AGP 8.13+
- JDK 17
- compileSdk 37 / targetSdk 36 / minSdk 24
- Kotlin 2.2.20
- Jetpack Compose for TV (`androidx.tv:tv-material`)
- media3 1.12.0-rc01
- Room 2.7.0, Coil 2.6.0

## 权限

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" />
<uses-permission android:name="android.permission.READ_MEDIA_VIDEO" />
<uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
<uses-permission android:name="android.permission.ACCESS_MEDIA_LOCATION" />
<uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE" />
```

电视启动器入口已声明（`android.intent.category.LEANBACK_LAUNCHER`），适配 Android TV 桌面；手机 / 平板也能安装。

## 使用

1. 首次启动授予「媒体文件读取」权限，并在 *设置 → 存储权限* 里开启「所有文件访问」（Android 11+ 浏览本地磁盘/U盘必需）。
2. 在 *设置 → 媒体库 → 文件夹* 里用内置目录浏览器选择本地磁盘/U盘目录。
3. 点击「扫描」（或打开「启动后自动扫描」），自动识别视频并分为电影/剧集，写入 Room。
4. 打开「扫描后自动刮削」，或在媒体库点击「刮削」，补全海报与详情。
5. 首页海报墙点击影片进入详情，选择剧集或点击播放。

## 刮削密钥配置

密钥放在 `app/src/main/resources/application.yml`，该文件已被 `.gitignore` 忽略，**不提交到代码仓库**：

```yaml
tmdb:
  apiKey: ...

douban:
  apiKey: ...
```

若没有该文件，应用仍可正常浏览和播放，只是刮削功能不可用。

- TMDb 支持传统 `api_key` 和 `eyJ` 开头的 Read Access Token（Bearer）。
- TMDb 无匹配或请求失败时自动切换到豆瓣 API v2。
- TMDb 元数据语言可在 *设置 → 刮削* 里选择（简体中文 / 繁体中文 / English / 日本語）；配置语言匹配不到时会自动用 `en-US` 再搜一次。
- 「重新刮削全部」只覆盖刮削成功的条目：断网或没有匹配结果时，已有海报和简介会保留。
- 同一部剧的多个剧集共用搜索 / 详情请求，批量刮削的请求数不会按集数成倍增长。

## 构建

```bash
./gradlew assembleDebug          # 调试包
./gradlew :app:testDebugUnitTest # 单元测试
```

首次构建会下载 Gradle 与 Android Gradle Plugin，请保持网络畅通。

## 构建 release

### 1. 生成签名文件

> 方法1: 用 Android Studio（推荐）

1. 点击菜单栏 Build > Generate Signed Bundle / APK。
2. 选择 APK（或 Bundle），点击 Next。 
3. 在 Key store path 处点击 Create new...
4. 填写信息

> 方法2: 用命令行 keytool
```bash
keytool -genkey -v -keystore ~/my-release-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias my-key
```

### 2. 配置 Gradle 自动签名

1. 创建 keystore.properties（放在项目根目录）
    ```properties
    storeFile=</your/store/file/path/keystore.jks>
    storePassword=<你的密钥库密码>
    keyAlias=<your-key-alais>
    keyPassword=<your key password>
    ```

## 注意

- TMDb 刮削需自行申请 [TMDb API Key](https://www.themoviedb.org/settings/api) 并填入 `application.yml`。
- **API Key 会随 APK 一起分发**：密钥文件不进仓库，但任何人都能从安装包里提取出来。不要把带 key 的 APK 公开分发；需要公开分发时请改用自建代理转发请求。
- 部分网络对 `api.themoviedb.org` 的 DNS 解析不通，请求会在官方域名失败后退到一个固定 IP 兜底（见 `TmdbScraper`）。
- Android 10+ 对共享存储访问受限，SAF 目录扫描不到时会退回到 `MediaStore` 查询。
