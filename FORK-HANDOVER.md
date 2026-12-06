# FongMi TV Fork 交接报告

> 首次生成：2026-11-29 22:10（北京时间）；最近更新：2026-12-06（5.8.7-19，停止自动 Action）
> 目的：把本 fork 的现状、改动、未解决问题与全部证据链交给下一个接手的人/AI，避免重复踩坑。

---

## 0. 当前状态（2026-12-06，5.8.7-19）

> 用户确认：当前版本足够使用；**所有 GitHub Actions 已手动停用**，以后只在有重大更新时再动。

| 项 | 状态 |
|---|---|
| 盒子版本 | `5.8.7-19`（versionCode 587），已覆盖安装，数据保留 |
| CI | 最后一次成功构建 Run #43；4 个 workflow 均 `disabled_manually`（build-tv / pages / sign-runtime / sync-upstream） |
| 基线 | `app/` 等仍是 5.8.7 精确树；5.9.2 自动合并已回退 |
| 上游同步 | 已停止自动同步；只建议手动 cherry-pick App 层改动 |
| 签名 | 持久签名未变；本机已恢复 `keystore.jks`，见 §1 |
| 本地环境 | JDK 21 已装；Android SDK 尚未安装，本地构建未启用 |
| 新增改动 | 选集网格自适应宽度/换行；选集标题去掉 `【…】`（含播放页副标题）；同步工作流 AAR 基线守卫 |

**2026-12-06 改动明细**

1. 回退了 12-06 自动合并进来的 5.9.2：预编译 AAR 缺 `SubtitleFontFile`、`MpvPlayer.VideoOutputOption` 等类，无法编译；`sync-upstream.yml` 增加“上游版本 != `tvBaseVersion` 就跳过”的守卫。
2. 详情页选集网格：按标题实测宽度自适应（120dp ~ 网格宽度 1/5），每行至少 5 集，超长标题换行而非截断。
3. `Episode.getDisplayName()` 去掉中文方括号 `【…】`，用于选集网格和播放页副标题；文件大小 `[1011.1MB]` 和文件名保留。
4. 签名私钥已从 GitHub Secrets 加密导出并验证（证书 SHA-256 与盒子一致），本机路径 `%USERPROFILE%\.config\fongmi\keystore.jks`，口令在同目录 `keystore.properties`。
5. GitHub 凭据已持久化到 `%USERPROFILE%\.config\git\github-credentials`，仓库本地 `credential.helper=store`，以后 push 不再需要重复授权。

**上游 / AAR 结论**：FongMi 只开源 App 层；定制 media3（17 个 AAR）源码不公开，Release 只发 APK/module，不提供 AAR。公开镜像也是同一批逆向 AAR，没有 5.9.x。详见 `docs/upstream-closed-source-map.md`。因此不建议再追 5.9.x；如要补 ASS/双字幕等，按该文档 T1/T2 路线做，REA 可辅助分析 `.so`/dex，但不是 APK→AAR 生成器。

---

## 1. 基本信息

| 项 | 值 |
|---|---|
| 上游 | https://github.com/FongMi/TV （分支 `fongmi`） |
| Fork | https://github.com/ricky0829/TV （分支 `fongmi`，默认分支） |
| 本地克隆 | `G:/documents/project/dangbeios/fork-TV` |
| 当前 HEAD | `fe4e8641a`（2026-12-06；以 `origin/fongmi` 为准） |
| 包名 | `com.fongmi.android.tv` |
| 当前版本 | `versionName=5.8.7-19`，`versionCode=587` |
| 签名 | `CN=FongMi TV Build`，证书 SHA-256 `584146977b297814951324e07be663f8178a4e75845d75b2478bf1d7793a45b3`（持久签名；CI 用仓库 Secrets，本机备份 `%USERPROFILE%\.config\fongmi\keystore.jks` + `keystore.properties`） |
| 测试设备 | 当贝 H3（`DBBOXH3`，Android 11），adb `192.168.1.12:5555`，应用 uid `10096` |
| 设备脚本 | `G:/documents/project/dangbeios/tools/adb.sh`（自动 connect）、`rootx.sh`（root shell） |

**代码基线说明（很重要）**：`app/`、`gradle.properties`、`gradle/libs.versions.toml` 目前是 **5.8.7 的精确树**（`3c8996c1f`），
上游 5.9.0 的代码已全部回退，因为当前能拿到的预编译 media3 AAR 无法编译 5.9.0（见 §6）。
CI/文档、搜索页修复、seek 修复是在这个基线上重新叠加的。

