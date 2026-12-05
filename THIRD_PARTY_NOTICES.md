# 番茄助手：第三方依赖与许可

番茄助手 0.2.8 实际链接 Kotlin、AndroidX Compose / Material 3 与 Miuix 运行库，共 82 个 `releaseRuntimeClasspath` 制品。依赖版本与 0.1.9 首次解析的基线一致，原始来源记录继续保留。编译后的代码、资源及适用原生库随 APK 分发；原始 AAR/JAR 不作为源码仓库附件。

完整制品、POM、SHA-256、原生库来源和声明对应关系见 [THIRD_PARTY.json](THIRD_PARTY.json)。Apache-2.0 全文见 [Apache-2.0.txt](licenses/Apache-2.0.txt)，MaterialKolor MIT 原文见 [MaterialKolor-MIT.txt](licenses/MaterialKolor-MIT.txt)。APK 的 `assets/licenses/` 保留这两份全文及 56 份上游原始许可声明，汇总署名见 `assets/THIRD_PARTY_NOTICES.txt`。项目自身许可不覆盖依赖许可。

## 随 APK 分发的运行库

下表列出实际随 APK 分发的运行库、作者、版本、许可证和上游来源；完整制品哈希、POM 和 NOTICE 对应关系见 [THIRD_PARTY.json](THIRD_PARTY.json)。

