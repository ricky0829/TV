---
name: fongmi-tv-upstream-sync
description: 把 FongMi/TV 上游更新同步到 ricky0829/TV 的 fongmi 分支，解决冲突、刷新预编译 media3 AAR、复核四项 TV 界面改动与 mpv 运动补偿兼容层，并触发 GitHub Actions 编译发布 APK。当用户提到同步上游、跟随上游更新、上游升级后重新打包时使用。
---

# FongMi TV 上游同步

把 `FongMi/TV` 的 `fongmi` 分支更新合并进本 fork，并重新产出可用 APK。

- 仓库：`ricky0829/TV`，分支 `fongmi`
- 本地：`g:\documents\project\dangbeios\fork-TV`
- Release：`aar`（预编译 AAR）、`5.8.7-N`（每次构建的版本化 APK，N 递增）

## 自动化链路

- `.github/workflows/sync-upstream.yml`：每天 03:23（北京时间）抓取上游并合并。冲突时创建 issue 并中止；成功则 push，并显式执行 `gh workflow run build-tv.yml --ref fongmi`。
- 注意：用仓库自带 `GITHUB_TOKEN` 推送不会触发 `push` 事件，所以同步工作流必须显式 dispatch 构建。
- **仓库必须开启 Issues**（fork 默认是关闭的）：`Create conflict issue` 与 `Verify custom patches` 都靠 `gh issue create` 报警。检查 `GET /repos/ricky0829/TV` 的 `has_issues`，为 false 时 `PATCH {"has_issues":true}`。
- 合并成功后、push 之前，同步工作流还会做两件事：
  1. `Sync version metadata`：从 `upstream/fongmi:app/build.gradle` 读取上游 `versionName` / `versionCode`，与 `gradle.properties` 的 `tvBaseVersion`、`app/build.gradle` 对比，不一致就自动改写并提交一个 chore commit。上游升级后序号自然从 1 重算。
  2. `Verify custom patches`：逐项 grep 本节「自定义改动清单」里的关键符号（选集按钮、竖排站点、多排选集、分辨率、左向焦点、版本化构建等）；缺失则创建 issue 并 `exit 1`，**中止推送与发布**，避免发出丢功能的版本。
- `.github/workflows/build-tv.yml`：从 Release `aar` 下载全部 `*.aar`，计算下一个版本号，构建 leanback APK，上传 artifact，并创建同名 tag / Release（两个 APK）。
- 手动同步：Actions 中运行 `Sync upstream`；或本地 `git fetch upstream fongmi && git merge upstream/fongmi`。

## 自定义改动清单（解决冲突时逐项确认）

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
   - 原因：Release `aar` 的 `lib-exoplayer-release.aar` 中 `EndTrimMediaSource` 是
     占位实现——`prepareSource` / `createPeriod` 全部原样转发，不裁剪 Timeline，
     `getOriginalDurationMs()` 恒返回 `C.TIME_UNSET`。只看 `isEndTrimActive()` 会把
     `VodPlaybackController.skipEnding()` 的 Java 兜底短路，导致片尾时间点不跳下一集
     （只有文件自然播完才跳）。公开镜像 fork 的同一 AAR 哈希相同，无真实实现可用。
   - 若将来换成真正裁剪 Timeline 的 AAR，该判据会自动让引擎重新托管片尾。
   - `sync-upstream.yml` 的 `Verify custom patches` 已加对应 grep 校验。
