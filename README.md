# FongMi TV（独立分支）

基于 [FongMi/TV](https://github.com/FongMi/TV) 5.8.7 的 TV 版分支，现已**独立维护**：

- 不再自动同步上游，也不再依赖 GitHub Actions 构建。
- 上游更新改为手动、定期用 [REA](https://github.com/morluto/rea) 逆向官方 APK/AAR，再按需合并。
- `hook` / `tvbus` 等本地模块改为源码构建，不再使用仓库内的预编译 AAR。
- 播放内核仍使用 17 个预编译 media3 AAR（上游闭源部分），放在 `app/libs/`。

当前版本：**6.0.0**（versionCode 600）。

## 功能

1. 播放页标题下恢复分辨率显示。
2. 播放控制栏恢复「选集」按钮，并支持播放中选集弹窗。
3. 详情页选集改为自适应多排网格，每行至少 5 集，超长标题换行不截断；标题去掉 `【…】` 标记。
4. 搜索结果页站点改为左侧竖排，方向键可在站点列与结果网格之间切换。
5. 片头/片尾跳转增加可操作提示：
   - 片头：「已跳过片头」+ 取消跳过 / -10 秒 / +10 秒；
   - 片尾：「X 秒后将跳转下一集」+ 立刻跳转 / 10 秒后跳转 / 取消跳转。
6. 网盘 MKV 可快进：起播不读文件尾 cues，首次 seek 后按需重载并保持索引。
7. 内置 media3 ffmpeg 软解，EAC3 / AC3 / DTS 音轨在无硬解设备上也能出声。
8. mpv 运动补偿兼容层（通过反射调用 `MpvPlayer` 属性，AAR 升级后仍可用）。

## 版本规则

独立版本号采用 `X.Y.Z`：

- `Z`：小修复、文案/兼容性调整；
- `Y`：功能更新；
- `X`：架构升级或重大重构。

`versionCode` 与版本号对应：`6.0.0 -> 600`，之后保持递增，保证同签名覆盖安装。
版本号来源是 `gradle.properties` 的 `tvVersionName` / `tvVersionCode`，不再跟随上游。

## 构建

环境要求：

- JDK 21
- Android SDK：`platform-tools`、`build-tools 37.0.0`、`platforms/android-37.2`、`NDK 28.2`
- Gradle 9.7.1（仓库自带 wrapper）

`app/libs/` 需要 17 个 `lib-*.aar`。它们不随 git 提交，可从本仓库 `aar` Release 下载：

```bash
gh release download aar --repo ricky0829/TV --pattern 'lib-*.aar' --dir app/libs
```

配置 `local.properties`：

```properties
sdk.dir=/path/to/Android/Sdk
storeFile=/path/to/keystore.jks
keyAlias=tv
storePassword=******
keyPassword=******
```

构建：

```bash
./gradlew assembleLeanbackRelease
```

产物：

```text
app/build/outputs/apk/leanback/release/leanback-arm64_v8a.apk
app/build/outputs/apk/leanback/release/leanback-armeabi_v7a.apk
```

## 安装

- 本分支历史版本（5.8.7-19 及更早）可直接覆盖安装：`adb install -r -d <apk>`。
- 官方 FongMi 版签名不同，需先卸载再安装。
- 不要卸载当前应用再重装，否则会丢失网盘 cookies 和本地配置。

## 已知限制

- 上游 5.8.8+ 的 App 层改动未合并；对应 media3 AAR 不公开，盲目合并会大量 `cannot find symbol`。
- 官方 MPV 运行时模块与本分支宿主 API 不匹配，启用后会崩溃；相关自动回退已移除。
- libass / 双字幕等 AAR 空壳类尚未用 REA 补出真实实现，设置页不会显示进阶字幕选项。

## 许可与致谢

- 上游：https://github.com/FongMi/TV
- 本项目仅用于个人学习与自用，请遵守上游及各第三方组件的许可证。
