# 构建说明

## 当前版本与已有结果

当前项目名称为“番茄助手”，版本 **0.2.8 / versionCode 19**，Android 应用 ID 为 `io.github.caixukun6817.fanqieassistant`。内部 namespace 与 Java/Kotlin 源码包名仍为 `dev.dsh.fanqie.panel`；应用 ID、Provider authority 和 Intent 通信身份变化不要求将源码类路径一同改名。界面使用 Kotlin / Jetpack Compose，下载、缓存、目录同步和 Modern API 102 Hook 主要使用 Java 实现。

**0.2.8 已在维护者的 Ubuntu / Linux ARM64 环境中完成 release 离线编译与安装包检查。** 新应用 ID、组件 authority、版本与 SDK、API 102 元数据、ZIP CRC、DEX、双主题、zipalign 和原证书 v2/v3 检查通过；82 项运行库、56 份上游许可和四种 ABI 原生库的来源匹配检查通过。

安装包为 **26,511,324 字节**，SHA-256：

```text
3004ee3e465541d82ead3b106fe10747e99c40d8fe7f150147ba76acbffb54a6
```

沿用原签名证书，其 SHA-256 为：

```text
585279253695cff42289c089846e41505e77c9ee6e292e3f61f8af7937ebe0c3
```

详细记录见[0.2.8 构建记录](release/build-proof-v0.2.8.json)。尚未安装或启动新版，未重新执行既有 JVM 用例，也未进行新包名并存、目录授权或真机功能、UI、性能测试；实际框架及运行时 API 仍未核验。

新应用 ID 会被 Android 视为独立应用，沿用原签名也不能直接覆盖旧包名版本。旧模块 App 的功能开关、主题、目录草稿和自身 SAF 授权不会自动复制到新应用。

宿主 `com.dragon.read` 私有的队列、缓存、主题回退缓存、已应用目录和 READY 标记不因模块 applicationId 改变而自动清空。宿主已有授权是否继续有效取决于系统和目录提供方，尚未真机验证；迁移仍需在新模块重新应用目录并确认授权，只启用一个模块后重启宿主。

### 历史构建：0.2.7

旧包名 `dev.dsh.fanqie.panel` 的 0.2.7 已在维护者的 Ubuntu / Linux ARM64 环境中完成 release 离线编译，以及应用名称、原签名 v2/v3、zipalign、版本、SDK、API 102 元数据、组件和依赖许可检查。旧版安装包为 26,511,268 字节，SHA-256：

```text
894ac02f72d09cb5503978004f2c8496447789d2fe4922a8e4740882b08a9a1c
```

开发和编译使用 AI 辅助。以上结果只对应 0.2.7，不能用于确认 0.2.8 的应用身份、签名或功能。0.2.7 未进行真机安装、名称显示、覆盖升级或功能测试，也不代表其他环境已经可以离线或逐字节复现。

## 工具链与依赖

| 项目 | 当前配置 |
|---|---|
| 构建 JDK | OpenJDK 21；Java 字节码目标为 17 |
| Gradle | 9.7.1 |
| Android Gradle Plugin | 9.4.1 |
| Kotlin Compose compiler 插件 | 2.4.20 |
| Android SDK | compileSdk 37、build-tools 37.0.0 |
| 应用系统要求 | minSdk 29、targetSdk 35 |
| Compose runtime / UI / foundation | 1.12.0 |
| Material 3 | 1.4.0 |
| Miuix | 0.9.4 |
| libxposed API | 102.0.0，仅 compileOnly |

Miuix 0.9.4 AAR 的 metadata 要求 minCompileSdk 37，因此使用 SDK 37 编译；这不提高应用的 minSdk 和 targetSdk。Compose 与 Material 3 使用显式版本约束，不使用会将 Material 3 升到 alpha 的 BOM 约束。完整插件和运行依赖以 Gradle 构建文件、锁文件及[第三方来源清单](THIRD_PARTY.json)为准。

主要上游来源：