7. 片头/片尾跳转的可操作提示（上游没有的功能）
   - `VodPlaybackHost`：`supportsPlaybackHints()`（默认 false，mobile 保持立即跳）、
     `showOpeningHint()` / `showEndingHint(int)` / `hidePlaybackHint()`。
   - `VodPlaybackController`：用 **wall-clock**（`hintDeadline`）统一超时 8 秒；
     不要「暂停时冻结倒计时」——用户明确删除了按播放位置推进的实现。
     `startPlayback()` 只用 `wasOpeningSkipped()`（精确匹配 `history.getOpening()` 或片头
     SkipSegment 终点）置 `openingHintPending`，**不要立刻显示**；等 `onTimeChanged()` 里
     `duration > 0 && host.isPlayerPlaying()` 才 `openOpeningHint()`，这样慢加载资源不会
     在视频还没播出来时就把 8 秒耗尽。`handleEndingSkip()` 进入片尾区间后启动倒计时，
     `finishEndingSkip()` 到点跳集。
   - `onHintAction(int)` 六个动作：片头「取消跳过」seek 0、「倒退/前进 10 秒」可重复按
     且每次重置超时；片尾「立刻跳转」「10 秒后跳转」（deadline 顺延 10 秒）「取消跳转」
     （`cancelEndingSkip()`）。`dismissHint()` 由 BACK 调用，隐藏提示但片尾倒计时仍继续、
     到点照常跳集；`clearSkipState()` 在换集 / reset 时重置全部状态。
   - `activity_video.xml` 的 `@id/hintBar`（`hintText` + `hintAction1/2/3`，默认 gone，
     三按钮 nextFocus 左右环绕、上下自环）；`VideoActivity.showHint()` 按类型设置文案、
     标签（`setTag` 存 action）与默认焦点（**片头、片尾都给第 1 个按钮**，片尾即
     「立刻跳转」）；焦点请求必须 `hintBar.post(...)` 延迟执行，`setVisibility` 后同步
     `requestFocus()` 会被框架默认焦点（第一个 focusable 子 View）抢走；
     `dispatchKeyEvent` 在提示可见时把方向键 / OK 交给系统做焦点与点击，BACK 关提示。
   - 三组 leanback `strings.xml` 的 `play_ending_countdown` 与 `hint_*` 七个字符串。
     README 首页功能清单第 5 项必须保留。
8. 网盘 MKV 可快进 + EAC3/AC3/DTS 软解（上游没有的行为）
   - `ExoMediaSourceFactory.createDefaultExtractorsFactory()` 对 HTTP 源默认传
     `FLAG_DEFER_SEEK_FOR_CUES`（起播不读文件尾 cues，避免弱网卡成静态图）；
     `PlayerManager.reloadAt()` 在当前项不可 seek 时才重载并打开 cues，且保持到换片，
     之后该视频走普通 seek。改动这两个文件时不要整文件回退。
   - 音频软解：`app/src/main/java/androidx/media3/decoder/ffmpeg/` 下 6 个类是仓库自己维护的
     （AAR 只带 so、`classes.jar` 是空的），签名必须匹配 `libffmpegJNI.so` 的
     `JNI_OnLoad` 注册表（9 参 `ffmpegInitialize`、8 参 `ffmpegDecode`，另有 13/5 个
     无条件注册的 Video/DolbyVision 方法类）。`app/proguard-rules.pro` 里的
     `-keep class androidx.media3.decoder.ffmpeg.** { *; }` 不能删，否则 R8 会裁掉这些类。
   - 曾尝试自动切 MPV 运行模块，但官方 1.1.3 模块与本宿主 API 不匹配
     （`ClassNotFoundException: is.xyz.mpv.MPVLib$Stream`）会崩溃，相关代码已移除。
     不要再添加自动切 MPV。

## 同步步骤

1. 运行 `Sync upstream`；若为绿且触发构建，检查 `Build Leanback APK` 结果即可。
2. 若出现冲突 issue：本地合并后按上面清单逐项保留自定义行为，再 push 回 `fongmi`。
3. 合并后若 `gradle/libs.versions.toml` 变化，按下一节确认 AAR 是否要刷新。

## 刷新预编译 AAR

1. 通过 `https://api.github.com/repos/FongMi/TV/forks?sort=newest` / `sort=stargazers` 找提交了 `app/libs/lib-*.aar` 的镜像 fork，下载全部 `*.aar`。
2. 校验关键符号：
   - `lib-common-release.aar` 含 `androidx/media3/common/util/TrackSelectionUtil`
   - `lib-mpvplayer-release.aar` 含 `setAudioFilterListener`
   - 新增 API 是否存在，例如 `addMotionInterpolationListener`、`setMotionInterpolationFps`
3. 上传到本仓库 Release `aar`（同名资产覆盖），再触发构建。
4. 若新 AAR 提供了原生运动补偿 API，可移除 `MpvMotionSupport` 的反射路径，改用原生方法。