---

## 2. 构建与发布流水线

仓库有 4 个 workflow；**2026-12-06 起全部为 `disabled_manually`**（自动同步/构建已停止，需要时在 Actions 页面手动 Enable）：

| Workflow | 触发 | 作用 |
|---|---|---|
| `build-tv.yml` | push 到 `fongmi`（仅代码路径）/ 手动 | 下载 `aar` Release 的全部 AAR → Gradle 构建 leanback APK → 发布版本化 Release |
| `sync-upstream.yml` | 每天 03:23（北京）+ 手动 | 合并 `FongMi/TV@fongmi`，保护自定义文件，校验补丁，必要时触发构建 |
| `sign-runtime.yml` | 手动 | 用持久签名重签官方 MPV 运行模块，发布到 `runtime` Release |
| `pages.yml` | push | 项目主页（与本 fork 功能无关） |

### 2.1 版本规则（用户明确要求）

- 格式 `<上游版本>-<两位序号>`，例 `5.8.7-13`、`5.8.7-14`；**补零到 2 位**，否则 GitHub 按 tag 名字典序排序会把 `-9` 排到 `-11` 前面。
- 每成功构建一次 +1；首个版本从 `-01` 起。
- 上游升级改 `gradle.properties` 的 `tvBaseVersion`，序号自动从 1 重算。
- `versionCode` 恒为上游值（当前 587），保证同签名可覆盖安装。
- **每个版本一个独立 tag + Release，tag 指向当次 commit**；不再维护 `leanback-latest` 滚动别名。
- Release 说明必须含：本次变动（compare 上一版）+ 近期功能变更（累计）+ 北京时间构建时间 + 资产清单；**不写签名信息**。
- **纯 CI/文档/规则改动不得发版**：`build-tv.yml` 的 `push.paths` 只列真正影响 APK 的路径（`app/**`、`build.gradle`、`settings.gradle`、`gradle/libs.versions.toml`、`buildSrc/**`、`catvod/**`、`chaquo/**`、`nodejs/**`、`quickjs/**`、`thunder/**`、`hook/**`、`tvbus/**`、`runtime/**`）。

> 历史坑：`push.paths` 曾漏掉 `catvod/chaquo/...`，导致只改这些模块时静默不构建。

### 2.2 构建环境要点

- AAR 不是 Maven 依赖，全部来自本仓库 `aar` Release（19 个 `lib-*-release.aar`），CI 用 `gh release download aar` 拉到 `app/libs`，`app/build.gradle` 用 `fileTree` 引入。
- 签名：Secrets `SIGNING_KEYSTORE`（base64 JKS）、`SIGNING_STORE_PASSWORD`；alias `tv`，key password 同 store password。
- `gh` 在 fork 里会因存在 `upstream` remote 把默认仓库解析成 `FongMi/TV`，所有 `gh issue create` / `gh workflow run` **必须加 `--repo "$GITHUB_REPOSITORY"`**，否则 404 或 `Resource not accessible by integration`。
- 用 `GITHUB_TOKEN` 推送不会触发 `push` 事件，所以同步工作流必须显式 `gh workflow run build-tv.yml`。

---

## 3. 与上游的差异清单（自定义改动）

完整维护清单在 `.trae/skills/fongmi-tv-upstream-sync/SKILL.md`，`sync-upstream.yml` 有 26 条字面量守卫。摘要：

| # | 改动 | 关键文件 |
|---|---|---|
| 1 | 播放页标题下恢复分辨率显示 | `app/src/leanback/.../VideoActivity.java` |
| 2 | 控制栏「选集」按钮 + 播放中选集弹窗 | `view_control_vod_action.xml`、`VideoActivity`、`EpisodeDialog` |
| 3 | 详情页选集自适应网格（每行至少 5 集，超长换行不截断；标题去掉 `【…】`） | `VideoActivity.setEpisodeRecyclerView()`、`EpisodeAdapter.adaptive()`/`getDisplayName()`、`SpaceItemDecoration.adaptive()` |
| 4 | 搜索结果页站点左侧竖排（左键可回站点列） | `activity_collect.xml`、`CollectFragment`、`CollectActivity` |
| 5 | MPV 运动补偿兼容层（反射） | `MpvMotionSupport`、`MpvUtil`、`MpvMotionSettingPanel`、proguard |
| 6 | 片尾自动跳集（AAR `EndTrimMediaSource` 是空壳，改由 Java 兜底） | `ExoPlayerEngine.isEndingManaged()` |
| 7 | 片头/片尾可操作提示（上游没有） | `VodPlaybackHost`、`VodPlaybackController`、`activity_video.xml`、`VideoActivity` |
| 8 | 网盘 MKV 可快进 + 内建 media3 ffmpeg 软解 EAC3/AC3/DTS（上游没有） | `ExoMediaSourceFactory`、`PlayerManager`、`androidx/media3/decoder/ffmpeg/*`、`proguard-rules.pro` |