| 制品 | author | version | 许可 | 上游 |
| --- | --- | --- | --- | --- |
| `androidx.activity:activity:1.13.0` | The Android Open Source Project | 1.13.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/activity#1.13.0 |
| `androidx.activity:activity-compose:1.13.0` | The Android Open Source Project | 1.13.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/activity#1.13.0 |
| `androidx.activity:activity-ktx:1.13.0` | The Android Open Source Project | 1.13.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/activity#1.13.0 |
| `androidx.annotation:annotation-experimental:1.4.1` | The Android Open Source Project | 1.4.1 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/annotation#1.4.1 |
| `androidx.annotation:annotation-jvm:1.9.1` | The Android Open Source Project | 1.9.1 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/annotation#1.9.1 |
| `androidx.arch.core:core-common:2.2.0` | The Android Open Source Project | 2.2.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/arch-core#2.2.0 |
| `androidx.arch.core:core-runtime:2.2.0` | The Android Open Source Project | 2.2.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/arch-core#2.2.0 |
| `androidx.autofill:autofill:1.0.0` | The Android Open Source Project | 1.0.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx |
| `androidx.collection:collection-jvm:1.5.0` | The Android Open Source Project | 1.5.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/collection#1.5.0 |
| `androidx.collection:collection-ktx:1.5.0` | The Android Open Source Project | 1.5.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/collection#1.5.0 |
| `androidx.compose.animation:animation-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-animation#1.12.0 |
| `androidx.compose.animation:animation-core-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-animation#1.12.0 |
| `androidx.compose.foundation:foundation-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-foundation#1.12.0 |
| `androidx.compose.foundation:foundation-layout-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-foundation#1.12.0 |
| `androidx.compose.material:material-ripple-android:1.8.1` | The Android Open Source Project | 1.8.1 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-material#1.8.1 |
| `androidx.compose.material3:material3-android:1.4.0` | The Android Open Source Project | 1.4.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-material3#1.4.0 |
| `androidx.compose.material3:material3-window-size-class-android:1.4.0` | The Android Open Source Project | 1.4.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-material3#1.4.0 |
| `androidx.compose.runtime:runtime-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-runtime#1.12.0 |
| `androidx.compose.runtime:runtime-annotation-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-runtime#1.12.0 |
| `androidx.compose.runtime:runtime-retain-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-runtime#1.12.0 |
| `androidx.compose.runtime:runtime-saveable-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-runtime#1.12.0 |
| `androidx.compose.ui:ui-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-ui#1.12.0 |
| `androidx.compose.ui:ui-geometry-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-ui#1.12.0 |
| `androidx.compose.ui:ui-graphics-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-ui#1.12.0 |
| `androidx.compose.ui:ui-text-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-ui#1.12.0 |
| `androidx.compose.ui:ui-unit-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-ui#1.12.0 |
| `androidx.compose.ui:ui-util-android:1.12.0` | The Android Open Source Project | 1.12.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-ui#1.12.0 |
| `androidx.concurrent:concurrent-futures:1.1.0` | The Android Open Source Project | 1.1.0 | Apache-2.0 | https://developer.android.com/topic/libraries/architecture/index.html |
| `androidx.core:core:1.18.0` | The Android Open Source Project | 1.18.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/core#1.18.0 |
| `androidx.core:core-ktx:1.18.0` | The Android Open Source Project | 1.18.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/core#1.18.0 |
| `androidx.core:core-viewtree:1.0.0` | The Android Open Source Project | 1.0.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/core#1.0.0 |
| `androidx.customview:customview-poolingcontainer:1.0.0` | The Android Open Source Project | 1.0.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/customview#1.0.0 |
| `androidx.emoji2:emoji2:1.4.0` | The Android Open Source Project | 1.4.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/emoji2#1.4.0 |
| `androidx.graphics:graphics-path:1.0.1` | The Android Open Source Project | 1.0.1 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/graphics#1.0.1 |
| `androidx.interpolator:interpolator:1.0.0` | The Android Open Source Project | 1.0.0 | Apache-2.0 | https://developer.android.com/tools/extras/support-library.html |
| `androidx.lifecycle:lifecycle-common-java8:2.11.0` | The Android Open Source Project | 2.11.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/lifecycle#2.11.0 |
| `androidx.lifecycle:lifecycle-common-jvm:2.11.0` | The Android Open Source Project | 2.11.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/lifecycle#2.11.0 |
| `androidx.lifecycle:lifecycle-livedata-core:2.11.0` | The Android Open Source Project | 2.11.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/lifecycle#2.11.0 |
| `androidx.lifecycle:lifecycle-process:2.11.0` | The Android Open Source Project | 2.11.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/lifecycle#2.11.0 |
| `androidx.lifecycle:lifecycle-runtime-android:2.11.0` | The Android Open Source Project | 2.11.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/lifecycle#2.11.0 |
| `androidx.lifecycle:lifecycle-runtime-compose-android:2.11.0` | The Android Open Source Project | 2.11.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/lifecycle#2.11.0 |
| `androidx.lifecycle:lifecycle-runtime-ktx-android:2.11.0` | The Android Open Source Project | 2.11.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/lifecycle#2.11.0 |
| `androidx.lifecycle:lifecycle-viewmodel-android:2.11.0` | The Android Open Source Project | 2.11.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/lifecycle#2.11.0 |
| `androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.0` | The Android Open Source Project | 2.11.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/lifecycle#2.11.0 |
| `androidx.lifecycle:lifecycle-viewmodel-savedstate-android:2.11.0` | The Android Open Source Project | 2.11.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/lifecycle#2.11.0 |
| `androidx.navigationevent:navigationevent-android:1.1.2` | The Android Open Source Project | 1.1.2 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/navigationevent#1.1.2 |
| `androidx.navigationevent:navigationevent-compose-android:1.1.2` | The Android Open Source Project | 1.1.2 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/navigationevent#1.1.2 |
| `androidx.profileinstaller:profileinstaller:1.4.0` | The Android Open Source Project | 1.4.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/profileinstaller#1.4.0 |
| `androidx.savedstate:savedstate-android:1.4.0` | The Android Open Source Project | 1.4.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/savedstate#1.4.0 |
| `androidx.savedstate:savedstate-compose-android:1.4.0` | The Android Open Source Project | 1.4.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/savedstate#1.4.0 |
| `androidx.savedstate:savedstate-ktx:1.4.0` | The Android Open Source Project | 1.4.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/savedstate#1.4.0 |
| `androidx.startup:startup-runtime:1.1.1` | The Android Open Source Project | 1.1.1 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/startup#1.1.1 |
| `androidx.tracing:tracing:1.2.0` | The Android Open Source Project | 1.2.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/tracing#1.2.0 |
| `androidx.versionedparcelable:versionedparcelable:1.1.1` | The Android Open Source Project | 1.1.1 | Apache-2.0 | https://developer.android.com/tools/extras/support-library.html |
| `androidx.window:window:1.5.0` | The Android Open Source Project | 1.5.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/window#1.5.0 |
| `androidx.window:window-core-android:1.5.0` | The Android Open Source Project | 1.5.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/window#1.5.0 |
| `com.google.guava:listenablefuture:1.0` | Kevin Bourrillion | 1.0 | Apache-2.0 | https://github.com/google/guava |
| `com.materialkolor:material-color-utilities-android:5.0.1` | Jordon de Hoog | 5.0.1 | MIT | https://github.com/jordond/materialkolor |
| `dev.drewhamilton.poko:poko-annotations-jvm:0.23.1` | Drew Hamilton | 0.23.1 | Apache-2.0 | https://github.com/drewhamilton/Poko |
| `org.jetbrains:annotations:23.0.0` | JetBrains Team | 23.0.0 | Apache-2.0 | https://github.com/JetBrains/java-annotations |
| `org.jetbrains.compose.animation:animation-android:1.12.0` | Compose Multiplatform Team | 1.12.0 | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| `org.jetbrains.compose.animation:animation-core-android:1.12.0` | Compose Multiplatform Team | 1.12.0 | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| `org.jetbrains.compose.foundation:foundation-android:1.12.0` | Compose Multiplatform Team | 1.12.0 | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| `org.jetbrains.compose.foundation:foundation-layout-android:1.12.0` | Compose Multiplatform Team | 1.12.0 | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| `org.jetbrains.compose.runtime:runtime-android:1.12.0` | Compose Multiplatform Team | 1.12.0 | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| `org.jetbrains.compose.runtime:runtime-saveable-android:1.12.0` | Compose Multiplatform Team | 1.12.0 | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| `org.jetbrains.compose.ui:ui-android:1.12.0` | Compose Multiplatform Team | 1.12.0 | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| `org.jetbrains.compose.ui:ui-geometry-android:1.12.0` | Compose Multiplatform Team | 1.12.0 | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| `org.jetbrains.compose.ui:ui-graphics-android:1.12.0` | Compose Multiplatform Team | 1.12.0 | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| `org.jetbrains.compose.ui:ui-text-android:1.12.0` | Compose Multiplatform Team | 1.12.0 | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| `org.jetbrains.compose.ui:ui-unit-android:1.12.0` | Compose Multiplatform Team | 1.12.0 | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| `org.jetbrains.compose.ui:ui-util-android:1.12.0` | Compose Multiplatform Team | 1.12.0 | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| `org.jetbrains.kotlin:kotlin-stdlib:2.4.20` | Kotlin Team | 2.4.20 | Apache-2.0 | https://kotlinlang.org/ |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0` | JetBrains Team | 1.9.0 | Apache-2.0 | https://github.com/Kotlin/kotlinx.coroutines |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.9.0` | JetBrains Team | 1.9.0 | Apache-2.0 | https://github.com/Kotlin/kotlinx.coroutines |
| `org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.7.3` | JetBrains Team | 1.7.3 | Apache-2.0 | https://github.com/Kotlin/kotlinx.serialization |
| `org.jspecify:jspecify:1.0.0` | Kevin Bourrillion | 1.0.0 | Apache-2.0 | https://jspecify.dev/ |
| `top.yukonga.miuix.kmp:miuix-core-android:0.9.4` | compose-miuix-ui | 0.9.4 | Apache-2.0 | https://github.com/compose-miuix-ui/miuix |
| `top.yukonga.miuix.kmp:miuix-preference-android:0.9.4` | compose-miuix-ui | 0.9.4 | Apache-2.0 | https://github.com/compose-miuix-ui/miuix |
| `top.yukonga.miuix.kmp:miuix-shader-android:0.9.4` | compose-miuix-ui | 0.9.4 | Apache-2.0 | https://github.com/compose-miuix-ui/miuix |
| `top.yukonga.miuix.kmp:miuix-squircle-android:0.9.4` | compose-miuix-ui | 0.9.4 | Apache-2.0 | https://github.com/compose-miuix-ui/miuix |
| `top.yukonga.miuix.kmp:miuix-ui-android:0.9.4` | compose-miuix-ui | 0.9.4 | Apache-2.0 | https://github.com/compose-miuix-ui/miuix |

