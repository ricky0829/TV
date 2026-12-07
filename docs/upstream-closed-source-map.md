# 上游闭源依赖图谱与长期 Fork 方案

> 适用仓库：`fork-TV`（基于 FongMi/TV 5.8.7，仓库 `ricky0829/TV`）
> 盘点日期：2026-11-30
> 证据来源：本仓库 `aar` Release 的 19 个产物、`FongMi/Release` 的 `module`/`apk` 产物、官方 5.8.7 APK、本仓库 CI 产出的 5.8.7-15 APK。
> 审计工具：`scripts/audit/inspect_apk.py`（本次新增，可重复执行）

---

## 0. 一句话结论

FongMi 只开源了 **App 层与源/脚本运行时**；**播放内核（定制 media3）全部以二进制 AAR 分发**，其中 libass、ffmpeg 软解、ISO/蓝光、mpegh、CMG 解密这几块连 Java 层都没有随 AAR 给我们——AAR 里只有 native `.so` 和一批**空壳类**。因此：

- 我们的 5.8.7 能编译、能播，但 **ASS 字幕、双字幕、ffmpeg 软解、ISO 直读、mpegh 音频实际不可用**；
- 5.8.8+ 无法合并，因为上游 App 源码开始调用 AAR 里**不存在**的新 API（约 90 处 `cannot find symbol`）；
- AAR 不是“官方原版二进制”，而是**逆向重建的替身**：公共 API 名称齐全、内部实现为空。

长期方案不能靠“每次要一个功能就补一个类”，必须把 **AAR 供应链**变成可审计、可增量替换的自家资产。本文给出完整图谱和四级演进方案（T0–T3）。

---

## 1. 盘点方法与可复现命令

```bash
# 1) 导出官方 APK / 自建 APK 的 dex 类清单（同时打印 .so 清单）
python scripts/audit/inspect_apk.py dex /path/fongmi-5.8.7-arm64.apk /path/fongmi-5.8.7-15-arm64.apk

# 2) 统计 AAR：classes.jar 类数、顶层包、jni/*.so
python scripts/audit/inspect_apk.py aar app/libs

# 3) 类差异（第三个参数起为过滤关键字）
python scripts/audit/inspect_apk.py diff fongmi-5.8.7-arm64.apk.classes.txt fongmi-5.8.7-15-arm64.apk.classes.txt media3
```

> 注意：官方 APK 经过 R8，混淆类的名字（`a`–`g`）无法按名比对，所以**按名 diff 得到的是差异下界**。真实缺口需要用“JNI 注册表 + 方法签名 + 5.8.8 编译错误”交叉验证，本文已做。

---

## 2. 开源 / 闭源边界

| 类别 | 内容 | 是否开源 | 我们能否自建 |
|---|---|---|---|
| App 层 | `app/`（UI、播放器编排、字幕设置、双字幕 UI、持久化） | 是 | 是 |
| 源/解析 | `catvod/`（Net/Spider/Proxy/运行时调度） | 是 | 是 |
| 脚本运行时 | `nodejs/`、`quickjs/`、`chaquo/`、`thunder/` 的 Java/JS/Python 包装 | 是 | 是（native 依赖除外） |
| 本地扩展 | `hook/`、`tvbus/`（源码在仓库，AAR 由本地模块构建） | 是 | 是 |
| **播放内核** | **定制 media3：common/exoplayer/extractor/ui/session/effect/datasource/decoder/mpvplayer** | **否** | **仅能逆向补，或从 AOSP 重建** |
| **解码 native** | `libffmpeg.so`、`libffmpegJNI.so`、`libisoJNI.so`、`libmedia3ass.so`、`libmpeghJNI.so`、`libcmg_decrypt.so`、`libmedia3effect.so` | **否** | **否（闭源二进制，但随 AAR 已提供）** |
| 运行时模块 | python/nodejs/quickjs/thunder/bdj/mpv/ocr 七个 APK | 部分（壳开源，载荷闭源） | 可重打包，依赖闭源输入 |

判定为“上游本机私有构建”的证据：

