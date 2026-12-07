# FongMi TV Fork 交接报告

> 首次生成：2026-11-29 22:10（北京时间）；最近更新：2026-12-07（改为手动 REA 同步 + 本地编译）
> 目的：把本 fork 的现状、改动、未解决问题与全部证据链交给下一个接手的人/AI，避免重复踩坑。

---

## 0. 当前状态（2026-12-07）

> 新前提（用户确认）：**不再自动同步上游，也不再依赖 GitHub Actions 构建**；改为手动、定期用 REA 逆向官方 APK/AAR，再本地编译 APK。

| 项 | 状态 |
|---|---|
| 盒子版本 | `5.8.7-19`（versionCode 587），已覆盖安装，数据保留 |
| 当前发布 | [`6.0.0`](https://github.com/ricky0829/TV/releases/tag/6.0.0)（versionCode 600），架构升级版；APK 由本机构建 |
| CI | `sync-upstream` / `build-tv` / `sign-runtime` 三个 fork 专用 workflow 已删除；仅保留上游 `pages.yml` 与 `FUNDING.yml` |
| 基线 | `app/` 等仍是 5.8.7 精确树；5.9.2 自动合并已回退 |
| 上游同步 | 已停止自动同步；改为手动定期 REA + 按 `.trae/skills/fongmi-tv-upstream-sync/SKILL.md` 合并 |
| 签名 | 持久签名未变；本机 `%USERPROFILE%\.config\fongmi\keystore.jks` |
| 本地环境 | **已配置完成**：JDK 21 + Android SDK 37.2/build-tools 37.0.0/NDK 28.2 + Gradle 9.7.1 + 17 个 media3 AAR；`assembleLeanbackRelease` 可本地执行 |
| REA | **已配置完成**：`rea-agents 7.0.0` + Ghidra 12.2 + jadx-headless MCP jar + jadx/apktool；见 §2.3 |
| 新增改动 | 选集网格自适应宽度/换行；选集标题去掉 `【…】`；移除 hook/tvbus 预编译 AAR，改为源码模块 |

**2026-12-07 改动明细**

1. 删除 `.github/workflows/sync-upstream.yml`、`build-tv.yml`、`sign-runtime.yml`；不再自动同步、自动发版、自动重签运行模块。
2. 本机安装并验证编译链：JDK 21、Android SDK（platform-tools、build-tools 37.0.0、platforms 37.2、NDK 28.2）、Gradle 9.7.1；`local.properties` 写入 SDK 路径与持久签名。
3. `app/libs/hook-release.aar`、`tvbus-release.aar` 删除，`settings.gradle` 改为 `:hook` / `:tvbus` 源码模块，`app/build.gradle` 改为 project 依赖。
4. 配置并验证 REA：`%APPDATA%\Trae CN\User\mcp.json` 指向 `rea-agents 7.0.0`、Ghidra 12.2、`jadx-headless-mcp-0.8.0-all.jar`；可用 `rea analyze` / `decompile` / `decode-android-resources` 分析官方 APK。
5. 审计预编译 AAR：`lib-decoder-ffmpeg-release.aar` 与 `quickjs/libs/runtime-release.aar` 是 native-only（`classes.jar` 为空），但都承载真实 `.so`，不能删；其余 17 个 media3 AAR 都有类。`lib-exoplayer` 里的 libass/EndTrim 空壳类来自上游逆向 AAR，需按 T1 补 Java 实现，不能直接删。
6. 版本规则改为独立 `X.Y.Z`，本次架构升级发布 `6.0.0`（`versionCode=600`），README 同步重写。

**上游 / AAR 结论**：FongMi 只开源 App 层；定制 media3（17 个 AAR）源码不公开，Release 只发 APK/module，不提供 AAR。公开镜像也是同一批逆向 AAR，没有 5.9.x。详见 `docs/upstream-closed-source-map.md`。因此以 5.8.7 为内核基线独立维护（当前 6.0.0），不再追 5.9.x；如要补 ASS/双字幕等，按该文档 T1/T2 路线做，REA 可辅助分析 `.so`/dex，但不是 APK→AAR 生成器。

---

## 1. 基本信息

| 项 | 值 |
|---|---|
| 上游 | https://github.com/FongMi/TV （分支 `fongmi`） |
| Fork | https://github.com/ricky0829/TV （分支 `fongmi`，默认分支） |
| 本地克隆 | `G:/documents/project/dangbeios/fork-TV` |
| 当前 HEAD | `6.0.0` 发布提交（tag `6.0.0`，2026-12-07；后续文档提交在其之后） |
| 包名 | `com.fongmi.android.tv` |
| 当前版本 | `versionName=6.0.0`，`versionCode=600`（盒子仍装 5.8.7-19，需手动覆盖升级） |
| 签名 | `CN=FongMi TV Build`，证书 SHA-256 `584146977b297814951324e07be663f8178a4e75845d75b2478bf1d7793a45b3`（持久签名；本机 `%USERPROFILE%\.config\fongmi\keystore.jks` + `keystore.properties`） |
| 测试设备 | 当贝 H3（`DBBOXH3`，Android 11），adb `192.168.1.12:5555`，应用 uid `10096` |
| 设备脚本 | `G:/documents/project/dangbeios/tools/adb.sh`（自动 connect）、`rootx.sh`（root shell） |

**代码基线说明（很重要）**：`app/`、`gradle.properties`、`gradle/libs.versions.toml` 目前是 **5.8.7 的精确树**（`3c8996c1f`），
上游 5.9.0 的代码已全部回退，因为当前能拿到的预编译 media3 AAR 无法编译 5.9.0（见 §6）。
CI/文档、搜索页修复、seek 修复是在这个基线上重新叠加的。

---

## 2. 构建、REA 与发布

### 2.1 本地构建（2026-12-07 起）

三个 fork 专用 workflow 已删除（`sync-upstream` / `build-tv` / `sign-runtime`）；只保留上游的 `pages.yml`（网站）和 `FUNDING.yml`。以后所有 APK 都在本机构建。

```powershell
$env:JAVA_TOOL_OPTIONS="-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890"
$env:ANDROID_HOME="C:\Users\Administrator\AppData\Local\Android\Sdk"
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
$env:TV_VERSION_NAME="6.0.0"   # 可选；不设时回落到 tvVersionName
& "$env:USERPROFILE\.gradle\gradle-9.7.1\bin\gradle.bat" --no-daemon assembleLeanbackRelease
```

产物：`app/build/outputs/apk/leanback/release/leanback-arm64_v8a.apk`、`leanback-armeabi_v7a.apk`。

环境明细：

| 项 | 路径/版本 |
|---|---|
| JDK | `C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot`；Gradle 按 `gradle/gradle-daemon-jvm.properties` 自动使用 JetBrains JDK 21，系统默认 JDK 25 只作 launcher |
| Android SDK | `C:\Users\Administrator\AppData\Local\Android\Sdk` |
| SDK 组件 | `platform-tools`、`build-tools;37.0.0`（AGP 另装 36.0.0）、`platforms;android-37.2`（另装 37.0）、`ndk;28.2.13676358` |
| compileSdk 别名 | `platforms\android-37` → `android-37.2` 的 junction（AGP 找 `android-37`） |
| Gradle | `%USERPROFILE%\.gradle\gradle-9.7.1`（wrapper 下载站被墙，直接用解压版） |
| 签名 | `local.properties` 指向 `C:/Users/Administrator/.config/fongmi/keystore.jks`，alias `tv` |
| AAR | `app/libs/lib-*.aar`（17 个 media3 AAR，来自本仓库 `aar` Release；hook/tvbus 已改为源码模块） |
| 代理 | `127.0.0.1:7890`；Gradle 依赖和 GitHub Release 大文件都需要 |

`gradlew.bat` 现在也可用：Gradle 9.7.1 已预置到 `%USERPROFILE%\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv`，不会再访问 `services.gradle.org`。

### 2.2 版本规则（2026-12-07 起独立版本）

- 格式 `X.Y.Z`：小改动 +Z，功能更新 +Y，架构升级 +X。
- 当前 `6.0.0`（架构升级），`versionCode=600`；`versionCode` 与版本号对应，保持递增，保证同签名覆盖安装。
- 版本号来源：`gradle.properties` 的 `tvVersionName` / `tvVersionCode`；不再跟随上游，也不再补零/加后缀。
- 需要临时覆盖时构建前设 `TV_VERSION_NAME`；不设则用 `tvVersionName`。
- 手动创建 tag + Release；不再维护 `leanback-latest` 滚动别名，也不恢复自动发布。

### 2.3 REA 环境与用法

| 项 | 值 |
|---|---|
| REA | `rea-agents 7.0.0`（`%APPDATA%\npm\node_modules\rea-agents`） |
| 配置 | `%APPDATA%\Trae CN\User\mcp.json` → `rea` server |
| Ghidra | `C:\tools\ghidra_12.2_PUBLIC`（REA 自动调用 `analyzeHeadless`） |
| JADX | `C:\Users\Administrator\.local\share\rea\android\jadx-headless-mcp-0.8.0-all.jar` |
| 其他 | 仓库 `tools/jadx`、`tools/apktool.jar`、`scripts/audit/inspect_apk.py` |

重装（备查）：`npm install -g rea-agents@7.0.0`；Ghidra 12.2 解压到 `C:\tools\ghidra_12.2_PUBLIC`；`mcp.json` 的 `env` 指向 Ghidra、JDK 与 `jadx-headless-mcp-0.8.0-all.jar`。

常用命令：

```powershell
# REA CLI（也可在 Trae 中直接用 mcp_rea_* 工具）
rea analyze <apk-or-so>
rea decode-android-resources <apk>
rea inspect-android-package <apk>
rea decompile <apk> --class <fqcn>

# AAR 类数/so 清单审计
python scripts/audit/inspect_apk.py aar app/libs
python scripts/audit/inspect_apk.py dex <apk> <apk>
```

手动同步流程见 `.trae/skills/fongmi-tv-upstream-sync/SKILL.md`：抓上游 → REA 对照 → 按自定义清单合并 → 本地编译 → adb 覆盖安装。

### 2.4 预编译 AAR 事实（清理时勿误删）

- `app/build.gradle` 用 `fileTree(dir: "libs", include: ["*.aar"])` 引入 `app/libs` 下全部 AAR；AAR 不是 Maven 依赖。
- `lib-decoder-ffmpeg-release.aar`：`classes.jar` 只有 MANIFEST，33MB 全是 `jni/*/libffmpeg*.so`；Java 层是仓库自维护的 `androidx/media3/decoder/ffmpeg/`。删掉 AAR 会丢软解 .so。
- `quickjs/libs/runtime-release.aar`：同样 native-only，只有 `libquickjs-wrapper.so`；Java 绑定在 `quickjs/libs/wrapper-java.jar`，仅 runtime 模块使用。
- `lib-exoplayer-release.aar` 的 libass / `EndTrimMediaSource` 等空壳类来自上游逆向 AAR；要替换必须先按 `docs/upstream-closed-source-map.md` 的 T1 补出真实 Java 实现，不能直接删。
- `app/libs/hook-release.aar`、`tvbus-release.aar` 已删除；对应 `:hook`、`:tvbus` 源码模块已加入 `settings.gradle`。

---

## 3. 与上游的差异清单（自定义改动）

完整维护清单在 `.trae/skills/fongmi-tv-upstream-sync/SKILL.md`；自动同步/守卫已删除，合并后必须本地编译验证。摘要：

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

APK 归档：`G:/documents/project/dangbeios/report/apk/fongmi-6.0.0-arm64_v8a.apk`、`fongmi-6.0.0-armeabi_v7a.apk`（历史 `5.8.7-18/19`、`-14/-15` 也保留）；`6.0.0` 由本机构建，盒子仍装 `5.8.7-19`。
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
- 运行时模块还有硬约束：`RuntimeModule.verifyPackage` 要求模块与宿主**同签名**（官方模块直接 adb install 会报 `Invalid runtime signer`）。当时用临时 CI 重签解决了签名问题，但**没有解决 API 不匹配**；该 workflow 已删除。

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
- 自动同步 workflow 已删除，不会再出现「合并后编译失败」的静默状态；改为手动评估后再合并。
- 现阶段策略：**停留在 5.8.7**。需要新版时先用 REA 对照官方 APK，确认新 API 是否有替代/可补，再决定是否升级；5.9.x 必须先解决 AAR 缺口（见 `docs/upstream-closed-source-map.md`）。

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
2. **`versionCode` 必须递增**（6.0.0=600）；同签名、新 code 才能覆盖旧版，不要回退到 587。
3. **纯文档改动不要构建发版**；只有 `app/**` 等影响 APK 的代码改动才值得出新版本。
4. 版本号按独立 `X.Y.Z` 规则递增，并创建**新 tag + 新 Release**。
5. 手动发版时 `gh` 命令必须带 `--repo ricky0829/TV`（仓库存在 `upstream` remote，否则会解析到 `FongMi/TV`）。
6. 运行时模块必须与宿主同签名；不要直接安装官方模块。
7. 本机 `~/.gitconfig` 里 GitHub 代理指向已失效的 `127.0.0.1:17890`；可用代理是 `127.0.0.1:7890`，命令里用 `-c 'http.https://github.com.proxy=http://127.0.0.1:7890'` 覆盖，不要改用户全局配置。
8. adb 脚本：`tools/adb.sh`（自动 connect）、`tools/rootx.sh`（root）；`adb push/pull` 远端路径要加 `MSYS_NO_PATHCONV=1`。
9. 盒子上不要代替用户做界面操作（用户明确要求）；只做安装/只读核对。
10. **本地已可编译**：JDK 21 + Android SDK + 17 个 media3 AAR + 签名都已就绪，命令见 §2.1；改完先本地 `assembleLeanbackRelease`，不要再依赖 Actions。
11. 盒子用的是网络 adb：`C:\Users\Administrator\AppData\Local\Android\Sdk\platform-tools\adb.exe connect 192.168.1.12:5555`。每次 shell 调用都要重新 connect（daemon 会被回收），所以「抓日志 + 注入按键」必须写在同一条命令里。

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

**构建 / REA / 规则**

```
.trae/skills/fongmi-tv-upstream-sync/SKILL.md  # 手动同步清单、REA 用法、本地构建
docs/upstream-closed-source-map.md             # 闭源 AAR/native 图谱与 T0–T3 方案
scripts/audit/inspect_apk.py                   # APK dex / AAR 类数审计
app/libs/lib-*.aar                             # 17 个预编译 media3 AAR（gitignore）
```

**常用命令**

```powershell
# 本地构建（详见 §2.1）
& "$env:USERPROFILE\.gradle\gradle-9.7.1\bin\gradle.bat" --no-daemon assembleLeanbackRelease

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
3. **不要恢复自动同步/自动构建**：三个 fork workflow 已删除；`6.0.0` 是独立维护后的第一个架构版本。
4. 确需新版时：手动 `git fetch upstream fongmi`，用 REA 对照官方 APK，按 §3 清单逐项保留自定义行为，再本地编译、安装验证；5.9.x 必须先解决 AAR 缺口（见 `docs/upstream-closed-source-map.md`）。
5. 每次改动 media3 相关文件后，先用 `python scripts/audit/inspect_apk.py dex <apk>` 确认 `androidx/media3/decoder/ffmpeg` 类仍在包里，防 R8 裁掉软解类。

---

*报告结束。所有结论均可由 §5 中的命令与日志复现；未验证的部分已显式标注。*
