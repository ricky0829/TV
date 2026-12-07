---
name: fongmi-tv-upstream-sync
description: 手动把 FongMi/TV 上游更新移植到 ricky0829/TV 的 fongmi 分支：用 REA 逆向官方 APK/AAR 定位差异，按自定义改动清单手工合并，并在本机编译、签名、安装 APK。当用户提到同步上游、跟随上游更新、用 REA 逆向、本地编译 APK 时使用。
---

# FongMi TV 手动上游同步（REA）

## 前提（2026-12-07 起）

- **不再使用 GitHub Actions 自动同步 / 构建 / 重签**；`sync-upstream.yml`、`build-tv.yml`、`sign-runtime.yml` 已删除。
- 上游更新改为**手动、定期**执行：先用 REA 逆向官方 APK/AAR，再按本文件的改动清单手工合并，最后本机编译。
- 仅保留 `pages.yml`（网站）和 `FUNDING.yml`，它们不参与 APK。
- 仓库：`ricky0829/TV`，分支 `fongmi`；本地 `g:\documents\project\dangbeios\fork-TV`。
- Release：`aar`（预编译 media3 AAR）、`5.8.7-N`（历史 APK）、`runtime`（历史运行模块）。
- `hook` / `tvbus` 已是源码模块，不再使用预编译 AAR。

## 本地环境（本机已配置）

| 项 | 值 |
|---|---|
| JDK | `C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot`；Gradle 按 `gradle/gradle-daemon-jvm.properties` 使用 JetBrains JDK 21，系统默认 JDK 25 只作 launcher |
| Android SDK | `C:\Users\Administrator\AppData\Local\Android\Sdk`（platform-tools、build-tools 37.0.0/36.0.0、platforms/android-37.2 + 37.0、NDK 28.2） |
| compileSdk 别名 | `platforms\android-37` 指向 `android-37.2` 的 junction（AGP 找 `android-37`） |
| Gradle | `%USERPROFILE%\.gradle\gradle-9.7.1\bin\gradle.bat`；`gradlew.bat` 也已预置 9.7.1 发行版，可直接用 |
| 签名 | `%USERPROFILE%\.config\fongmi\keystore.jks`，口令在同目录 `keystore.properties`；`local.properties` 已写入 `sdk.dir` 与签名项 |
| 代理 | 本机可用 `http://127.0.0.1:7890`；Gradle 依赖与 GitHub Release 大文件都需要 |
| REA | `rea-agents 7.0.0` + Ghidra 12.2 + `jadx-headless-mcp-0.8.0-all.jar`，配置在 `%APPDATA%\Trae CN\User\mcp.json` |

### 本机编译

```powershell
$env:JAVA_TOOL_OPTIONS="-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890"
$env:ANDROID_HOME="C:\Users\Administrator\AppData\Local\Android\Sdk"
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
& "$env:USERPROFILE\.gradle\gradle-9.7.1\bin\gradle.bat" --no-daemon assembleLeanbackRelease
```

产物：`app/build/outputs/apk/leanback/release/leanback-arm64_v8a.apk`（与 `armeabi_v7a`）。

`gradlew.bat` 与上面的解压版等价；Gradle 9.7.1 已放进 `%USERPROFILE%\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv`，不会再访问 `services.gradle.org`。

### AAR 获取（新机器或清理后）

```powershell
# 需要 GitHub token 才能下载私有仓库资产；公开仓库可去掉 Authorization
curl.exe -L --proxy http://127.0.0.1:7890 `
  -H "Authorization: Bearer <token>" `
  -o app/libs/lib-common-release.aar `
  https://github.com/ricky0829/TV/releases/download/aar/lib-common-release.aar
```

全部 17 个 `lib-*.aar` 下载到 `app/libs/`；`app/build.gradle` 用 `fileTree(dir: "libs", include: ["*.aar"])` 引入。`hook` / `tvbus` 由 `settings.gradle` 的源码模块提供，不要再下载同名 AAR。

## REA 逆向流程

REA 的 MCP 工具已在本会话可用（`mcp_rea_*`），命令行入口 `rea`（v7.0.0，已在 PATH）：

```powershell
rea --version
rea capabilities
```

常用命令：

```powershell
# 1. 总览官方 APK（清单、dex、so、入口、签名）
rea analyze G:\documents\project\dangbeios\report\apk\fongmi-5.8.7-arm64.apk

# 2. 解码资源与 Manifest（apktool）
rea decode-android-resources <apk>

# 3. 查看 APK 包信息 / 类清单
rea inspect-android-package <apk>

# 4. 反编译指定类或方法
rea decompile <apk-or-dex> --class androidx.media3.decoder.ffmpeg.FfmpegLibrary
rea decompile <apk-or-dex> --procedure some.package.Class.method