1. 上游 `FongMi/TV` 的 `settings.gradle` 只有 `app/catvod/chaquo/nodejs/quickjs/thunder`，**没有 media3 模块**；
2. 上游仓库无构建 workflow（只有 `pages.yml`），历史提交中**从未出现 `lib-*.aar`**；
3. `FongMi/Release` 只有 `apk` 与 `module` 两个 tag，**没有 `aar` tag**；
4. 5.8.7 APK 内含 `libmedia3ass.so` 与 `androidx/media3/exoplayer/libass/*` 十个类，说明作者有完整源码，只是不公开。

结论：上游是**本机（或私有 CI）编译 media3 → 生成 AAR → 装入 App → 只上传 APK 与 runtime 模块**。AAR 从不外发，所以我们的 `aar` Release 里那 19 个文件来自第三方逆向产物，而非官方。

---

## 3. 预编译 AAR 清单（本仓库 `aar` Release，17 个 media3 AAR + 2 个已源码化的本地模块）

| 文件 | 大小(B) | classes.jar 类数 | 主要包 | jni | 性质 |
|---|---:|---:|---|---|---|
| lib-common-release.aar | 682,666 | 410 | media3.common 409 + mpvplayer 1 | — | AOSP 为主，少量定制 |
| lib-container-release.aar | 67,877 | 43 | media3.container | — | 基本 AOSP |
| lib-database-release.aar | 7,197 | 7 | media3.database | — | AOSP |
| lib-datasource-release.aar | 183,433 | 114 | media3.datasource | — | AOSP 为主 |
| lib-datasource-okhttp-release.aar | 9,841 | 4 | data source okhttp | — | AOSP |
| lib-decoder-release.aar | 19,422 | 19 | media3.decoder | — | AOSP 基类，**无 ffmpeg** |
| **lib-decoder-ffmpeg-release.aar** | **33,071,989** | **0** | — | **9×2 个 .so** | **纯 native 空壳：Java 层完全缺失** |
| lib-effect-release.aar | 405,633 | 243 | media3.effect | — | 定制（含 NativeWindow 缺失） |
| **lib-exoplayer-release.aar** | **1,813,664** | **968** | exoplayer 967 + ui.libass 1 | — | **核心；libass 全为空壳** |
| lib-exoplayer-dash-release.aar | 149,905 | 60 | exoplayer.dash | — | AOSP |
| lib-exoplayer-hls-release.aar | 272,330 | 112 | exoplayer.hls | — | 定制（缺 CmgNativeRuntime） |
| lib-exoplayer-rtsp-release.aar | 165,192 | 94 | exoplayer.rtsp | — | AOSP |
| lib-extractor-release.aar | 1,099,268 | 569 | media3.extractor | — | 定制（缺 iso 5 类） |
| lib-mpvplayer-release.aar | 15,050,116 | 184 | mpvplayer 175 + is.xyz.mpv 9 | libmpv/libplayer/libc++_shared | 定制 + native |
| lib-session-release.aar | 954,656 | 367 | media3.session | — | AOSP 为主 |
| lib-ui-release.aar | 370,339 | 98 | media3.ui | — | 定制 |
| lib-ui-danmaku-release.aar | 116,587 | 58 | media3.ui.danmaku | — | 定制 |
| hook | — | 仓库 `hook/` 源码模块 | com.fongmi.hook | — | **开源，已改为源码构建** |
| tvbus | — | 仓库 `tvbus/` 源码模块 | com.tvbus.engine | — | **开源，已改为源码构建** |

`lib-decoder-ffmpeg-release.aar` 的 `classes.jar` 只有 163 字节（仅 MANIFEST），却携带 9 个 `.so`（arm64/armv7 各一套）：`libc++_shared`、`libcmg_decrypt`、`libffmpeg`、`libffmpegDoviJNI`、`libffmpegJNI`、`libisoJNI`、`libmedia3ass`、`libmedia3effect`、`libmpeghJNI`。

---

## 4. 官方 5.8.7 APK vs 我们 5.8.7-15 APK

- 官方：10,830 个类，3 个 dex，12 个 `.so`
- 我们：10,495 个类，3 个 dex，**同样 12 个 `.so`**（文件名与大小几乎一致）
- **按名可比对的缺失类：46 个 media3 类 + 2 个非 media3 类**

### 4.1 完全缺失的实现（官方有、我们没有）

