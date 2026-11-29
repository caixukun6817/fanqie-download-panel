# 第三方来源、依赖与许可证

## 审查结论

当前0.1.7 APK为86,956字节，SHA-256为`152ff6e92bc7fa01e11431a46812c4765f81632ab0d5057d9ff29325a0f56368`。只读审查记录13个ZIP条目、122个本模块命名空间类，未发现第三方下载器、libxposed/legacy/AndroidX实现、SO或资产目录。源码/资源检查未发现可识别的第三方实现或图标拷贝；这不是法律层面的原创性保证。

本清单所列API、SDK及工具本体均**不随源码或本项目APK分发**，`redistributed:false`。附带的许可原文仅作来源说明，不代表工具二进制已被捆绑，也不构成本项目原创部分的许可授予。

机器可读记录见[THIRD_PARTY.json](THIRD_PARTY.json)。

其中`redistribution:allowed`仅判断本次显式白名单中的本项目源码/资源、自建APK、接口引用、来源说明及未修改的完整许可参考可按各自条款发布；`redistributed:false`仍表示未分发上游API/SDK/工具本体。该字段不构成上游二进制再分发许可审查：`binaryRedistributionAuthorized:false`表示本轮不授权捆绑，未来另审，并非声称上游许可证一律禁止有条件分发。两个SDK来源缺口继续作为构建供应链/可复现性限制保留。

## libxposed API

- 作者/权利人：libxposed项目贡献者

- 原始项目：https://github.com/libxposed/api/tree/102.0.0

- 版本/提交：102.0.0; source record commit 45e7c5cfe54725b6d828d8b7be65e22ce60c67e4

- 许可：Apache-2.0

- 用途/修改：未修改上游制品；仅编译classpath及外部框架接口，不打包API实现

- 许可处理：本清单保留上游来源及Apache许可副本参考；若未来复制/修改/分发上游代码须保留适用版权、许可、修改说明及上游NOTICE（本地固定版本快照未发现NOTICE）。

## Android API35编译桩

- 作者/权利人：Android Open Source Project及各组件权利人；实际制品供应链未完全确认

- 原始项目：https://android.googlesource.com/platform/prebuilts/fullsdk/platforms

- 版本/提交：内容识别API35；精确platform revision和原始下载URL未保存

- 许可：LicenseRef-Android-SDK-Mixed

- 用途/修改：未修改上游制品；android.jar仅为javac/D8编译桩与lib输入；Android及org.json实现在外部平台提供

- 许可处理：该jar含libcore/ojluni等多来源NOTICE，不能概括为全部Apache-2.0。当前不分发；若未来分发须先补原始制品来源和对应全部条款。所列URL仅为上游参考，不是本次已证明的下载URL。

## Android API29资源/桩制品

- 作者/权利人：Android Open Source Project及各组件权利人；实际制品供应链未完全确认

- 原始项目：https://android.googlesource.com/platform/prebuilts/sdk

- 版本/提交：内容识别API29；精确revision和原始下载URL未保存

- 许可：LicenseRef-Android-SDK-Mixed

- 用途/修改：未修改上游制品；framework-res-29.jar实际含SDK29桩类及resources.arsc，仅供aapt2 -I资源引用，不复制整个jar

- 许可处理：该jar包含多来源libcore/ojluni NOTICE，当前不分发；不得把文件名当完整来源或统一Apache许可证明。未来分发先核全部适用条款。URL仅为上游参考。

## D8 / R8

- 作者/权利人：R8 project authors及工具内各第三方权利人

- 原始项目：https://r8.googlesource.com/r8/+/3ccc501316db4344828180e7152a4adb97522bf8

- 版本/提交：8.3.37; commit 3ccc501316db4344828180e7152a4adb97522bf8

- 许可：BSD-3-Clause (non-library code); bundled tool dependencies retain their own licenses

- 用途/修改：未修改上游制品；仅运行D8编译工具；不分发r8.jar或其内部库

- 许可处理：主体非库代码BSD三条款；工具内另含Apache/BSD/MIT/LGPL/CDDL等许可，完整工具LICENSE附作参考。若日后再分发工具，须审查其完整清单，不能仅附BSD摘要。

## AAPT2 / AAPT

- 作者/权利人：Android Open Source Project及各文件权利人

- 原始项目：https://android.googlesource.com/platform/frameworks/base

- 版本/提交：aapt2 2.19-debian; aapt 0.2-debian; Ubuntu package 1:14~beta1-2build3

- 许可：Apache-2.0; BSD and other per-file notices in distributor copyright

- 用途/修改：未修改上游制品；仅资源编译、链接及只读APK信息提取

- 许可处理：当前不分发工具二进制；若以后分发，保留发行包的完整copyright/许可及适用源码义务，不能仅依据主许可。

## zipalign

- 作者/权利人：Android Open Source Project及贡献者

- 原始项目：https://android.googlesource.com/platform/build

