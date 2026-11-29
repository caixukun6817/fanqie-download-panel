# 构建说明

## 当前已完成的构建

0.1.7/code8使用本机OpenJDK21.0.13.1和`javac --release 17`，目标minSdk29/targetSdk35；D8/R8为8.3.37。完整工具版本、许可证和外部制品SHA-256见THIRD_PARTY.json。本轮发布准备复用已构建的原签名APK，不重新编译或执行测试。

## 构建入口与外部前提

本仓库保留实际使用的手机Ubuntu/ARM构建入口build.sh，不是开箱即用的Gradle工程。它依赖以下外部环境，这些文件/二进制不随源码上传：

- Java编译器、jar、ARM可运行的aapt2，以及aapt、zipalign、apksigner、Python3、Bash和tar。
- 父目录tools/paths.sh，提供`PROJ_OUT 番茄下载面板`函数并返回输出目录。已有该助手文件时不得覆盖或修改；在独立环境中应自行配置等价的本地输出入口。
- 父目录“工具与归档/编译依赖/番茄下载面板/”中的android.jar、framework-res-29.jar、libxposed-api-102.0.0.jar及r8.jar。精确哈希见THIRD_PARTY.json；SDK两个制品的精确来源/revision尚有记录缺口，不能声称已提供完整可复现SDK安装链。
- 本地.todo.md用于构建前归档，不纳入发布源码。在干净的个人克隆中先建立自己的本地备注文件；不要导入原开发会话或私人记录。
- 本地signing/中的fanqie-panel.jks、password、certificate-sha256.txt以及fanqie-panel别名。私钥和口令永不上传。原工程缺失签名时构建会停止，不自动重新生成。

第三方只能使用自己有权使用的独立签名环境，不能凭公开源码复原项目私钥；不同签名通常不能覆盖已有原签名安装。本项目没有提供官方私钥，也不在发布准备期间生成或替换签名。

满足本地前提后，实际构建命令为：

```sh
bash build.sh
```

构建流程为资源编译/链接→Java编译→D8→打包→zipalign→本地签名→离线结构及签名检查。源码中的scripts/check_apk.py对版本、DEX、元数据、作用域和签名进行检查，不是功能或真机测试。本说明不承诺不同环境构建出的APK字节完全一致。