| 包 | 数量 | 代表类 | 影响的用户可见功能 |
|---|---:|---|---|
| `media3.decoder.ffmpeg` | 28 | `FfmpegAudioRenderer`、`FfmpegVideoRenderer`、`FfmpegLibrary`、`FfmpegDolbyVisionP5/P7*` | 软解、杜比视界 P5/P7 处理、解码回退 |
| `media3.decoder.mpegh` | 10 | `MpeghAudioRenderer`、`MpeghDecoder`、`MpeghLibrary` | MPEG-H 音频 |
| `media3.exoplayer.libass` | 10 | `LibassNative`、`LibassFrame`、`LibassImage`、`a`–`g` | **ASS/SSA 原版样式、双字幕渲染** |
| `media3.extractor.iso` | 5 | `IsoFileEntry`、`NativeUdfFileSystem`、`SacdTocParser` | ISO/蓝光原盘目录读取 |
| `media3.exoplayer.iso` | 1 | `IsoNavigationSession` | ISO 章节/导航 |
| `media3.exoplayer.hls` | 4 | `CmgNativeRuntime` 等 | 部分 CDN 的 HLS 解密 |
| `media3.effect` | 3 | `NativeWindow`、`a`、`b` | GL 特效链路 |
| `media3.common` | 1 | `CacheDataReader` | 缓存读取 |
| `media3.decoder` | 2 | `VideoDecoderOutputBuffer`、`SimpleDecoderOutputBuffer` | 解码输出缓冲 |
| `media3.exoplayer.smoothstreaming` | 1 | `SsMediaSource$Factory` | SmoothStreaming |
| `media3.exoplayer.source.iso` | 1 | `IsoMediaSource$Factory` | ISO 播放源 |
| 其他 | 2 | `io.antmedia.rtmp_client.RtmpClient`、`is.xyz.mpv.MPVLib$Stream` | RTMP / mpv 流 |

### 4.2 我们多出来的类

只有 2 个：`androidx.media3.mpvplayer.nativebridge.MpvPlaybackProperties`、`androidx.media3.ui.danmaku.DanmakuView`（属于版本差异，不影响结论）。

### 4.3 native 层对比

两包 `.so` 文件名完全一致，仅体积有几十到几千字节差异（不同构建批次，例如 `libffmpeg` 24,434,712 vs 24,433,592）。**关键结论：native 能力我们其实都有，缺的是驱动它们的 Java 层。**

`libmedia3ass.so` 内部字符串验证：

- 官方与我们的 `.so` 都包含 `LibassNative`、`LibassFrame`、`LibassImage`，以及 JNI 签名 `(JJZZ)Landroidx/media3/exoplayer/libass/LibassFrame;`、`(I[Landroidx/media3/exoplayer/libass/LibassImage;)V`；
- 我们的 `.so` 还保留了构建路径 `D:/Temp/assw-20261007/...`（libass + fontconfig + unibreak + expat），官方版本已抹除；
- 结论：**我们手里的 `libmedia3ass.so` 与官方 JNI 接口兼容，可直接复用**，只需重建 10 个 Java 类。

`libmedia3ass.so` 通过 `JNI_OnLoad` + `RegisterNatives` 注册，从官方 dex 可完整还原 18 个 native 方法：

```text
nativeCreateLibrary(String)
nativeReleaseLibrary(long)
nativeAddFont(long, String, byte[])
nativeCreate(long, String, String)
nativeProcessCodecPrivate(long, byte[], int, int)
nativeProcessChunk(long, byte[], int, int, long, long)
nativeProcessData(long, byte[], int, int)
nativeProcessTimedData(long, byte[], int, int, long)
nativeSetFonts(long, String, String)
nativeSetFrameSize(long, int×6, double)
nativeSetStyleOverride(long, boolean, String, float, int×4, float×2)
nativeSetBottomPositionFraction(long, float)
nativeSetFontScale(long, float, boolean)
nativeSetCacheLimits(long, int, int)
nativeSetStorageSize(long, int, int)
nativeSetVideoColorInfo(long, int, int)
nativeRenderFrame(long, long, boolean, boolean): LibassFrame
nativeRelease(long)
```

---

## 5. 空壳类清单（编译通过、运行无效）

