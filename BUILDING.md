# 构建说明

## 当前工程

0.1.9 将 UI 迁移到 Kotlin / Jetpack Compose，下载、缓存、目录同步和 API102 Hook 继续使用原 Java 实现。工程采用 Gradle Kotlin DSL，版本目标为 0.1.9 / versionCode 10，minSdk29、targetSdk35、Java 17 字节码目标。

工程固定 Gradle 9.7.1、Android Gradle Plugin 9.4.1、Kotlin Compose compiler 2.4.20、Compose runtime/UI/foundation 1.12.0、Material 3 1.4.0 与 Miuix 0.9.4。实际 release 运行依赖已解析为 82 项制品，完整版本以 Gradle 锁文件和构建依赖清单为准；Compose BOM 2026.08.00 会将 Material 3 升到 alpha，本工程改用显式稳定版本约束。

Miuix 0.9.4 Android AAR 的 metadata 明确要求 minCompileSdk37，因此 compileSdk 使用 37，平台目录为 `android-37.0`。这不改变 minSdk29 与 targetSdk35。新平台来自 Google 官方 `platform-37.0_r02.zip`，67,281,901 字节，官方 SHA-1 为 `ed8ebf7f8822a4de5686d427f237d2fa30ff7410`，本地 SHA-256 为 `840b23e827f96e64aea4c89a1194aac3dc5f6bad37edb231c5c795d890330e8d`。

0.1.9 已通过 Gradle release 构建、原签名和离线制品核对。构建插件与实际用到的编译/运行依赖归档为 278 个坐标、651 个文件，保存在集中依赖目录的 `build-resolved`；82 项 release 运行制品另有独立许可清单。没有安装或运行应用，也未执行单元、功能、设备、UI 或性能测试。

## 外部前提

- Ubuntu / Linux aarch64 上可运行的 OpenJDK 21、Bash、Python 3、aapt、zipalign 和 apksigner。
- `../tools/paths.sh` 提供 `PROJ_OUT 番茄下载面板`；所有交付目录从该函数取得。
- `../工具与归档/编译依赖/番茄下载面板/` 保存 SDK、Gradle 分发包、ARM aapt2 和已归档依赖，不把依赖工具散放到项目里。
- 原 `libxposed-api-102.0.0.jar` 仅作为 compileOnly，不打进 APK；公开源码构建时放到 `libs/libxposed-api-102.0.0.jar`，或设置 `LIBXPOSED_API_JAR` 指向本地同版本文件。
- 完整 Android SDK 平台与 build-tools。Google 的 Linux build-tools 中包含 x86_64 原生程序，不能直接在此 aarch64 环境运行；必须使用已核对来源与哈希的 ARM 工具。
- 私有 `signing/fanqie-panel.jks`、`signing/password` 和 `signing/certificate-sha256.txt`；密钥别名 `fanqie-panel`。缺失时停止，不自动生成替代签名。

Gradle 缓存、SDK 和签名不随源码公开分发。SDK 使用其各自条款；构建工具中的多来源组件不能统一按 Apache-2.0 概括。

## 本机设置

`local.properties` 中的 `sdk.dir` 指向集中依赖目录下的 SDK。ARM aapt2 的位置由 `build.sh` 根据集中依赖目录通过 Gradle `-Pandroid.aapt2FromMavenOverride=...` 传入，不包含开发机绝对路径，也不写入全局设置。AGP 下载的默认 Linux Maven aapt2 通常是 x86_64，不能作为此环境的回退。

`gradlew` 固定 Gradle 9.7.1，使用集中归档的本地分发包并校验 SHA-256。运行依赖及配置版本保存在 Gradle 锁文件；解析制品、POM 与哈希记录于依赖清单。缓存归档与跨环境字节复现是不同事项，没有执行全新环境的离线重建。

当前 ARM aapt2 / aidl / zipalign / split-select 来自 Commit451 的 AOSP `android-17.0.0_r1`、build-tools37.0.0 归档，整体 SHA-256 为 `29b1fa192c005d42c228b6ad0f0ad29161453be324308c3bfaa5783c7f76fddc`。AGP 另要求的 aapt 与 dexdump 来自本机 Ubuntu arm64 软件包，真实 `core-lambda-stubs.jar` 从 Google 官方 `build-tools_r37_linux.zip` 提取；该 ZIP 的 SHA-256 为 `01af179347cbcd9c208b7f8171f7b21f6dd1d2f85bcd15e88caa51d5d7b86060`。没有调用其中的 x86 原生程序。

AGP 9.4.1 使用其 builder JAR 内置的 D8/R8 9.4.24（提交 `61dc59bf271ddb314b5e0953231bd22df0ffb17e`）；旧版独立 D8 8.3.37 仅保留为历史构建输入。外部工具及其源归档、二进制哈希单独记录于第三方清单。


## 构建与签名

```sh
bash build.sh
```

构建入口先归档源码并复制最近成功 APK，然后从本地私有文件读取签名口令到临时进程环境，执行 `:app:assembleRelease`。ARM 构建时由入口把集中依赖目录中的 AAPT2 路径作为 Gradle 项目属性传入。口令不打印、不写入 Gradle 配置。构建后先在本项目 staging 目录完成签名、zipalign、版本、SDK、DEX、API102 元数据、实际 Compose/Material3/Miuix 依赖类及组件清单的离线核对，成功后才复制到安装包交付目录。

脚本不安装 APK，不启动应用，不执行单元、设备、UI 或性能测试。离线结构检查不能证明实际框架、宿主类加载、目录提供方或真机显示兼容。

## 框架与组件边界

- `META-INF/xposed` 入口、作用域与 API102-only 属性必须保留；不得打包 libxposed API 实现或 legacy Xposed。
- 主题 Provider 只提供 `material` / `miuix` 枚举，不提供写入、文件、队列、正文或授权接口。
- 不需要的 Startup / ProfileInstaller 自动入口在 Manifest 合并时移除。AndroidX 自定义签名权限、原生库等新增项目必须在实际合并结果中记录来源与用途。
- 依赖运行库如随 APK 分发，须附对应版权、许可证和适用 NOTICE，见 `THIRD_PARTY_NOTICES.md`。SDK、构建工具与宿主软件不随 APK 分发。

## 复现限制

原签名私钥不公开。自行构建需要使用自己有权使用的密钥，不同签名通常不能覆盖安装原签名版本。

历史 0.1.8 使用的 API35 桩与 API29 资源输入有哈希但缺少完整原始下载来源；0.1.9 新的 SDK 平台 ZIP、Gradle 和 ARM 工具来源分别记录，不把历史输入的缺口追溯性抹去。其他环境要自行准备相同工具和依赖，不承诺 APK 字节完全一致。