- [Gradle 9.7.1](https://services.gradle.org/distributions/gradle-9.7.1-bin.zip)：wrapper 配置包含分发包 SHA-256 校验。
- [Android SDK Platform 37.0 revision 2](https://dl.google.com/android/repository/platform-37.0_r02.zip)与 [build-tools 37.0.0](https://dl.google.com/android/repository/build-tools_r37_linux.zip)。SDK 和构建工具按其各自条款使用。
- [libxposed API 102.0.0](https://github.com/libxposed/api/tree/102.0.0)：运行实现由框架提供，不打进 APK。
- [Material 3](https://developer.android.com/jetpack/androidx/releases/compose-material3)与 [Miuix](https://github.com/compose-miuix-ui/miuix)：作者、版本、许可和适用 NOTICE 见[第三方依赖](THIRD_PARTY_NOTICES.md)。

ARM64 环境需要能在对应架构运行的 aapt2、zipalign 等工具。实际 ARM 工具来源包括 [Commit451 的 Android ARM build-tools](https://github.com/Commit451/android-arm-build-tools/releases/tag/platform-tools-37.0.0)与 Ubuntu arm64 软件包，具体版本和校验记录保留在第三方清单中。Google 的 Linux build-tools 含 x86_64 原生程序，不能直接当作 ARM64 工具运行。AGP 9.4.1 使用其内置 D8/R8 9.4.24；历史独立 D8 不作为当前编译入口。

## 从公开源码构建

公开仓库包含 Gradle 工程、依赖锁、`gradlew` / `gradlew.bat`及 wrapper 配置，但**不包含 `gradle/wrapper/gradle-wrapper.jar`**。新克隆的源码不能直接使用 `./gradlew`；应先安装 Gradle 9.7.1，直接调用 `gradle`，或在本机生成 wrapper 后使用脚本。SDK、Gradle 缓存、应用运行库的原始 AAR/JAR、发布签名和宿主 APK 均不随源码分发。

首次解析依赖通常需要联网；只有相应分发包、插件和全部依赖已经就绪时，才可使用 Gradle 离线模式。锁文件固定版本，不等于包含了依赖缓存。

准备步骤：

1. 安装 **Gradle 9.7.1**、可运行的 JDK 21 和适合本机架构的 Android SDK / build-tools，按 Android SDK 条款完成本地配置。
2. 在本机 `local.properties` 中配置 `sdk.dir`，或设置 Android SDK 环境。不要提交开发机绝对路径。
3. 从 libxposed 官方同版本来源准备 API JAR，放到 `libs/libxposed-api-102.0.0.jar`，或用 `LIBXPOSED_API_JAR`指定本地文件；保持 compileOnly，不将 API 实现打入 APK。
4. 保留锁定版本及 wrapper 的校验值，确保构建插件和依赖可解析。ARM64 上还需为 AGP 指定已核实来源的 ARM aapt2；项目支持通过 `android.aapt2FromMavenOverride`属性传入本地路径。
5. 需要 release 包时，将本地 release 签名配置改为自己有权使用的密钥。原发布私钥及口令不公开，不应请求、提交或替换他人的签名材料。

在依赖和工具就绪后，可直接使用本机安装的 Gradle 9.7.1 调用调试构建任务：

```sh
gradle --no-daemon :app:assembleDebug
```

准备好自有 release 签名后，对应任务为：

```sh
gradle --no-daemon :app:assembleRelease
```

如需使用 `./gradlew`，先在项目根目录生成本地 wrapper：

```sh
gradle wrapper --gradle-version 9.7.1
```

该步骤在本机生成缺少的 wrapper JAR，之后才可改用 `./gradlew --no-daemon :app:assembleDebug`等命令；wrapper 使用的版本和校验值仍需与工程配置一致。

标准输出分别位于 `app/build/outputs/apk/debug/`和 `app/build/outputs/apk/release/`。上述是工程任务入口，不是已经完成全新环境复现的保证。自行签名的同包名安装包通常不能直接覆盖原签名版本。0.2.8 与旧版的应用 ID 不同，无论是否沿用原签名都属于独立安装；迁移时保留旧版数据，在新模块重新设置目录授权和开关，只启用一个模块后重启宿主。

## 维护者发布构建

现有 `build.sh`是维护者的发布入口：

```sh
bash build.sh
```

它除 Gradle 工程外，还依赖未随仓库分发的工作区辅助脚本、已归档工具/依赖及私有发布签名配置，克隆源码后不能直接假定这些前提已经存在。公开源码自行构建可按上一节准备独立环境，不需要恢复维护者的私有目录或签名。

发布入口先保存源码快照和最近成功安装包，再执行 `:app:assembleRelease`。签名口令仅供临时构建进程使用，不打印或写入公开配置。安装包在暂存目录通过签名、zipalign、名称、版本、SDK、DEX、API 102 元数据、组件及运行库许可核对后，才复制到输出目录。

该入口不安装 APK、不启动应用，也不执行 Gradle 单元、设备、UI 或性能测试。构建报告中的 `testsRun=false`不否定另行保留的受控 JVM 检查记录，也不能解释为真机测试通过。

## 受控 JVM 检查

0.2.6 已有以下独立检查结果：

- 配置与前台刷新：22/22，通过可控 Android stub 执行实际配置源码；覆盖双开关默认值、独立切换、读取/注册恢复、通知异常、旧查询失效和前台重读。
- 会员日期与副本：25/25，直接编译实际值逻辑；覆盖三类日期、动态剩余秒、2038 年后的 long、原模型/列表不变、元数据保留、缺项及异常边界。
- 历史兼容对照：0.2.5 配置 18/18；0.2.4 负对照成功编译并执行，通知失败撤回保存、查询失败不恢复两项指定回归得到确认。

**这些结果属于 0.2.6 及对应历史源码；0.2.7 更名和 0.2.8 应用身份调整均未重新执行这些用例，不能视为新包名验证。**

公开源码包含 `scripts/check_feature_preferences.py`、`scripts/check_local_membership.py`及 `tests/`下的夹具，需要 Python 3、`javac`及`java`，以 Java 17 字节码目标编译。配置检查脚本默认使用的 0.2.4 历史源码归档不随仓库分发；复现这项负对照检查必须另行准备 **0.2.4 配置源码或归档**，再用 `--baseline`显式指定源文件、工程目录或归档。额外的 0.2.5 兼容对照也需相应历史源码，通过 `--compatibility-source`指定。新克隆的仓库不能直接复现这些历史对照，缺少归档不属于逻辑回归。

会员值检查的模型、枚举与测试夹具自包含，不依赖上述历史归档，可独立调用：

```sh
python3 scripts/check_local_membership.py
```

两类检查均不构建 APK，不加载真实宿主或 LSPosed，不验证真实磁盘、Binder、覆盖升级、会员 Hook、页面缓存撤销、实际去广告、支付或服务器权益。

## 结构与许可要求

- 保留 `META-INF/xposed`入口、作用域及 API 102 属性，不混入 legacy Xposed 或打包 libxposed API 实现。
- 精确适配仅限 7.4.5.32 / 74532 与 7.4.7.32 / 74732。修改宿主接口前，需要重新核对本地 DEX 声明、调用方与缓存关系。
- 主题接口仅提供 `material` / `miuix`枚举，功能接口仅提供注册项布尔值，两者均无外部写入或文件、正文、任务与授权接口。
- 随 APK 链接的运行库需保留对应版权、许可证和适用 NOTICE；来源见[第三方依赖](THIRD_PARTY_NOTICES.md)与[来源清单](THIRD_PARTY.json)。SDK、构建工具和宿主软件不随 APK 分发。
- 历史 API35 桩和 API29 资源输入仍存在原始来源记录缺口，后续官方 SDK 的记录不追溯替代历史来源。尚未完成全新环境离线重建，不承诺不同环境产生完全相同的 APK 字节。

项目原创部分采用 [Apache-2.0](LICENSE)，版权说明见 [NOTICE](NOTICE)，使用边界见[免责声明](DISCLAIMER.md)。