# 5. 分析 .so 的 JNI 注册表 / 符号（REA 会调用 Ghidra）
rea inspect-native-exports <so>
rea analyze <so>
```

原则：

1. **官方 APK 只用于对照**，不直接抽类复用（R8 混淆后的类引用重命名类型，无法直接编译）。
2. 先比 `classes.dex` 类清单、资源 id、JNI 符号，再决定改 App 层还是补 media3 Java 层。
3. 所有逆向结论写入 `FORK-HANDOVER.md` 或本文件，避免下一个人重复分析。
4. REA 不是 APK→AAR 生成器；AAR 缺口只能按 `docs/upstream-closed-source-map.md` 的 T1/T2 路线补 Java 类。

## 手动同步步骤

1. **抓上游**
   - 源码：`git fetch upstream fongmi`，查看 `git log --oneline HEAD..upstream/fongmi` 与 `git diff --stat HEAD..upstream/fongmi`。
   - 官方 APK：从 `https://github.com/FongMi/Release/releases/tag/apk` 下载最新 `fongmi-*-arm64.apk`。
2. **REA 对照**
   - 用 `rea analyze` / `inspect-android-package` 对比官方 APK 与本地 `5.8.7-19` APK 的类、so、资源。
   - 对新增/变化的 media3 API，用 `rea decompile` 或 jadx 定位调用点与签名。
3. **手工合并**
   - 按下面的「自定义改动清单」逐项保留 fork 行为；不要整文件回退。
   - 上游依赖的新 AAR 类若不存在，先判断是否必须跟进；否则停留在当前 5.8.7 基线。
4. **编译验证**
   - 本机 `assembleLeanbackRelease` 必须为绿；不要只看 guard grep。
5. **安装验证**
   - `adb connect 192.168.1.12:5555`，`adb install -r -d` 覆盖安装；不要卸载应用。
   - 检查：分辨率、选集按钮、多排选集、左侧竖排站点、片头/片尾提示、网盘 MKV seek、EAC3/DTS 软解。

## 自定义改动清单（合并时逐项确认）

1. 播放页标题下分辨率
   - `app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java`（`renderPlaybackMetadata`、`updateSubtitle`、`onSizeChanged`）
2. 控制栏“选集”按钮 + 播放中选集弹窗
   - `app/src/leanback/res/layout/view_control_vod_action.xml`（`episodes` 按钮与焦点环绕）
   - `VideoActivity.onEpisodes`、`EpisodeDialog.java`、`dialog_episode.xml`
   - `values/strings.xml`、`values-zh-rCN/strings.xml`、`values-zh-rTW/strings.xml` 的 `detail_episode`
3. 详情页自适应选集网格（每行至少 5 集，超长换行；标题去掉 `【…】`）
   - `app/src/leanback/res/layout/activity_video.xml`（`episode` 改为 `CustomRecyclerView`）
   - `EpisodeAdapter.java`（`adaptive(spanCount, availableWidth)` / `getSpanSize()` / `computeSpans()`）、`SpaceItemDecoration.adaptive()`、`VideoActivity.setEpisodeRecyclerView()`；`grid(spanCount)` 仅留给 `EpisodeDialog`
   - `Episode.java` 的 `getDisplayName()` 去掉中文方括号 `【…】`，选集网格与播放页副标题（`VodPlaybackMedia`）共用
4. 搜索页左侧竖排站点
   - `app/src/leanback/res/layout/activity_collect.xml`（左侧 `VerticalGridView`，id `sites`）
   - `CollectActivity`、`CollectAdapter`、`CollectFragment`（左右方向键焦点切换）
5. mpv 运动补偿兼容层
   - `MpvMotionSupport.java`：反射 `MpvPlayer.playbackProperties`，调用 `setStringOptionOrProperty` 设置 `interpolation`/`video-sync`/`tscale`，并联动窗口刷新率
   - `MpvUtil.addMotionOptions`（初始化时写入 mpv 选项，`MOTION_OPTIONS` 同步维护）
   - `MpvMotionSettingPanel.java`（面板状态与即时切换）
   - `app/proguard-rules.pro` 的 keep 规则（release 混淆后反射仍有效）
6. 片尾自动跳集（AAR 空壳兜底）
   - `app/src/main/java/com/fongmi/android/tv/player/exo/ExoPlayerEngine.java` 的
     `isEndingManaged()` 必须同时判断 `endingSource.isEndTrimActive()` 与
     `endingSource.getOriginalDurationMs() != C.TIME_UNSET`。
   - 原因：`aar` Release 的 `lib-exoplayer-release.aar` 中 `EndTrimMediaSource` 是
     占位实现——`prepareSource` / `createPeriod` 全部原样转发，不裁剪 Timeline，
     `getOriginalDurationMs()` 恒返回 `C.TIME_UNSET`。只看 `isEndTrimActive()` 会把
     `VodPlaybackController.skipEnding()` 的 Java 兜底短路，导致片尾时间点不跳下一集。
   - 若将来 REA 补出真正裁剪 Timeline 的实现，该判据会自动让引擎重新托管片尾。