上游运行库未作源码修改；Android 构建对其字节码和资源进行正常转换与合并。Miuix 0.9.4 的 API 仍由上游标记为实验性；本项目没有引入另需 API33 的 miuix-blur。AndroidX graphics-path 中的原生库属于运行依赖，具体 ABI、文件哈希和制品来源记录于清单，不作为自研 native 库。

## 外部接口与工具

libxposed API 102.0.0 仅用于编译，运行实现由框架提供，不打包 API 类。Android 平台、JDK、Gradle、AGP、Kotlin 编译器、D8/R8、ARM AAPT2、zipalign、apksigner、Bash 和 Python 都只用于构建，不随 APK 分发。具体构建版本和来源见 [BUILDING.md](BUILDING.md) 及第三方 JSON 的工具条目。Gradle wrapper 自身若作为源码工程的一部分分发，需保留其 Apache-2.0 许可。

历史 API35 编译桩、API29 资源制品和 D8 8.3.37 的来源缺口仍如实保留；它们与后续使用的 SDK 37.0 revision 2 是不同输入。SDK 和构建工具不随源码或 APK 分发，其多种组件许可不能统一概括为 Apache-2.0。

RxJava 由宿主提供，通过反射使用，本模块未打包其实现；宿主中的实际版本未核实。

