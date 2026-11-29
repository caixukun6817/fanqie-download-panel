# 构建说明

## 构建环境与状态

0.1.8（versionCode 9）使用手机上的 Ubuntu/ARM 环境构建，OpenJDK 为 21.0.13.1，Java 编译参数为 `javac --release 17`，D8/R8 为 8.3.37，minSdk 为 29（Android 10），targetSdk 为 35。详细工具版本、许可证和外部制品 SHA-256 见 [THIRD_PARTY.json](THIRD_PARTY.json)。

该版本 APK 已完成编译、原签名签署和离线结构检查，尚未安装或进行真机功能测试。构建成功不代表功能、性能或设备兼容性已经验证。

## 构建入口与外部前提

仓库保留实际使用的 [build.sh](build.sh)，不是开箱即用的 Gradle 工程。构建需要以下外部工具和本地配置，这些工具、依赖二进制及私有配置不随源码分发：

- Java 编译器、`jar`、ARM 可运行的 `aapt2`，以及 `aapt`、`zipalign`、`apksigner`、Python 3、Bash 和 tar。
- `../tools/paths.sh`：提供 `PROJ_OUT 番茄下载面板` 函数并返回输出目录，脚本通过这一入口取得产物路径，需要在本地准备好对应文件和函数。
- `../工具与归档/编译依赖/番茄下载面板/`：包含 `android.jar`、`framework-res-29.jar`、`libxposed-api-102.0.0.jar` 和 `r8.jar`。制品哈希见 [THIRD_PARTY.json](THIRD_PARTY.json)。
- 本地 `.todo.md`：构建前归档所需的备注文件，不随发布源码提供，需要在自己的构建目录中准备。
- 本地 `signing/`：包含 `fanqie-panel.jks`、`password` 和 `certificate-sha256.txt`，密钥别名为 `fanqie-panel`。缺少签名配置时，脚本会停止构建，不会自动生成替代密钥。

## SDK 来源与复现限制

外部 Android API 35 桩 `android.jar` 和 API 29 资源制品 `framework-res-29.jar` 可通过现有内容和 SHA-256 记录识别，但精确下载 URL 和平台 revision 记录尚不完整。因此，仓库没有提供完整可追溯的 SDK 安装链，也不保证在其他环境中生成字节完全一致的 APK。外部工具和依赖二进制不随仓库或 APK 分发。

## 签名

项目原签名私钥和口令不公开。自行构建需要使用自己有权使用的密钥，按脚本现有配置准备签名文件和证书指纹。公开源码不能还原原私钥，不同签名通常也不能覆盖安装已发布的原签名版本。

## 执行构建

满足上述前提后，实际构建命令为：

```sh
bash build.sh
```

构建流程为资源编译与链接、Java 编译、D8、打包、zipalign、本地签名，再进行离线结构和签名检查。

[scripts/check_apk.py](scripts/check_apk.py) 检查版本、DEX、元数据、作用域和签名，不能代替功能或真机测试。