README 首页只列了 1–5（用户要求只写面向用户的功能），6–8 记录在 skill 里。

### 3.1 第 7 项行为细节

- 片头：提示「已跳过片头」+ 取消跳过 / -10s / +10s；可连按，每次重置 8 秒超时；BACK 关闭。
- 片尾：提示「X 秒后将跳转下一集」+ 立刻跳转 / 10 秒后跳转 / 取消跳转；默认焦点在「立刻跳转」。
- 倒计时是 **wall-clock**（用户明确删除了「暂停冻结」的实现），片头提示必须等 `duration>0 && isPlayerPlaying()` 才显示。
- 焦点请求必须 `hintBar.post(...)`，`setVisibility` 后同步 `requestFocus()` 会被框架默认焦点抢走。

### 3.2 第 8 项行为细节

- `ExoMediaSourceFactory` 默认对 HTTP 源传 `FLAG_DEFER_SEEK_FOR_CUES`（起播不读文件尾 cues，避免弱网卡成静态图）；只有当前项不可 seek 时 `PlayerManager.reloadAt()` 才重载并打开 cues，且保持到换片为止（`5.8.7-17`）。
- 音频软解类由本仓库自己维护（`app/src/main/java/androidx/media3/decoder/ffmpeg/`），因为 AAR 只带 `.so` 不带类。方法签名必须与 `libffmpegJNI.so` 的 `JNI_OnLoad` 注册表一致，`proguard-rules.pro` 里对应的 `-keep` **不能删**（见 §5.1）。
- 曾尝试 `PlayerManager.maybeSwitchToMpvForUnsupportedAudio()`（不支持音频时自动切 MPV），**实测会崩溃**（见 §5.2），已在 `5.8.7-15` 完整移除，勿再添加。

---

## 4. 当前部署状态

| 项 | 值 |
|---|---|
| 设备版本 | `5.8.7-19`，`versionCode=587`，uid `10096`（覆盖安装，数据保留） |
| 安装方式 | 网络 adb（`adb connect 192.168.1.12:5555`）+ `adb install -r`，未卸载、未恢复数据 |
| 数据 | 网盘 cookies 哈希未变（夸克 `26b7f752…`、UC `39c77214…`、阿里 `6bd19142…`）；主配置 82 键、配置中心 31 键 |
| 运行 | 首页正常，无 FATAL；DTS-HD MA 5.1 MKV 有声；连续快进快退正常；选集标题显示 `[1011.1MB]李春天的春天01.mp4`，每行 5 集、方向键/滚动正常；播放页副标题已去掉 `【…】` |
| MPV 模块 | **已从盒子卸载**（一播放就崩，见 §5.2）；重签 APK 存档备用 |

APK 归档：`G:/documents/project/dangbeios/report/apk/fongmi-5.8.7-18-arm64.apk`、`fongmi-5.8.7-19-arm64.apk`（`-14`/`-15` 也保留）；`5.8.7-19` 由 Run #43 发布，盒子已安装。
模块归档：`G:/documents/project/dangbeios/report/apk/runtime-mpv-1.1.3-resigned-arm64.apk`

---

## 5. 未解决问题

### 5.1 部分网盘源 EAC3/DTS 无声（已解决，5.8.7-17）

**现象**：部分网盘片源无声音，音轨为 EAC3。用户确认 2.x 同一片源有声音。

**已确认的证据链**：

1. 盒子 `/vendor/etc/media_codecs*.xml` 只声明 `audio/flac`、`audio/mp4a-latm`、`audio/opus` → **没有 EAC3/AC3/DTS 的硬件解码器**。
2. 我们 APK 里 `libffmpegJNI.so`（1.27MB）与 `libffmpeg.so`（24.4MB）都在，但三个 dex 中 `androidx/media3/decoder/ffmpeg` 出现 **0 次**。
3. `lib-decoder-ffmpeg-release.aar` 的 `classes.jar` 只有 `META-INF/MANIFEST.MF` → **AAR 只带 so，不带 Java 类**。`ExoRenderersFactory` 的 `EXTENSION_RENDERER_MODE_ON` 反射加载失败后静默跳过。
4. 官方 5.8.8 / 5.9.0 APK 里有完整 57 个 `androidx/media3/decoder/ffmpeg/*` 类，但被 R8 混淆（引用 `w11`、`nb0` 等重命名类型），**不能直接抽出复用**。