- 版本/提交：Ubuntu package 1:10.0.0+r36-1ubuntu2

- 许可：Apache-2.0

- 用途/修改：未修改上游制品；仅APK对齐和只读结构检查

- 许可处理：当前不分发工具；未来分发须保留许可、版权和适用声明。

## apksigner / apksig

- 作者/权利人：Android Open Source Project及贡献者

- 原始项目：https://android.googlesource.com/platform/tools/apksig/

- 版本/提交：Ubuntu package 31.0.2-1ubuntu1; command version 0.9

- 许可：Apache-2.0

- 用途/修改：未修改上游制品；仅本地签名与签名核验

- 许可处理：当前不分发工具、签名私钥或口令；未来分发工具须保留其许可及声明。

## OpenJDK

- 作者/权利人：Oracle及OpenJDK/发行版贡献者

- 原始项目：https://github.com/openjdk/jdk21u

- 版本/提交：OpenJDK21.0.13.1; Ubuntu 21.0.13.1+2-1~24.04.1; javac --release17

- 许可：GPL-2.0-only WITH Classpath-exception-2.0; bundled components retain their own licenses

- 用途/修改：未修改上游制品；只运行java/javac/jar，不分发JDK或其运行库

- 许可处理：当前不分发工具；未来若分发JDK须遵守发行内GPL、Classpath例外和所有组件条款。不能由构建工具的许可直接推定本项目许可。

## CPython

- 作者/权利人：Python Software Foundation及贡献者

- 原始项目：https://www.python.org/

- 版本/提交：3.12.15; independent /opt/python installation; original installer receipt not retained

- 许可：PSF-2.0 and historical component licenses

- 用途/修改：未修改上游制品；只运行本项目原始打包和离线检查脚本，不分发解释器

- 许可处理：当前不分发解释器；未来分发须保留LICENSE内全部适用历史许可与声明。

## GNU Bash

- 作者/权利人：Free Software Foundation及贡献者

- 原始项目：https://www.gnu.org/software/bash/

- 版本/提交：5.2.21; Ubuntu 5.2.21-2ubuntu4

- 许可：GPL-3.0-or-later; component exceptions as distributed

- 用途/修改：未修改上游制品；只执行构建shell脚本，不分发shell程序

- 许可处理：当前不分发工具；如以后分发工具，须核对并履行GPL及组件许可的源码/通知等义务。

## GNU tar

- 作者/权利人：Free Software Foundation及贡献者

- 原始项目：https://www.gnu.org/software/tar/

- 版本/提交：1.35; Ubuntu 1.35+dfsg-3ubuntu0.4

- 许可：GPL-3.0-or-later; component exceptions as distributed

- 用途/修改：未修改上游制品；只作本地源码备份归档，不分发tar程序

- 许可处理：当前不分发工具；如以后分发工具，须核对并履行GPL及组件许可的源码/通知等义务。

## RxJava（外部宿主提供）

- 作者/权利人：RxJava Contributors

- 原始项目：https://github.com/ReactiveX/RxJava

- 版本/提交：宿主实际提供版本未单独核实；通过反射使用，非本项目已解析的打包依赖

- 许可：Apache-2.0 (upstream project); exact host distribution not audited

- 用途/修改：未修改上游制品；本模块反射调用宿主中的响应式对象，不打包RxJava实现

- 许可处理：不分发宿主或RxJava库；上游通用许可证不能代替对宿主具体发行的审计，未来加入实际依赖时需锁定版本并核许可。

## 外部宿主和内容

番茄免费小说7.4.5.32是独立的专有宿主，项目仅保留兼容性类名/方法名引用并反射使用其正常会话。宿主APK、反编译源码、第三方下载器样本、小说正文及缓存均不在发布范围；本项目不授予这些内容任何权利，也没有对宿主完整依赖许可作审计。

## 尚存证据缺口

- SDK35与SDK29输入缺原始下载URL、commit和精确平台revision；本地SDK35 zip截断，不作为r02证据

- 工具完整内部依赖未随项目分发；不对其独立再分发作授权判断

- 宿主内RxJava确切版本与发行未单独审计

- 原创性检查仅为源码/资源/实际APK范围的技术审查，不构成权属保证


两个SDK jar包含多来源NOTICE，不能一概标为Apache-2.0。列出的Android上游URL为参考地址，不是本次已经证明的二进制下载地址。Gitiles/R8官方来源页本轮TLS失败，未宣称远端同源校验已完成；libxposed102许可已由固定版本本地快照和官方tag原文交叉阅读。


项目原创部分以caixukun6817署名，采用[Apache-2.0许可证](LICENSE)，项目版权说明见[NOTICE](NOTICE)。这不重新授权任何第三方内容。上游许可参考见[Apache-2.0原文](licenses/Apache-2.0.txt)及[R8工具完整许可](licenses/R8-TOOL-LICENSE.txt)。