| 类 | 空壳表现 | 直接后果 |
|---|---|---|
| `LibassPlaybackSession` | `isAvailable()` 恒 `false`；`createMediaComponents()` 的 `subtitleParserFactory=null`；`createClockRenderer()` 返回 `null`；字体/位置/缩放 setter 全空 | 渲染器不加、解析器不挂，ASS 完全不生效 |
| `LibassSubtitleController` | 只保存 `primary/secondary` 字段；`getSubtitleSelectionState()` 不反映真实轨道 | 双字幕状态永远为空 → 进阶页隐藏 |
| `LibassPlayerViewController` | `bind`/`setStyleOverride`/`setSecondarySubtitleViewConfigurator`/`close` 全空 | 没有第二字幕视图，没有位置/样式联动 |
| `SecondaryTextTrackSelector.Factory` | `createTrackSelector()` 直接返回 delegate | **根本没有第二文本轨选择器** |
| `SubtitleTranscriptSession` | `getContent()` 返回 `SubtitleContent.UNSUPPORTED`；`setPreloadMediaItem`/`retryContent` 空 | 字幕转写/检索、预加载全不可用 |
| `lib-decoder-ffmpeg` | `classes.jar` 无任何类 | 软解/ISO/mpegh/CMG 的 Java 入口全部缺失 |
| `EndTrimMediaSource` | 空实现 | 片尾裁剪失效（已知差异） |
| `LibassFontConfig` / `LibassFontFile` / `LibassConfiguration` | 数据类，实现较完整但 `FontConfig` 只写最小 conf | 自定义字体目录可用性受限 |

**这一点决定了双字幕问题的本质**：不是 App 层没写，而是 App 层写完了、AAR 把执行链掐断了。`SubtitleSettingPanel` 用 `state.hasTracks()` 控制“进阶”页可见性，而 `state` 来自空壳控制器，所以用户根本看不到双字幕开关。

---

## 6. 运行时模块（不属于 APK，运行时下载）

`https://github.com/FongMi/Release/releases/download/module/catalog.json`：

| id | versionName (code) | 包名 | 大小 arm64 | 闭源输入 |
|---|---|---|---|---|
| python | 1.1.3 (113) | com.fongmi.runtime.python | 39.1 MB | Chaquopy runtime AAR |
| nodejs | 1.0.7 (107) | com.fongmi.runtime.nodejs | 49.9 MB | `libnode.so`（Node 官方可自建） |
| quickjs | 1.1.2 (112) | com.fongmi.runtime.quickjs | 2.4 MB | `quickjs/libs/runtime-release.aar` |
| thunder | 1.0.4 (5) | com.fongmi.runtime.thunder | 6.5 MB | 迅雷 `libxl_thunder_sdk.so`（闭源商业 SDK） |
| bdj | 1.0.1 (2) | com.fongmi.runtime.bdj | 41.3 MB | libbluray + j2re-zero 打包 |
| mpv | 1.1.3 (113) | com.fongmi.runtime.mpv | 18.3 MB | `lib-mpvplayer-release.aar` + `lib-decoder-ffmpeg-release.aar` |
| ocr | 1.0.0 (100) | com.fongmi.runtime.ocr | 14.4 MB | MLKit 离线模型 |

仓库内 `runtime/build.gradle` 能重打包这些模块，但输入仍是闭源 AAR/预编译 SDK，所以**模块本身不是新的闭源缺口，只是闭源 AAR 的下游**。

仓库里其它二进制：

| 路径 | 大小 | 性质 |
|---|---|---|
| `nodejs/src/main/jniLibs/*/libnode.so` | 48.8 / 42.6 MB | Node.js 官方可自建 |
| `thunder/src/main/jniLibs/*/libxl_*.so` | 5.6 / 0.8 MB（×2 ABI） | 迅雷闭源 SDK |
| `quickjs/libs/runtime-release.aar` + `wrapper-java.jar` | 1.3 MB + 0.8 MB | quickjs-ng 绑定，可替换 |
| `hook/`、`tvbus/` 源码模块 | — | 开源，已从预编译 AAR 改为源码构建 |
| `other/tools/bfg.jar` | 14.5 MB | 开发工具，与产品无关 |

---

## 7. 上游构建链还原（为什么 AAR 永远拿不到）

