# 第三方依赖与许可

模块使用 Android 和 libxposed 提供的接口，编译工具在开发环境中单独安装。下列 API、SDK 和工具的实现或二进制均未放进仓库或模块 APK。

这里记录用到的项目、版本、用途和许可证，方便查阅及准备编译环境。文件校验值等信息见 [THIRD_PARTY.json](THIRD_PARTY.json)。仓库附有完整的 [Apache-2.0 许可参考](licenses/Apache-2.0.txt)和 [R8 工具许可](licenses/R8-TOOL-LICENSE.txt)，原文中的版权和条款保持不变。

JSON 中的 `redistributed:false` 表示没有附带该组件本体；`redistribution:allowed` 仅适用于本项目代码、接口引用和许可文本。它不代表可以直接重新打包 SDK、工具或宿主，相关二进制需要按各自许可证另行处理。

## libxposed API

- 作者/权利人：libxposed项目贡献者
- 来源：[原始项目](https://github.com/libxposed/api/tree/102.0.0)
- 版本：102.0.0; source record commit 45e7c5cfe54725b6d828d8b7be65e22ce60c67e4
- 许可证：Apache-2.0
- 用途：未修改上游制品；仅编译classpath及外部框架接口，不打包API实现
- 许可说明：本清单保留上游来源及Apache许可副本参考；若未来复制/修改/分发上游代码须保留适用版权、许可、修改说明及上游NOTICE（本地固定版本快照未发现NOTICE）。

## Android API35编译桩

- 作者/权利人：Android Open Source Project及各组件权利人；实际制品供应链未完全确认
- 来源：[原始项目](https://android.googlesource.com/platform/prebuilts/fullsdk/platforms)
- 版本：内容识别API35；精确platform revision和原始下载URL未保存
- 许可证：LicenseRef-Android-SDK-Mixed
- 用途：未修改上游制品；android.jar仅为javac/D8编译桩与lib输入；Android及org.json实现在外部平台提供
- 许可说明：该jar含libcore/ojluni等多来源NOTICE，不能概括为全部Apache-2.0。当前不分发；若未来分发须先补原始制品来源和对应全部条款。所列URL仅为上游参考，不是本次已证明的下载URL。

## Android API29资源/桩制品

- 作者/权利人：Android Open Source Project及各组件权利人；实际制品供应链未完全确认
- 来源：[原始项目](https://android.googlesource.com/platform/prebuilts/sdk)
- 版本：内容识别API29；精确revision和原始下载URL未保存
- 许可证：LicenseRef-Android-SDK-Mixed
- 用途：未修改上游制品；framework-res-29.jar实际含SDK29桩类及resources.arsc，仅供aapt2 -I资源引用，不复制整个jar
- 许可说明：该jar包含多来源libcore/ojluni NOTICE，当前不分发；不得把文件名当完整来源或统一Apache许可证明。未来分发先核全部适用条款。URL仅为上游参考。

## D8 / R8

- 作者/权利人：R8 project authors及工具内各第三方权利人
- 来源：[原始项目](https://r8.googlesource.com/r8/+/3ccc501316db4344828180e7152a4adb97522bf8)
- 版本：8.3.37; commit 3ccc501316db4344828180e7152a4adb97522bf8
- 许可证：BSD-3-Clause (non-library code); bundled tool dependencies retain their own licenses
- 用途：未修改上游制品；仅运行D8编译工具；不分发r8.jar或其内部库
- 许可说明：主体非库代码BSD三条款；工具内另含Apache/BSD/MIT/LGPL/CDDL等许可，完整工具LICENSE附作参考。若日后再分发工具，须审查其完整清单，不能仅附BSD摘要。

## AAPT2 / AAPT

- 作者/权利人：Android Open Source Project及各文件权利人
- 来源：[原始项目](https://android.googlesource.com/platform/frameworks/base)
- 版本：aapt2 2.19-debian; aapt 0.2-debian; Ubuntu package 1:14~beta1-2build3
- 许可证：Apache-2.0; BSD and other per-file notices in distributor copyright
- 用途：未修改上游制品；仅资源编译、链接及只读APK信息提取
- 许可说明：当前不分发工具二进制；若以后分发，保留发行包的完整copyright/许可及适用源码义务，不能仅依据主许可。

## zipalign

- 作者/权利人：Android Open Source Project及贡献者
- 来源：[原始项目](https://android.googlesource.com/platform/build)
- 版本：Ubuntu package 1:10.0.0+r36-1ubuntu2
- 许可证：Apache-2.0
- 用途：未修改上游制品；仅APK对齐和只读结构检查
- 许可说明：当前不分发工具；未来分发须保留许可、版权和适用声明。

## apksigner / apksig

- 作者/权利人：Android Open Source Project及贡献者
- 来源：[原始项目](https://android.googlesource.com/platform/tools/apksig/)
- 版本：Ubuntu package 31.0.2-1ubuntu1; command version 0.9
- 许可证：Apache-2.0
- 用途：未修改上游制品；仅本地签名与签名核验
- 许可说明：当前不分发工具、签名私钥或口令；未来分发工具须保留其许可及声明。

## OpenJDK

- 作者/权利人：Oracle及OpenJDK/发行版贡献者
- 来源：[原始项目](https://github.com/openjdk/jdk21u)
- 版本：OpenJDK21.0.13.1; Ubuntu 21.0.13.1+2-1~24.04.1; javac --release17
- 许可证：GPL-2.0-only WITH Classpath-exception-2.0; bundled components retain their own licenses
- 用途：未修改上游制品；只运行java/javac/jar，不分发JDK或其运行库
- 许可说明：当前不分发工具；未来若分发JDK须遵守发行内GPL、Classpath例外和所有组件条款。不能由构建工具的许可直接推定本项目许可。

## CPython

- 作者/权利人：Python Software Foundation及贡献者
- 来源：[原始项目](https://www.python.org/)
- 版本：3.12.15; independent /opt/python installation; original installer receipt not retained
- 许可证：PSF-2.0 and historical component licenses
- 用途：未修改上游制品；只运行本项目原始打包和离线检查脚本，不分发解释器
- 许可说明：当前不分发解释器；未来分发须保留LICENSE内全部适用历史许可与声明。

## GNU Bash

- 作者/权利人：Free Software Foundation及贡献者
- 来源：[原始项目](https://www.gnu.org/software/bash/)
- 版本：5.2.21; Ubuntu 5.2.21-2ubuntu4
- 许可证：GPL-3.0-or-later; component exceptions as distributed
- 用途：未修改上游制品；只执行构建shell脚本，不分发shell程序
- 许可说明：当前不分发工具；如以后分发工具，须核对并履行GPL及组件许可的源码/通知等义务。

## GNU tar

- 作者/权利人：Free Software Foundation及贡献者
- 来源：[原始项目](https://www.gnu.org/software/tar/)
- 版本：1.35; Ubuntu 1.35+dfsg-3ubuntu0.4
- 许可证：GPL-3.0-or-later; component exceptions as distributed
- 用途：未修改上游制品；只作本地源码备份归档，不分发tar程序
- 许可说明：当前不分发工具；如以后分发工具，须核对并履行GPL及组件许可的源码/通知等义务。

## RxJava（外部宿主提供）

- 作者/权利人：RxJava Contributors
- 来源：[原始项目](https://github.com/ReactiveX/RxJava)
- 版本：宿主实际提供版本未单独核实；通过反射使用，非本项目已解析的打包依赖
- 许可证：Apache-2.0 (upstream project); exact host distribution not audited
- 用途：未修改上游制品；本模块反射调用宿主中的响应式对象，不打包RxJava实现
- 许可说明：不分发宿主或RxJava库；上游通用许可证不能代替对宿主具体发行的审计，未来加入实际依赖时需锁定版本并核许可。

## Miuix UI（视觉参考）

- 作者/权利人：YuKongA（GitHub 项目主要贡献者）；其他贡献者保留各自贡献权利。
- 来源：[Miuix 项目](https://github.com/compose-miuix-ui/miuix)，版本提交：`3526cfe2ca0779c5a2eab99af8737a96c9a8a885`（2026-11-21）。此 SHA 与用户提供快照中的 archive comment 一致，并已在上游仓库核对。
- 许可证：该快照内 LICENSE 为 Apache-2.0。
- 用途：只借鉴分组卡片与视觉层级；本项目以独立原生 Java 实现。没有复制/修改其源码、组件或素材，也未引入 Miuix 依赖。
- 分发状态：不随本项目源码或 APK 分发该项目的源码、库或素材。

## 番茄与小说内容

番茄免费小说是独立的专有应用。本模块只引用兼容性所需的类名、方法名和正常阅读会话，不包含宿主 APK、反编译源码、第三方下载器代码、小说正文或章节缓存。

模块的代码许可证不包含宿主软件、商标或小说内容的授权。

## 尚未补齐的记录

- Android API35与API29编译输入缺少原始下载URL、commit和精确SDK revision；现有SDK35 ZIP不完整，不能用来确认r02。
- SDK、工具及其内部依赖不随本项目分发；另行分发前需要核对对应组件的全部许可证和声明。
- RxJava来自番茄运行时，具体版本尚未确认；上游通用许可不代表宿主整体发行许可。

两个 Android SDK 输入包含多来源 NOTICE，不能统一写成 Apache-2.0。上面列出的 Android 项目地址用于查阅源码，不是已经确认的二进制下载地址。

项目原创部分采用 [Apache-2.0](LICENSE)，Copyright 2026 caixukun6817，版权说明见 [NOTICE](NOTICE)。
