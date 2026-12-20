# 星音电台 · Ayer Star Radio (Android)

独立原生 Android 客户端，基于 Kotlin + Jetpack Compose + AndroidX Media3 (ExoPlayer) 构建，对接线上静态曲库 `https://caomei3323886539-dev.github.io/Ayer-StarRadio/data/tracks.json`。

- 包名：`com.ayer.starradio`
- 版本：`1.1.0-beta1`（versionCode 10）
- 最低系统：Android 8.0（API 26），目标 SDK：Android 15（API 35）

## 核心特性

### 播放与视效
- **封面 / 黑胶唱片视图切换**：全屏正在播放页支持一键切换「方形封面」与「黑胶唱片」视图（自动持久化偏好），独立精细绘制的质感黑胶与金属唱针在暂停时原地停转、续播时平滑接续，全程 `graphicsLayer` GPU 变换零卡顿。
- **封面取色动态流光背景**：从 64×64 预模糊封面缓存轻量提取主色与点缀色，平滑过渡到全屏流光背景，并保留深色压暗保护层确保亮色封面下文字清晰可读。
- **同步双语歌词**：80ms 高频轮询 + 250ms 视觉提前量 + 原文 / `[tr]` 中文翻译同步滚动，内置《星明かりの約束》逐句校对时间轴。
- **单一品牌启动页 & 双主题双图标**：Android 12+ 系统启动层全透明图标衔接单一 Compose 品牌启动页；支持星音蓝白常态主题与斯蕾缇娅主题，并可在退到后台时无感切换对应桌面图标。

### 歌单、离线与本机音乐
- **自定义歌单 & JSON 存档互通**：支持新建、重命名、删除自定义歌单与整单播放；设置页支持导入/导出标准 UTF-8 JSON 备份（兼容网页版收藏/歌单/最近播放存档自动去重合并）。
- **单曲离线缓存**：下载写入 `.part` 临时文件完成后原子重命名，播放时自动优先命中本地离线文件实现断网畅听；设置页可查看缓存占用并一键清理。
- **本机音乐扫描**：基于 MediaStore 扫描手机本地 MP3 / FLAC / WAV / M4A / OGG（时长 ≥ 5 秒），支持直接播放、加入播放队列、收藏与加入歌单。

### 桌面微件 & CI 发版
- **原生桌面播放小组件**：基于 `AppWidgetProvider` + `RemoteViews`，支持 4×1 / 4×2 缩放，展示当前歌曲封面与上一首 / 播放暂停 / 下一首控制，切歌实时刷新。
- **GitHub Actions 自动发版**：保留 `android-apk.yml` 日常构建，新增 `release-apk.yml` 在推送 `v*` 标签或手动触发时自动运行单测、编译 Release APK 并发布 GitHub Release。

## 本地构建与测试

```bash
gradle testDebugUnitTest assembleRelease assembleDebug --stacktrace
```
