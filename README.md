# 星音电台 · Ayer Star Radio (Android)

独立原生 Android 客户端，基于 Kotlin + Jetpack Compose + AndroidX Media3 (ExoPlayer) 构建，对接线上静态曲库 `data/tracks.json`。封面与音频通过国内友好的多 CDN（Fastly / Gcore / jsDelivr / gh-proxy，GitHub Pages 兜底）自动优选与故障转移加载；曲库目录同步单独走低缓存实时源（gh-proxy → GitHub Pages → raw.githubusercontent.com，jsDelivr 兜底），避免 12 小时 CDN 缓存挡住新歌。

- 包名：`com.ayer.starradio`
- 版本：`1.2.1`（versionCode 13）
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

### 第三阶段（1.2.0-beta1）新增能力
- **正式 Release 签名支持**：配置 `KEYSTORE_PATH`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD` 四个环境变量且 keystore 可读时，Release 使用 `releaseFormal` 正式签名；否则自动回退 debug 签名，可直接覆盖安装旧版且不丢数据。
- **App 内检查更新**：设置页「版本与更新」卡片展示当前版本并提供「检查更新」；启动后静默检查一次 GitHub 最新 Release（失败不打扰）。国内网络会优先走 `gh-proxy.com` / `ghfast.top` HTTPS 镜像并在 6 秒连接超时后回退官方地址。发现新版本时展示更新日志，应用内下载 APK，校验包名、versionCode、可选 SHA-256 与签名证书后，再通过 FileProvider 交给系统安装器。版本比较支持 `v1.2.0-beta1` / `1.2.0` 等语义化写法。
- **睡眠定时关闭**：15 / 30 / 60 分钟、播完当前歌曲后停止、关闭定时；播放页底部快捷区与设置页均可打开，显示实时剩余时间或「本曲结束后停止」，到点后音量渐弱并暂停，同时 Snackbar 提示。
- **双语歌词分享卡片**：歌词面板右上角或长按某句歌词打开，勾选 1–4 句中日双语歌词并实时预览，可「复制歌词文本」或「生成卡片并分享」；卡片为 1080px 宽离屏绘制（封面取色渐变底、圆角封面、歌名歌手、双语歌词、底部「星音电台 · Ayer StarRadio」角标），经 FileProvider 调用系统分享。
- **播放倍速与音效预设**：0.75x / 1.0x / 1.25x / 1.5x；音效预设「原声标准 / 清澈人声 / 深夜柔和低音 / 星穹空间」，基于系统 Equalizer 安全绑定，设备不支持时自动保持原声；均持久化，播放页提供「倍速与音效」面板。
- **曲库排序**：资料库顶部可切换「默认 / 歌名 A–Z / 歌手 / 时长」，即时重排线上曲库与本机音乐并持久化。线上曲目的时长在选择「时长」排序时按需读取（优先离线缓存文件），未知时长排在最后。
- **一键整单离线缓存**：歌单详情页「离线缓存全部」按顺序缓存未缓存的线上曲目（跳过已缓存与本机曲目），显示「正在缓存 X / Y」，可取消。
- **歌词字号**：小 / 标准 / 大三档，歌词面板右上角与设置页均可切换，立即生效并持久化。
- **新歌上架提示**：DataStore 记录 `known_track_ids`，首次初始化静默写入；之后同步发现新 `track_id` 时，首页与资料库顶部显示「发现 N 首新歌上架」玻璃胶囊，点击后在资料库中只显示这些新歌并消除提示。
- **桌面小组件主题同步**：斯蕾缇娅主题下小组件切换为紫金渐变背景（#B0A8F1 → #8A72D0 → #4C327F）与深红蔷薇（#D92B4B）点缀的播放键；切换主题时立即刷新。
- **角色皮肤扩展槽位**：`CharacterSkinRegistry` 统一登记已上线皮肤「星音常态」「斯蕾缇娅」，设置页展示「更多艾耶尔角色主题 · 敬请期待」预告卡片，点击仅提示后续扩展说明，不会切换主题或图标。

## GitHub Secrets 正式签名配置

在仓库 **Settings → Secrets and variables → Actions** 中添加以下 4 个 Secret（全部配置才会启用正式签名，缺少任意一个时 CI 自动使用 debug 签名，不会失败）：

| Secret | 说明 |
| --- | --- |
| `KEYSTORE_BASE64` | keystore 文件的 Base64 内容：`base64 -w 0 release.keystore` |
| `KEYSTORE_PASSWORD` | keystore 密码 |
| `KEY_ALIAS` | 密钥别名 |
| `KEY_PASSWORD` | 密钥密码 |

本地构建同理，可导出 `KEYSTORE_PATH`（keystore 文件路径）及上述三个密码/别名环境变量后执行 `gradle assembleRelease`。

> 注意：更换签名证书后，已安装旧签名版本的设备需要先卸载再安装，应用数据会丢失。若要继续覆盖安装现有版本，请不要配置正式签名，保持 debug 签名。

## 本地构建与测试

```bash
gradle testDebugUnitTest assembleRelease assembleDebug --stacktrace
```