7. 片头/片尾跳转的可操作提示（上游没有的功能）
   - `VodPlaybackHost`：`supportsPlaybackHints()`（默认 false，mobile 保持立即跳）、
     `showOpeningHint()` / `showEndingHint(int)` / `hidePlaybackHint()`。
   - `VodPlaybackController`：用 **wall-clock**（`hintDeadline`）统一超时 8 秒；
     不要「暂停时冻结倒计时」——用户明确删除了按播放位置推进的实现。
     `startPlayback()` 只用 `wasOpeningSkipped()`（精确匹配 `history.getOpening()` 或片头
     SkipSegment 终点）置 `openingHintPending`，**不要立刻显示**；等 `onTimeChanged()` 里
     `duration > 0 && host.isPlayerPlaying()` 才 `openOpeningHint()`。
     `handleEndingSkip()` 进入片尾区间后启动倒计时，`finishEndingSkip()` 到点跳集。
   - `onHintAction(int)` 六个动作：片头「取消跳过」seek 0、「倒退/前进 10 秒」可重复按
     且每次重置超时；片尾「立刻跳转」「10 秒后跳转」（deadline 顺延 10 秒）「取消跳转」
     （`cancelEndingSkip()`）。`dismissHint()` 由 BACK 调用，隐藏提示但片尾倒计时仍继续、
     到点照常跳集；`clearSkipState()` 在换集 / reset 时重置全部状态。
   - `activity_video.xml` 的 `@id/hintBar`（`hintText` + `hintAction1/2/3`，默认 gone，
     三按钮 nextFocus 左右环绕、上下自环）；`VideoActivity.showHint()` 按类型设置文案、
     标签（`setTag` 存 action）与默认焦点；焦点请求必须 `hintBar.post(...)` 延迟执行。
   - 三组 leanback `strings.xml` 的 `play_ending_countdown` 与 `hint_*` 七个字符串。
     README 首页功能清单第 5 项必须保留。
8. 网盘 MKV 可快进 + EAC3/AC3/DTS 软解（上游没有的行为）
   - `ExoMediaSourceFactory.createDefaultExtractorsFactory()` 对 HTTP 源默认传
     `FLAG_DEFER_SEEK_FOR_CUES`（起播不读文件尾 cues，避免弱网卡成静态图）；
     `PlayerManager.reloadAt()` 在当前项不可 seek 时才重载并打开 cues，且保持到换片。
   - 音频软解：`app/src/main/java/androidx/media3/decoder/ffmpeg/` 下 6 个类是仓库自己维护的
     （AAR 只带 so、`classes.jar` 是空的），签名必须匹配 `libffmpegJNI.so` 的
     `JNI_OnLoad` 注册表（9 参 `ffmpegInitialize`、8 参 `ffmpegDecode`，另有 13/5 个
     无条件注册的 Video/DolbyVision 方法类）。`app/proguard-rules.pro` 里的
     `-keep class androidx.media3.decoder.ffmpeg.** { *; }` 不能删。
   - 曾尝试自动切 MPV 运行模块，但官方 1.1.3 模块与本宿主 API 不匹配
     （`ClassNotFoundException: is.xyz.mpv.MPVLib$Stream`）会崩溃，相关代码已移除。
     不要再添加自动切 MPV。

## AAR 事实（不要误删）

- `lib-decoder-ffmpeg-release.aar`：`classes.jar` 只有 MANIFEST，体积全在
  `jni/*/libffmpeg*.so`；Java 层由仓库内 `androidx/media3/decoder/ffmpeg/` 提供。
  **删掉它 = 丢掉软解 .so，EAC3/DTS 再次无声。**
- `quickjs/libs/runtime-release.aar`：同样是 native-only（只有 `libquickjs-wrapper.so`），
  Java 绑定在 `quickjs/libs/wrapper-java.jar`；仅 runtime 模块使用。
- `lib-exoplayer-release.aar` 的 `libass` / `EndTrimMediaSource` 等是上游逆向 AAR 的空壳类，
  不是本 fork 为 CI 伪造的；要移除/替换必须先按 T1 路线补出真实 Java 实现，不能直接删。
- `app/libs/hook-release.aar`、`tvbus-release.aar` 已改为 `:hook` / `:tvbus` 源码模块，
  不再保留预编译 AAR。

## 版本与发布

- 独立版本规则 `X.Y.Z`：小改动 +Z，功能更新 +Y，架构升级 +X；当前 `6.0.0`。
- `versionCode` 与版本号对应（`6.0.0 -> 600`），保持递增，保证同签名覆盖安装。
- 版本号来源：`gradle.properties` 的 `tvVersionName` / `tvVersionCode`；
  需要临时覆盖时构建前设置 `$env:TV_VERSION_NAME="6.0.0"`。
- 发版：本地构建后手动创建 tag/Release；不要恢复自动发布。
- 签名：使用 `%USERPROFILE%\.config\fongmi\keystore.jks`；不要丢失，丢失后无法覆盖升级。

## 验证

- 本地 `assembleLeanbackRelease` 为绿，产物包含两个 ABI。
- 安装后检查：标题下分辨率、控制栏选集按钮、详情页多排选集、搜索页左侧竖排站点、
  片头/片尾提示、网盘 MKV 快进、EAC3/DTS 有声。
- 改动 `PlayerManager` / `ExoMediaSourceFactory` / `ExoPlayerEngine` 后，分别在播放页
  和片尾各回归一次。