```text
FongMi 本机/私有环境
  ├─ media3 定制源码（libass、ffmpeg、ISO、mpegh、CMG、chapters、disc menu、danmaku、mpvplayer…）
  │     └─ 编译 → 19 个 lib-*.aar（含 .so）
  ├─ App 源码（公开仓库） + 上述 AAR
  │     └─ 编译 → 签名 APK
  └─ runtime 源码 + 闭源输入 → 7 个 runtime APK
        ↓
  只上传：APK（apk tag）、runtime（module tag）
  从不上传：AAR
```

所以“同步上游 Action”的意义仅限于 **App 层代码**；一旦上游 App 用上新 AAR API，同步就断。5.8.8/5.8.9/5.9.0 合并时约 90 处 `cannot find symbol`（`DecodeSetting`、`EventIndex`、`SubtitleFontFile`、`MpvPlayer.VideoOutputOption` 等）正是这个断层的表现：**上游 AAR 又往前演进了一代，而市面上的逆向 AAR 停在 5.8.7 之前**。

---

## 8. 长期 Fork 方案（T0–T3）

### T0 冻结现状（成本最低，维持现状）

- 锁定 5.8.7 + 现有 AAR，不再追上游；
- 只做 App 层功能（UI、播放列表、解析规则）；
- 增加 AAR 指纹校验，防止 Release 被替换。

**适用**：只求稳定自用。**代价**：ASS/双字幕/软解/ISO 永远缺失，5.8.8+ 永远不跟进。

### T1 补丁层（推荐立即执行）

思路：**不动 AAR 的已有真实类，只补 AAR 里缺失/空壳的类**，编译成 `lib-media3-patch-release.aar`；CI 在打包前对原 AAR 做“剔除同名空壳类 + 合入补丁类”的确定性预处理。

```text
app/libs/lib-exoplayer-release.aar（原始，校验 sha256）
        │  CI: 解压 → 删除 libass/SecondaryTextTrackSelector 等空壳 .class
        ▼
app/libs/lib-media3-patch-release.aar（我们的实现，同包同名）
        │
        ▼
      App 编译 / 打包
```

第一批补丁范围（正好覆盖“原版 ASS + 双字幕”）：

1. `androidx.media3.exoplayer.libass.LibassNative`（18 个 native 声明，签名已从 dex 还原）
2. `LibassFrame`、`LibassImage`、`LibassNativeLibrary`、`LibassTrack`、`LibassTrackManager`、`LibassGlRenderer`、`LibassSubtitleParser`（官方 `a`–`g` 的语义还原）
3. `LibassPlaybackSession`（真实 `isAvailable`、媒体组件、位置/缩放透传、clock renderer）
4. `LibassSubtitleController`（真实主/副选择状态）
5. `androidx.media3.ui.libass.LibassPlayerViewController`（第二字幕视图绑定）
6. `SecondaryTextTrackSelector` + `Factory`（真正的第二组文本轨选择）
7. `SubtitleTranscriptSession.getContent()`（按需，可从文本字幕解析）

**优点**：改动面小、可回退、不需要重编 media3、不影响 5.8.7 的其它功能。
**风险**：① AAR 预处理脚本必须稳定；② 类名/签名必须与 AAR 完全一致（否则 `NoSuchMethodError`）；③ 需要真机回归。

### T2 定制模块源码化（升级 5.8.8+ 的前提）

把 AAR 中**所有非 AOSP 的定制类**提取为仓库内的 `media3-ext/` 源码模块，AAR 仅作 `compileOnly` 参考；运行时用“剔除定制类后的 AAR + 我们的 ext AAR”。

覆盖范围：ffmpeg Java 层（28 类）、mpegh（10）、ISO（6）、CMG（1）、effect native bridge（3）、danmaku、chapters/disc menu 扩展、mpvplayer 桥。

**收益**：上游 App 升级时，只要定制 API 面不变（或我们同步扩展），就能继续合并；AAR 从“黑盒”降级为“纯 AOSP 基座”。

### T3 完整 media3 fork（最彻底）

从 AOSP `androidx/media3` 对应 tag 拉源码，维护一套 patch 集（libass/ffmpeg/iso/mpegh/danmaku/mpv/effect），CI 自建 17 个 AAR。