## 外部接口与构建工具明细

以下条目不作为 APK 运行库分发；这里保留每项的实际名称、作者、来源、版本和许可证，便于审阅与复现。

| 名称 | author | version | license | URL |
| --- | --- | --- | --- | --- |
| libxposed API | LSPosed Team | 102.0.0; source record commit 45e7c5cfe54725b6d828d8b7be65e22ce60c67e4 | Apache-2.0 | https://github.com/libxposed/api/tree/102.0.0 |
| Android API35编译桩 | Android Open Source Project | 内容识别API35；精确platform revision和原始下载URL未保存 | LicenseRef-Android-SDK-Mixed | https://android.googlesource.com/platform/prebuilts/fullsdk/platforms |
| Android API29资源/桩制品 | Android Open Source Project | 内容识别API29；精确revision和原始下载URL未保存 | LicenseRef-Android-SDK-Mixed | https://android.googlesource.com/platform/prebuilts/sdk |
| D8 / R8 | R8 project | 8.3.37; commit 3ccc501316db4344828180e7152a4adb97522bf8 | BSD-3-Clause (non-library code); bundled tool dependencies retain their own licenses | https://r8.googlesource.com/r8/+/3ccc501316db4344828180e7152a4adb97522bf8 |
| Ubuntu AAPT / historical AAPT2 | Android Open Source Project | aapt 0.2-debian, Ubuntu 1:14~beta1-2build3; aapt2 2.19-debian retained only as a historical tool | Apache-2.0; BSD and other per-file notices in distributor copyright | https://android.googlesource.com/platform/frameworks/base |
| zipalign | Android Open Source Project | Ubuntu package 1:10.0.0+r36-1ubuntu2 | Apache-2.0 | https://android.googlesource.com/platform/build |
| apksigner / apksig | Android Open Source Project | Ubuntu package 31.0.2-1ubuntu1; command version 0.9 | Apache-2.0 | https://android.googlesource.com/platform/tools/apksig/ |
| OpenJDK | Oracle / OpenJDK project | OpenJDK21.0.13.1; Ubuntu 21.0.13.1+2-1~24.04.1; javac --release17 | GPL-2.0-only WITH Classpath-exception-2.0; bundled components retain their own licenses | https://github.com/openjdk/jdk21u |
| CPython | Python Software Foundation | 3.12.15; independent /opt/python installation; original installer receipt not retained | PSF-2.0 and historical component licenses | https://www.python.org/ |
| GNU Bash | Free Software Foundation | 5.2.21; Ubuntu 5.2.21-2ubuntu4 | GPL-3.0-or-later; component exceptions as distributed | https://www.gnu.org/software/bash/ |
| GNU tar | Free Software Foundation | 1.35; Ubuntu 1.35+dfsg-3ubuntu0.4 | GPL-3.0-or-later; component exceptions as distributed | https://www.gnu.org/software/tar/ |
| RxJava（外部宿主提供） | ReactiveX project | 宿主实际提供版本未单独核实；通过反射使用，非本项目已解析的打包依赖 | Apache-2.0 (upstream project); exact host distribution not audited | https://github.com/ReactiveX/RxJava |
| Miuix UI（0.1.8历史视觉参考） | YuKongA | 3526cfe2ca0779c5a2eab99af8737a96c9a8a885 | Apache-2.0 | https://github.com/compose-miuix-ui/miuix |
| Gradle | Upstream project | 9.7.1 | Apache-2.0; bundled dependencies have their own terms | https://services.gradle.org/distributions/gradle-9.7.1-bin.zip |
| Android SDK Platform 37.0 | Upstream project | 37.0 revision 2; extension 22 | LicenseRef-Android-SDK-Mixed | https://dl.google.com/android/repository/platform-37.0_r02.zip |
| Android build-tools 37 lambda stubs | Upstream project | 37.0.0 | LicenseRef-Android-SDK-Mixed | https://dl.google.com/android/repository/build-tools_r37_linux.zip |
| ARM Android build-tools | Upstream project | 37.0.0; AOSP android-17.0.0_r1; linux-arm64 20260618 | AOSP per-component licenses; distributor archive not redistributed | https://github.com/Commit451/android-arm-build-tools/releases/tag/platform-tools-37.0.0 |
| Android Gradle Plugin | Upstream project | 9.4.1 | Apache-2.0 | https://developer.android.com/build/releases/gradle-plugin |
| Kotlin Compose compiler Gradle plugin | Upstream project | 2.4.20 | Apache-2.0 | https://github.com/JetBrains/kotlin/releases/tag/v2.4.20 |
| D8 / R8 (AGP 9.4.1) | Upstream project | 9.4.24; 61dc59bf271ddb314b5e0953231bd22df0ffb17e | BSD-3-Clause for non-library code; bundled tool dependencies have separate terms | https://r8.googlesource.com/r8/+/61dc59bf271ddb314b5e0953231bd22df0ffb17e |
| Ubuntu DEXDUMP | Ubuntu package maintainers | 14.0.0+r15-1ubuntu2 arm64 | AOSP per-component terms; Ubuntu distributor copyright | https://packages.ubuntu.com/noble/dexdump |
| Gradle wrapper | Gradle project authors | 9.7.1 | Apache-2.0 | https://github.com/gradle/gradle/tree/v9.7.1 |

## MaterialKolor

MaterialKolor 5.0.1，Copyright (c) 2025 Jordon de Hoog，MIT License。完整许可来自上游 5.0.1 标签的 [LICENSE](https://github.com/jordond/MaterialKolor/blob/5.0.1/LICENSE)，随 APK 保留。

## 番茄与小说内容

番茄免费小说是独立的专有应用，与番茄助手无官方关联。公开源码与安装包不包含宿主 APK、反编译样本、第三方下载器代码、小说正文或章节缓存。项目代码许可不授予宿主软件、商标或小说内容的权利。

原创部分采用 [Apache-2.0](LICENSE)，Copyright 2026 caixukun6817；项目版权说明见 [NOTICE](NOTICE)。