**结论**：Exo 路径在盒子上无法解码 EAC3；必须引入软件解码。**已于 `5.8.7-17` 按方向 A 解决**（实现见下）。

**可选方向（按可行性排序，保留作历史记录）**：

- A. 用与 AAR 同源的 media3 源码编译 `lib-decoder-ffmpeg` 的 Java 部分（`FfmpegLibrary` / `FfmpegAudioDecoder` / `FfmpegAudioRenderer`），补进 `app/libs`；JNI 方法名已确认与 `libffmpegJNI.so` 的动态注册匹配（`ffmpegInitialize(String,byte[],boolean,int,int,int,int,int,int)`、`ffmpegDecode(J,ByteBuffer,int,int,long,SimpleDecoderOutputBuffer,ByteBuffer,int)I` 等）。
- B. 引入第三方 media3 ffmpeg 解码器（如 NextLib）并显式注册 `FfmpegAudioRenderer`；注意包名/JNI so 重名与 media3 1.8 兼容性。
- C. 自建 `MPV`/`IJK` 运行模块并保证与宿主同签名、同版本 API（见 5.2 的坑）。

**已落地的实现（5.8.7-17，commit `15836f0`）**：

- 新增 `app/src/main/java/androidx/media3/decoder/ffmpeg/`：`FfmpegLibrary`、`FfmpegAudioDecoder`、`FfmpegAudioRenderer`、`FfmpegDecoderException`、`FfmpegVideoDecoder`、`FfmpegDolbyVisionP7Converter`。
- `FfmpegVideoDecoder`（13 个 native）与 `FfmpegDolbyVisionP7Converter`（5 个 native）是 `JNI_OnLoad` 里**无条件** `RegisterNatives` 的类，缺一个整个 `libffmpegJNI.so` 就返回 0（加载失败）；`FfmpegAudioDecoder` 还要求存在 `growOutputBuffer(SimpleDecoderOutputBuffer,int,int)ByteBuffer`，否则同样失败。
- 音频 ABI 是 FongMi 私有版本：`ffmpegInitialize(String,byte[],boolean,int,int,int,int,int,int)` 共 9 参、`ffmpegDecode(J,ByteBuffer,int,int,long,SimpleDecoderOutputBuffer,ByteBuffer,int)` 共 8 参，与 androidx 公开源码的 5 参版本不同，**不能直接抄 upstream 源码**。这些签名是从 `.so` 的 `RegisterNatives` 表反汇编得到的。
- `proguard-rules.pro` 增加 `-keep class androidx.media3.decoder.ffmpeg.** { *; }`（R8 会裁掉只被反射/JNI 使用的类，删了音频必然再次无声）。
- 设备验证：`classes.dex` 内 5 个类名完好、`lib/arm64-v8a/libffmpegJNI.so` 在包内；DTS-HD MA 5.1 MKV 有声。盒子系统 `media_codecs*.xml` 无 `audio/dts*`、`audio/ac3`、`audio/eac3` 项，声音只能来自 ffmpeg 软解。

### 5.2 MPV 回退直接崩溃（未解决，属于 5.1 的临时方案失败）

**现象**：用户实测切 MPV 播放立即报错退出。

**logcat 证据（2026-11-29 21:52，盒子）**：

```
FATAL EXCEPTION: main
Caused by: java.lang.ClassNotFoundException: is.xyz.mpv.MPVLib$Stream
    at is.xyz.mpv.MPVLib.create(Native Method)
```

**补充分析**：

- 崩溃来自模块里的 `libplayer.so` 调 JNI `FindClass("is/xyz/mpv/MPVLib$Stream")`，但该 class 在模块 dex 中不存在（模块 dex 里 `is/xyz/mpv/*` 为 0 处），宿主 dex 也只有 1 处符号引用、没有定义。
- 即官方 `runtime-mpv-1.1.3` 与我们的 5.8.7 宿主**不是自洽的一套**：模块的 JNI 期望宿主/模块提供 `is.xyz.mpv.MPVLib` 系列类，而 5.8.7 的 mpv 集成用的是 `androidx.media3.mpvplayer`。
- 运行时模块还有硬约束：`RuntimeModule.verifyPackage` 要求模块与宿主**同签名**（官方模块直接 adb install 会报 `Invalid runtime signer`）。已用 `sign-runtime.yml` 重签解决签名问题，但**没有解决 API 不匹配**。