**代价**：需要确定 AAR 的基础版本（当前未标注），需要长期跟进 media3 上游；但这是唯一能“完全脱离 FongMi 二进制”的路径。

### 选择建议

| 目标 | 方案 |
|---|---|
| 只要原版 ASS + 双字幕，稳定自用 | **T1** |
| 想跟进 5.8.8+ / 5.9.x | T1 + T2 |
| 想彻底自主、可发布衍生版 | T3 |

---

## 9. 路线图

| 里程碑 | 内容 | 验收标准 |
|---|---|---|
| M0 盘点 | 本文 + `scripts/audit/inspect_apk.py` | 本文数据可复现 |
| M1 供应链稳态 | AAR sha256 清单、`aar` Release 校验、官方 APK 差异哨兵（Action 定时跑） | 上游发版后自动产出差异报告 |
| M2 libass 桥重建 | T1 第 1–5 项 | 设置页出现“进阶”；ASS 原版样式生效；双字幕两行显示 |
| M3 第二轨选择器 | T1 第 6 项 | 可指定“主=中文、副=英文”，切换即时生效 |
| M4 双字幕体验 | App 层间距/位置/偏移联动 | 间距、上下位置、独立偏移可调并记忆 |
| M5 软解/ISO（可选） | T2 的 ffmpeg/ISO 部分 | MKV 内封多轨 + 软解 + ISO 可播 |
| M6 5.8.8+ 评估 | 用 T2 结果重跑同步 | `sync-upstream` 合并后零 `cannot find symbol` |

---

## 10. 升级与校验机制（长期必须自动化）

1. **AAR 指纹**：`aar.sha256` 入库，CI 下载后校验；不一致直接失败。
2. **差异哨兵**：GitHub Action 定时下载 `FongMi/Release` 最新 APK，跑 `inspect_apk.py dex` 并与本仓库基线 diff；新增缺失类 → 开 issue。
3. **空壳哨兵**：对 `lib-exoplayer-release.aar` 的 libass/SecondaryText 包做“方法体字节数”检测（本次已验证可行），防止换包后空壳被当成实现。
4. **升级 checklist**：上游同步 → 编译 → 统计 `cannot find symbol` → 归类到 AAR API 缺口 → 决定是否进 T2。

---

## 11. 风险与法务

| 风险 | 说明 | 缓解 |
|---|---|---|
| 类名/签名不匹配 | 补丁类与 AAR 内部类二进制不兼容 | 以 AAR 为 `compileOnly` classpath 编译；真机 `NoSuchMethodError` 回归 |
| R8 改名语义还原 | 官方 `a`–`g` 需人工还原职责 | 已定位：`a`=SubtitleParser、`b`=TrackManager、`c`=NativeLibrary、`e`=GL 渲染、`f`=图元几何、`g`=Track |
| media3 基础版本未知 | 无法直接对 AOSP tag | M1 用 API 面反查 tag；T3 再定 |
| 法律 | libass(LGPL/ISC)、ffmpeg(LGPL/GPL)、mpv(GPL)、迅雷 SDK（商业授权）、MLKit | 自用不分发风险最低；对外分发需评估 |
| AAR 供应链单点 | 只依赖本仓库 Release | 入库校验 + 备份到本地/对象存储 |

---

## 12. 结论与下一步

- **已确认**：闭源内容 = 定制 media3（17 个 AAR）+ 7 个 runtime 模块 + 若干第三方 SDK；其中 libass / ffmpeg / ISO / mpegh / CMG 的 **Java 层缺失**，是双字幕和软解不可用的根因。
- **已确认**：`libmedia3ass.so` 与官方 JNI 接口一致，**原版 ASS 不需要重新编译 native**。
- **推荐**：立即执行 **T1**（libass 桥 + 第二轨选择器 + 双字幕体验），同时把 **M1 供应链稳态**并入 CI；T2 作为 5.8.8+ 的升级前提。

> 附：双字幕 App 层代码已经存在（`PlayerManager` 的副字幕恢复/持久化、`ExoUtil` 的第二 `TextRenderer`、`SubtitleSettingPanel` 的进阶页、`view_subtitle_advanced.xml` 的主/副位置滑块）。T1 完成后这些代码会“自动生效”，无需重写 UI。