## 签名

- CI 优先使用仓库 Secrets：`SIGNING_KEYSTORE`（keystore 的 Base64）与 `SIGNING_STORE_PASSWORD`；缺失时才临时生成并给出警告。
- 固定签名后，自建版本之间可直接覆盖升级；从更早的临时签名版本切换仍需卸载一次，官方版始终需要先卸载。
- 本地备份（当前机器）：`%USERPROFILE%\.config\fongmi\keystore.jks`，口令在同目录 `keystore.properties`（alias `tv`）。旧路径 `d:\documents\trae\fongmi\signing\fongmi-tv-release.jks` 已不存在。丢失后无法再签出可覆盖升级的版本。
- 验证方式：`keytool -list -v` 得到的证书 SHA256 应与 APK 签名块中的证书 SHA256 一致。

## 版本与发布

- 版本号规则：`<上游版本>-<两位自然数>`，序号从 `01` 起，**每成功构建一次递增 1**，
  例 `5.8.7-01`、`5.8.7-02`、`5.8.7-03`……`5.8.7-11`；上游升级后序号自动从 `01` 重算。
  **必须补零到两位**：GitHub 的 Release 列表按 tag 名排序，不补零时 `5.8.7-9`
  会排在 `5.8.7-11` 前面（`'9' > '1'`），最新Release 反而夹在中间。历史 `-1`…`-9`
  已重命名为 `-01`…`-09`，旧单数字 tag 与下载链接不再有效。
  `Compute version` 用 `printf "%s-%02d"` 生成版本号，并用 `10#` 强制十进制解析
  （否则 bash 把 `08` / `09` 当非法八进制）；两位格式可正确排序到 `-99`。
- 单一来源：`gradle.properties` 的 `tvBaseVersion`；`app/build.gradle` 的
  `versionName` 优先取 CI 注入的 `TV_VERSION_NAME`，本地构建回落到 `tvBaseVersion`。
  `versionCode` 跟随上游（当前 587），由同步工作流自动维护，保证同签名可直接覆盖安装。
- `build-tv.yml` 的 `Compute version` 用 `git ls-remote --tags` 找最大序号 +1；
  `Publish release` 会 `gh release create "$VERSION" --target "$GITHUB_SHA"` 创建
  **新 tag 与新 Release**（tag 指向当次 commit），附两个 ABI 的 APK。
- 仓库**不维护 `leanback-latest` 之类的滚动别名**：那种做法会让 tag / target_commitish /
  published_at 一直停在首次创建的 commit，页面看起来没有更新，也无法回溯版本。
  已发布的历史版本不覆盖，下载链接一律写具体版本号 `releases/download/5.8.7-NN/...`。
- Release 说明必须包含**本次变动内容**：`Publish release` 用 `gh api
  repos/$GITHUB_REPOSITORY/compare/$PREV...$GITHUB_SHA` 取相对上一个版本 tag 的
  提交列表（最多 20 条，格式 `- 提交标题 (短 SHA)`），并附
  `https://github.com/$GITHUB_REPOSITORY/compare/$PREV...$GITHUB_SHA` 差异链接作为兜底；
  首个版本没有 PREV，改为附 commit 链接。`Compute version` 同时输出 `prev`。
- **逐版差集不够用**：跨版本升级时只看最新 Release 会漏掉前一两版的功能修复
  （例：片尾修复在 `5.8.7-07`，`5.8.7-08` 只有 CI 提交，页面上看不到该修复）。
  因此 `Compute version` 还输出 `recent_base`（倒数第 3 个已发布版本 tag），
  `Publish release` 额外生成「近期功能变更」累计视图：取
  `compare/$RECENT_BASE...$GITHUB_SHA` 的提交，过滤 `ci/build/chore/docs/merge/revert/test`
  前缀，最多 15 条，并附累计差异链接。两段内容都要保留。
- 其余说明字段：commit、构建时间（**北京时间 UTC+8**）、versionName/versionCode、
  资产清单；**不要写签名信息**（签名细节放在本文件的「签名」章节，不进发布说明）。
