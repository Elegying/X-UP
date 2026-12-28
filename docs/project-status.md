# X-UP 项目现状与开发交接

更新于 2026-12-28。X-UP 是面向 Android 版 X 的 LSPosed 模块，提供视频手势与保存、本地中文翻译、最新评论和时间线推广内容过滤。项目支持用户保留 X 自动更新，遇到不兼容结构时优先保留原有行为和其余功能。

## 当前基线

| 项目 | 已核对的状态 |
| --- | --- |
| 模块版本 | [1.8.0-beta15](https://github.com/Elegying/X-UP/releases/tag/v1.8.0-beta15)（`versionCode 34`），2026-12-28 的 GitHub 测试版，附原签名 APK 和 SHA-256 校验文件。 |
| 源码 | 发布源码见标签 [v1.8.0-beta15](https://github.com/Elegying/X-UP/tree/v1.8.0-beta15)。 |
| 模块与环境 | 包名 `io.github.jared.xlowerseek`，作用域 `com.twitter.android`。需要 Root、Android 11（API 30）及以上和支持现代 Xposed API 102 的 LSPosed。APK 架构为 `arm64-v8a` 和 `x86_64`。 |
| 实机基线 | Xiaomi 17 Pro Max / Android 17 / X `12.52.0-prod.01`（`312520001`）。11/11 项加载，详见 [beta15 验收记录](1.8.0-beta15-review.md)。 |

## 从哪里改

Java 代码位于 [`src/io/github/jared/xlowerseek/`](../src/io/github/jared/xlowerseek/)，工程直接使用仓库根目录下的 [`build.gradle`](../build.gradle) 和 [`AndroidManifest.xml`](../AndroidManifest.xml)。LSPosed 从 [`java_init.list`](../resources/META-INF/xposed/java_init.list) 读取入口，`XLowerSeek` 在 X 主进程的 `Application.attach` 后按功能安装 Hook。`ModuleApplication` 和 `SettingsActivity` 是 X-UP 自身进程的入口。

| 维护场景 | 先读的代码 |
| --- | --- |
| 兼容扫描、回滚和诊断 | `XLowerSeek` 注册安装顺序。`TargetResolver` 与 `CompatibilitySelection` 负责 DexKit 匹配和缓存。`Hooks`、`CompatibilityFailure` 负责事务和回退。`CompatibilityRuntime`、`CompatibilityStatus`、`CompatibilityProvider` 和 `ModuleStatusActivity` 负责报告与状态页。 |
| 双击、倍速、进度和下载 | `LowerSeekHook`、`ContinuationTapHook`、`PlaybackStepHook` 处理双击和步长。`VideoTargets`、`VideoOutputBindings`、`VideoDownloadHook`、`FullScreenGestureHook` 处理全屏入口。下载经 `VideoDownloadClient` 和 `LocalTranslationProvider` 进入 `VideoDownloads`、`DownloadService`，通过 `MediaStore` 保存。 |
| 推广过滤和最新评论 | `AdBlockHook` 定位时间线入口，`AdRenderSignature`、`AdTimelineFilter` 处理渲染参数和内容过滤；`ReplySortHook` 负责最新评论。 |
| 设置与同步 | `SettingsActivity`、`Feature`、`SettingsStore` 管理开关和本地设置，X 侧 `RemoteSettings` 读取 LSPosed 同步的偏好。`TranslationMode` 维护本地与 X 原生翻译互斥。 |
| 翻译和模型 | `GlobalTextTranslationHook`、`IdentityTextHook` 和 `PostContextHook` 处理显示文字、账号名保护和上下文。本地请求经 `LocalTranslationClient`、`LocalTranslationProvider` 到 `LocalTranslationService`。`AutoTranslateHook` 和 `PostTranslationBridge` 负责 X 原生翻译相关入口。`LocalEngine`、`LocalModels`、`ModelDownloadService` 管理 Google ML Kit（默认）、腾讯 HY-MT2 和 OPUS-MT。原生实现位于 [`native/`](../native/)，固定依赖见 [`scripts/`](../scripts/)。 |
| 应用内更新 | `UpdateActivity`、`UpdateClient`、`UpdateRelease` 筛选 GitHub Releases；`UpdateDownload` 校验附件大小、SHA-256、包名、版本和签名后，交系统安装器确认。更新器使用 GitHub 的 APK 附件 `digest` 字段。 |

## 处理 X 兼容问题

1. 从“状态与帮助”复制兼容报告，记录模块版本、X 的 `versionName` / `versionCode`、出问题的功能和复现步骤。可请求完整重扫，然后完全退出并重开 X，对照报告中的缓存、扫描、备用路径及异常原因。
2. 按报告功能键到 `XLowerSeek` 找安装入口。匹配优先使用业务特征、类型和调用关系，用 `TargetResolver` 校验唯一候选。增加已知结构变体时保留旧路径，只有零候选时才尝试备用匹配。遇到歧义应保留 X 原行为。
3. 缓存身份包含模块版本、X 版本、基础及拆分 APK 的路径和文件信息，以及手动重扫代次。缓存参与匹配且发生结构错误时，仅清理受影响功能并重试一次。安装回滚失败时停止重试。单入口累计三次 Hook 回调异常后，本进程放行原调用。首次收到回调异常时写入该项重扫标记，下次启动时一并清理该项缓存和标记。打开 X-UP 或重新连接 LSPosed 时，重新通知 X 尝试补交未送达的检测报告。
4. 回归时分别检查新旧结构、功能开关和实际行为。`continuation_seek` 依赖 `lower_seek`，`local_text` 依赖 `identity_text`，`video` 当前仍共享全屏下载和手势入口。状态标记为已加载后，仍需到相应页面验证结果。

X 12.52 的适配与测试见 [beta15 验收记录](1.8.0-beta15-review.md)，X 12.50 见 [beta14 验收记录](1.8.0-beta14-review.md)。此前的适配见 [beta12 的 X 12.42 适配](1.8.0-beta12-review.md) 和 [beta13 的自动恢复](1.8.0-beta13-review.md)。兼容报告只保留功能、版本、状态及异常类型，排查时沿用这个边界，避免记录帖子、私信或账号。

## 构建与验证

在仓库根目录执行。CI 使用 JDK 17、Android SDK 36、Build Tools 36.0.0、NDK 28.2.13676358 和 CMake 3.22.1。Gradle 9.1.0 由 Wrapper 提供。原生构建使用不含空白字符的源码路径。

```sh
bash test.sh
./scripts/prepare-native.sh
python3 scripts/prepare-opus-native.py
./gradlew testDebugUnitTest lintRelease assembleDebug --no-daemon --console=plain
```

- [`tests/`](../tests/) 由 `test.sh` 运行，使用 SDK 及替身覆盖 Hook 回滚、手势、下载、翻译队列和设置同步。可先运行这一组，使用已安装的 `platforms/android-36`，无需准备原生依赖。
- [`unit-tests/`](../unit-tests/) 由 Gradle 运行。兼容、匹配和更新解析可从 `CompatibilitySelectionTest`、`ReplySortContractTest`、`UpdateReleaseTest` 等测试定位。Debug APK 为 `build/outputs/apk/debug/X-UP-debug.apk`。CI 配置见 [Android 工作流](../.github/workflows/android.yml)。
- 普通开发验证使用 Debug 构建。正式发布和覆盖已发布的版本使用原发行签名，版本字段须同步更新 `build.gradle` 和 `AndroidManifest.xml`。本地 Debug 包与正式包使用相同包名，签名不同时 Android 会拒绝覆盖。环境设置、签名恢复和发布步骤见 [构建与签名恢复](build-recovery.md)。

2026-12-28 在 macOS / JDK 21 上通过主机回归、167 项 JUnit、Debug 和签名 Release 构建。Release Lint 为 0 错误、47 条警告。

## 下一步

1. 补测旧版 X 真机、各类推广内容的开关对照、私信排版、长时间播放和网络中断后的下载恢复。测试模型时区分本地推理、模型安装与网络下载。
2. 有下一版 X 样本时，记录升级前后的兼容报告及实际行为，验证自动重扫和失配回退。beta15 在实机模拟了单项异常报告和下次启动恢复，回调现场的原调用回退由主机故障注入覆盖。
3. 根据新增失配评估视频下载与手势的共享依赖，按影响处理既有 Lint 警告。修复及实机证据写入对应版本验收记录，再更新本页的版本、验证范围与待办。
