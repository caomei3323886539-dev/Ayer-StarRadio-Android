# 星音电台 Ayer-StarRadio-Android（第一阶段）

艾耶尔大陆「星音电台」的独立原生 Android 客户端。Kotlin + Jetpack Compose + Media3，自动同步线上曲库，支持后台播放、双主题皮肤与双桌面图标切换。

- applicationId / namespace：`com.ayer.starradio`
- minSdk 26 · targetSdk 35 · compileSdk 35
- 版本：`1.0.0-alpha5`（versionCode 5）

## 功能（Phase 1）

- **线上曲库同步**：启动时先读取本地缓存的 `tracks.json` 立即显示，再静默从
  `https://caomei3323886539-dev.github.io/Ayer-StarRadio/data/tracks.json` 刷新；资料库支持下拉刷新和刷新按钮，设置页可手动同步。
- **离线缓存**：原始 `tracks.json` 缓存在 `filesDir`，封面由 Coil 磁盘缓存。
- **同步歌词**：支持内联 LRC（线上真实格式，含 `[mm:ss.xx][tr]中文翻译` 翻译行），也兼容 `.lrc` URL、对象或数组形式。
- **后台播放**：Media3 `MediaSessionService` + ExoPlayer，支持音频焦点、拔耳机自动暂停、通知栏/锁屏媒体控制。
- **双主题与双图标**：
  - 常态：星音蓝白 + 极简原版 Concept U 图标（`MainActivityDefault`，默认启用）
  - 斯蕾缇娅主题皮肤：`#B0A8F1 → #8A72D0 → #4C327F` 渐变、深红蔷薇 `#D92B4B` 点缀 + 立绘主题色底 Concept U+ 图标（`MainActivitySletia`，默认禁用）
  - 通过 `activity-alias` + `PackageManager.setComponentEnabledSetting` 切换；可选择切换主题时是否同步更换桌面图标。
- **收藏与最近播放**：DataStore 持久化，最近播放最多保留 50 条。
- **界面**：Apple Music 风格「立即收听」首页、资料库（搜索 + 全部/收藏/最近播放筛选）、设置页、悬浮 Liquid Glass 迷你播放器、全屏正在播放页（模糊封面氛围背景、进度拖动、随机/循环、播放队列、可切换的同步歌词面板）。
- **Liquid Glass**：Android 13+ 使用 AGSL `RuntimeShader` + `RenderEffect.createRuntimeShaderEffect`，Android 12 使用 `RenderEffect.createBlurEffect`，Android 8–11 降级为半透明玻璃 + 顶部高光描边。

## 线上 tracks.json 结构（已按真实数据核对）

```json
{
  "schema_version": 1,
  "generated_at": "2026-12-10T04:22:48.794Z",
  "tracks": [
    {
      "track_id": "<uuid>",
      "title": "…", "artist": "…", "album": "…",
      "lyrics": "" 或 内联 LRC 字符串,
      "published": true,
      "published_at": "…", "updated_at": "…",
      "audio": { "path": "music/<uuid>.mp3", "bytes": 0, "sha256": "…", "mime": "audio/mpeg" },
      "cover": { "path": "covers/<uuid>.png", "bytes": 0, "sha256": "…", "mime": "image/png" }
    }
  ],
  "studio_release_ledger": { }
}
```

`audio.path` / `cover.path` 为相对站点根目录的路径，解析基准为 `https://caomei3323886539-dev.github.io/Ayer-StarRadio/`。
解析开启 `ignoreUnknownKeys`，单条异常数据会被跳过而不会导致整个曲库加载失败。

## 构建

本机：

```bash
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions：`.github/workflows/android-apk.yml` 在 push 到 `main`、PR 或手动触发时，使用 JDK 17 + Gradle 8.11.1 执行 `gradle assembleDebug --stacktrace`，并上传构件 `Ayer-StarRadio-Android-debug-apk`。

## 目录结构

```
app/src/main/java/com/ayer/starradio/
├── MainActivity.kt
├── StarRadioApplication.kt
├── data/        CatalogModels.kt · CatalogRepository.kt · LrcParser.kt · UserPreferencesRepository.kt
├── icon/        AppIconManager.kt
├── playback/    StarRadioPlaybackService.kt · PlayerController.kt
└── ui/          StarRadioRoot.kt · StarRadioViewModel.kt
    ├── theme/       Theme.kt · LiquidGlass.kt
    ├── screens/     HomeScreen.kt · LibraryScreen.kt · SettingsScreen.kt
    └── components/  Common.kt · TrackRows.kt · MiniPlayerBar.kt · NowPlayingSheet.kt
```