- 上游升级时 `sync-upstream.yml` 的 `Sync version metadata` 会自动读取上游
  `versionName` / `versionCode` 并更新上述两处，**不要手工补号**。
- **无代码变更不发布新版**（用户明确要求）：`build-tv.yml` 的 `push.paths` 只列
  真正影响 APK 的路径：`app/**`、`build.gradle`、`settings.gradle`、
  `gradle/libs.versions.toml`、`buildSrc/**`，以及参与构建的模块
  `catvod/**`、`chaquo/**`、`nodejs/**`、`quickjs/**`、`thunder/**`、
  `hook/**`、`tvbus/**`、`runtime/**`。改 `.github/workflows/**`、
  `.trae/skills/**`、`README.md`、`gradle.properties`（版本基准）、`website/**`、
  `scripts/**` 都**不触发构建**；`workflow_dispatch` 保留，确实需要时手动发版。
- `sync-upstream.yml` 的 `Trigger build` 用
  `git diff --name-only "$FORK_SHA" HEAD` 判断合并净变化是否含上述代码路径，
  只有含才 `gh workflow run build-tv.yml`。`Merge upstream` 输出 `fork_sha`。
  注意：用 `GITHUB_TOKEN` 推送不会触发 push 事件，这条显式 dispatch **仍必须保留**。
- 极端情况：上游升版但完全没有 `app/**` 变化时不会自动发版，需手动 dispatch 一次。

## 验证

- `Build Leanback APK` 为绿，出现新的 `5.8.7-NN` Release：tag 指向当次 commit，
  两个 APK 资产齐全，说明里的构建时间为北京时间。
- 安装后检查：标题下分辨率、控制栏选集按钮、详情页多排选集、搜索页左侧竖排站点、mpv 播放设置中的运动补偿。
- 运动补偿前提：设备支持 Vulkan 1.2；面板显示的目标帧率不高于实际刷新率。
- 可在 APK 的 dex 中检查 `playbackProperties`、`setStringOptionOrProperty` 是否存在，确认混淆保留生效。

## 常见失败

- `platforms;android-37` 找不到：runner 预装的是 `android-37.0/37.1/37.2`，工作流已软链为 `android-37`；不要降级 compileSdk（依赖要求 37）。
- `verifyLeanbackReleaseMpvNative` 失败：AAR 的 `libmpv.so` 未使用统一 `libffmpeg.so`，应换 AAR；临时 `-x` 只能用于排查，不要用于发布。
- `isMpvInitialized()` 非 public：外部包只能用 `MpvPlayer.isAvailable()`。
- 反射在 release 版失效：检查 `proguard-rules.pro` 的 keep 规则是否被上游覆盖。
- 同步后 push 未触发构建：执行 `gh workflow run build-tv.yml --ref fongmi`。
- `Trigger build` 报 `HTTP 404: workflow build-tv.yml not found on the default branch`，或建 issue 报
  `Resource not accessible by integration`：`Fetch upstream` 添加了上游 remote 后，`gh` 会把默认仓库
  解析成 `FongMi/TV`。所有 `gh` 写操作（`gh workflow run`、`gh issue create`）**必须**带
  `--repo "$GITHUB_REPOSITORY"`。
- 同步卡在 `Verify custom patches` 且报「新 AAR 类泄漏」：上游演进插帧 API 时会新增引用
  （例：`FfmpegMotionInterpolationController` 取代旧的 `FfmpegMotionRenderersFactory`）。
  处理方式：上游新增的孤儿面板 / 布局加进 `PROTECTED`（fork 里不存在的文件会走 `git rm`），
  仅在既有文件里新增 import + 委托 getter 的，在 `Merge upstream` 的 Python 剥离段
  `TARGETS` 里维护并删除；**不要整文件回退** `ExoPlayerEngine` / `PlayerManager`，
  会丢上游无关修复。改完务必用
  `grep -rE 'FfmpegMotionRenderersFactory|androidx\.media3\.decoder\.ffmpeg' app/src --exclude-dir=ffmpeg`
  确认无残留（`--exclude-dir=ffmpeg` 是为了放过本仓库自己维护的
  `app/src/main/java/androidx/media3/decoder/ffmpeg/`）。