**结论**：MPV 方案在当前模块版本下不可用；`5.8.7-15` 已移除自动回退，并从盒子卸载了模块（否则用户在设置里手动选 MPV 也会崩）。要继续走 MPV 路线，必须找到与 5.8.7 宿主 API 匹配的模块版本（并重签），否则应回到 A/B。

### 5.3 网盘 MKV 不能快进（已解决，5.8.7-17 定型）

**根因（已实锤）**：反编译 `lib-extractor-release.aar` 的 `MatroskaExtractor`：

```
public static final int FLAG_DISABLE_SEEK_FOR_CUES = 1;
public static final int FLAG_DEFER_SEEK_FOR_CUES  = 1;   // 同值
```

置位时对 HTTP 源不读文件尾 cues，回调 `SeekMap.Unseekable`；上游 `ExoMediaSourceFactory` 恰好对 HTTP 传了它，于是 `isCurrentMediaItemSeekable()==false`，进度条不可拖。

**修复演进**：

- `5.8.7-14`：直接 `setMatroskaExtractorFlagsForHttpSources(0)`。可以拖动了，但 cues 在尾部的片源起播会先读尾部索引，弱网下卡成静态图。
- `5.8.7-16`：改成「起播延迟读 cues，seek 时重载并打开 cues」。但 `reloadAt()` 在 `finally` 里立刻复位开关，重载后也没有保持，导致每次 seek 都整段重载，手感差。
- `5.8.7-17`（定型）：起播仍延迟读 cues 保持快速起播；一旦 seek 触发重载，就把 cues 保持打开到换片为止，该视频随之变为可 seek，后续快进快退走普通 seek。实现见 `PlayerManager.reloadAt()` / `startMediaItem()`。

**验证**：用户实测连续快进快退正常；adb 注入左右方向键期间日志 `event=cuesReload` 出现 0 次。

### 5.4 上游同步的 AAR 断档（阻塞，未解决）

- 上游 5.8.8 / 5.8.9 / 5.9.0 引入 `DecodeSetting`、`EventIndex`、`SubtitleFontFile`、`MpvPlayer.VideoOutputOption` 等，本仓库 `aar` Release 的预编译 AAR 里没有 → 合并后约 90 处 `cannot find symbol`。
- 已检索公开镜像 fork：`gaisimeisi/FongMiTV` 的 AAR 与我们字节相同，其余更旧；`FongMi/Release` 只发 APK 不发 AAR。**目前无公开渠道拿到 5.9.0 配套 AAR**。
- 因此 `sync-upstream.yml` 现在会因 `Verify custom patches` 的「新 AAR 类泄漏」检查失败而中止（这是有意的保护），或者合并成功但编译失败。
- 现阶段策略：**停留在 5.8.7**，等配套 AAR 出现或自行编译 media3。

---

## 6. 已经试过并排除的方案（别重复）

| 方案 | 结果 |
|---|---|
| 直接把官方 APK 的 `androidx/media3/decoder/ffmpeg` 类抽出来用 | 类被 R8 混淆，引用 `w11`/`nb0` 等不存在类型，不可用 |
| 从镜像 fork 找新版 `lib-decoder-ffmpeg-release.aar` | 与我们的文件哈希相同，`classes.jar` 仍是空的 |
| 只回退 `ExoUtil` 到 `DefaultRenderersFactory` 让 5.9.0 编译 | MPV 侧仍报 `MpvMotionSettingPanel`/`MpvUtil` 缺类 |
| 直接 adb 安装官方 MPV 运行模块 | `Invalid runtime signer`（模块必须与宿主同签名） |
| 重签官方 MPV 模块后使用 | 签名通过，但 JNI `ClassNotFoundException: is.xyz.mpv.MPVLib$Stream` → 崩溃 |
| `git checkout <tree> -- .` 回退到 5.8.7 | 不会删除新版本独有文件，需再 `git rm` 掉 16 个（`Ocr.java` 等），否则编译失败 |

---

## 7. 交接红线（务必遵守）

1. **不要卸载应用**。当前签名固定，`pm install -r -d` 覆盖即可；若改签名必须先把 `/data/data` 与 `/sdcard/Android/data` 打包备份（网盘 cookies 是明文文件：`files/quarkdrvie_cookie`、`quark_ut`、`uc_ut`、`ali_oauth`、`aliyundrive_oauth` 等）。
2. **不要改 `versionCode`**（保持上游值），否则无法覆盖安装。
3. **纯文档/CI 改动不要发版**，按 §2.1 的路径过滤。
4. 新版本号必须补零两位，并创建**新 tag + 新 Release**。
5. `gh` 命令必须带 `--repo "$GITHUB_REPOSITORY"`。
6. 运行时模块必须与宿主同签名；不要直接安装官方模块。
7. 本机 `~/.gitconfig` 里 GitHub 代理指向已失效的 `127.0.0.1:17890`；可用代理是 `127.0.0.1:7890`，命令里用 `-c 'http.https://github.com.proxy=http://127.0.0.1:7890'` 覆盖，不要改用户全局配置。
8. adb 脚本：`tools/adb.sh`（自动 connect）、`tools/rootx.sh`（root）；`adb push/pull` 远端路径要加 `MSYS_NO_PATHCONV=1`。
9. 盒子上不要代替用户做界面操作（用户明确要求）；只做安装/只读核对。
10. 本机没有 JDK 21 / Android SDK / 签名 keystore，**无法本地编译**；改动只能 push 到 `fongmi` 触发 CI，再从 Release 下载 APK 安装。
11. 盒子用的是网络 adb：`C:\Users\RickDaddy\platform-tools\adb.exe connect 192.168.1.12:5555`。每次 shell 调用都要重新 connect（daemon 会被回收），所以「抓日志 + 注入按键」必须写在同一条命令里。

---

## 8. 关键文件与命令速查

**核心代码**

```
app/src/main/java/com/fongmi/android/tv/player/PlayerManager.java          # 引擎/轨道/回退
app/src/main/java/com/fongmi/android/tv/player/exo/ExoMediaSourceFactory.java  # 媒体源、Matroska flag
app/src/main/java/com/fongmi/android/tv/player/exo/ExoPlayerEngine.java    # 片尾托管判断
app/src/main/java/com/fongmi/android/tv/playback/vod/VodPlaybackController.java # 片头/片尾提示状态机
app/src/main/java/com/fongmi/android/tv/player/mpv/MpvPlayerEngine.java   # MPV 引擎（崩溃点）
app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java # TV 播放页
app/src/leanback/java/com/fongmi/android/tv/ui/fragment/CollectFragment.java # 搜索页网格
```

**CI/规则**

```
.github/workflows/build-tv.yml        # 构建 + 版本 + 发布
.github/workflows/sync-upstream.yml   # 同步 + 26 条守卫 + AAR 剥离
.github/workflows/sign-runtime.yml    # 重签运行模块
.trae/skills/fongmi-tv-upstream-sync/SKILL.md  # 自定义改动清单与踩坑
```

**常用命令**

```bash
# 构建结果
gh run list --repo ricky0829/TV --workflow build-tv.yml -L 3

# 手动发版
gh workflow run build-tv.yml --repo ricky0829/TV --ref fongmi

# 安装到盒子（同签名）
bash tools/adb.sh push <apk> /data/local/tmp/x.apk
bash tools/adb.sh shell "pm install -r -d /data/local/tmp/x.apk"

# 只读核对数据
bash tools/rootx.sh "cd /data/data/com.fongmi.android.tv && sha256sum files/quarkdrvie_cookie files/uc_ut files/ali_oauth"
```

---

## 9. 给下一位的建议顺序

1. 音频问题已按方向 A 解决（§5.1）：新增的 6 个 ffmpeg 类与 ProGuard keep 不要回退。
2. seek 已解决（§5.3）：再遇到不可 seek 的片源，先看 `event=cuesReload` 是否重复出现，再按容器类型兜底。
3. **不要恢复自动同步**：2026-12-06 已停用全部 workflow；用户确认 `5.8.7-19` 足够使用，非重大更新不跟进。
4. 确需新版时：先手动 cherry-pick 上游 App 层改动（按 §3 清单逐项保留自定义行为），再手动 Enable 并触发 `build-tv.yml`；5.9.x 必须先解决 AAR 缺口（见 `docs/upstream-closed-source-map.md`）。

---

*报告结束。所有结论均可由 §5 中的命令与日志复现；未验证的部分已显式标注。*
