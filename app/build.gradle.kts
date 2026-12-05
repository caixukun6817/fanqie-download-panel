import java.io.File
import java.security.MessageDigest
import java.util.LinkedHashMap

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.dsh.fanqie.panel"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "io.github.caixukun6817.fanqieassistant"
        minSdk = 29
        targetSdk = 35
        versionCode = 19
        versionName = "0.2.8"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            merges += "META-INF/xposed/*"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isDebuggable = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.create("projectRelease") {
                storeFile = rootProject.file("signing/fanqie-panel.jks")
                storePassword = System.getenv("FQ_SIGNING_PASS")
                keyAlias = "fanqie-panel"
                keyPassword = System.getenv("FQ_SIGNING_PASS")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }
}

val composeVersion = "1.12.0"
val material3Version = "1.4.0"
val activityVersion = "1.13.0"
val lifecycleVersion = "2.11.0"
val savedStateVersion = "1.4.0"

dependencyLocking {
    lockAllConfigurations()
}

configurations.configureEach {
    // Apply the Android window-size-class choice to every AGP artifact view too.
    exclude(group = "org.jetbrains.compose.material3", module = "material3-window-size-class")
    exclude(group = "org.jetbrains.compose.material3", module = "material3-window-size-class-android")
}

fun org.gradle.api.artifacts.ExternalModuleDependency.strict(version: String) {
    version {
        strictly(version)
    }
}

fun org.gradle.api.artifacts.ExternalModuleDependency.excludeMiuixWindowSizeArtifacts() {
    exclude(group = "org.jetbrains.compose.material3", module = "material3-window-size-class")
    exclude(group = "org.jetbrains.compose.material3", module = "material3-window-size-class-android")
}

dependencies {
    // Keep the Compose 1.12.0 line explicit. The 2026.08 BOM's atomic Material3
    // constraint upgrades 1.4.0 to 1.5.0-alpha22, which is not this project's
    // declared Material3 API baseline, so this build intentionally does not use it.
    implementation("androidx.compose.runtime:runtime:$composeVersion") {
        strict(composeVersion)
    }
    implementation("androidx.compose.runtime:runtime-saveable:$composeVersion") {
        strict(composeVersion)
    }
    implementation("androidx.compose.ui:ui:$composeVersion") {
        strict(composeVersion)
    }
    implementation("androidx.compose.ui:ui-text:$composeVersion") {
        strict(composeVersion)
    }
    implementation("androidx.compose.ui:ui-graphics:$composeVersion") {
        strict(composeVersion)
    }
    implementation("androidx.compose.ui:ui-unit:$composeVersion") {
        strict(composeVersion)
    }
    implementation("androidx.compose.ui:ui-util:$composeVersion") {
        strict(composeVersion)
    }
    implementation("androidx.compose.ui:ui-geometry:$composeVersion") {
        strict(composeVersion)
    }
    implementation("androidx.compose.foundation:foundation:$composeVersion") {
        strict(composeVersion)
    }
    implementation("androidx.compose.foundation:foundation-layout:$composeVersion") {
        strict(composeVersion)
    }
    implementation("androidx.compose.animation:animation:$composeVersion") {
        strict(composeVersion)
    }
    implementation("androidx.compose.animation:animation-core:$composeVersion") {
        strict(composeVersion)
    }

    implementation("androidx.compose.material3:material3:$material3Version") {
        strict(material3Version)
    }
    implementation("androidx.compose.material3:material3-window-size-class:$material3Version") {
        strict(material3Version)
    }
    implementation("androidx.activity:activity-compose:$activityVersion") {
        strict(activityVersion)
    }
    implementation("androidx.lifecycle:lifecycle-runtime-compose:$lifecycleVersion") {
        strict(lifecycleVersion)
    }
    implementation("androidx.savedstate:savedstate-compose:$savedStateVersion") {
        strict(savedStateVersion)
    }
    implementation("top.yukonga.miuix.kmp:miuix-ui:0.9.4") {
        excludeMiuixWindowSizeArtifacts()
    }
    implementation("top.yukonga.miuix.kmp:miuix-preference:0.9.4") {
        excludeMiuixWindowSizeArtifacts()
    }

    // API 102 is supplied by LSPosed at runtime and must not be packaged.
    // Put the compile-only jar at libs/ or provide LIBXPOSED_API_JAR locally.
    val api102Jar = System.getenv("LIBXPOSED_API_JAR")?.let { rootProject.file(it) }
        ?: rootProject.file("libs/libxposed-api-102.0.0.jar")
    compileOnly(files(api102Jar))
}

tasks.register("exportResolvedDependencies") {
    group = "verification"
    description = "Resolve release classpaths and export artifact/POM SHA-256 inventory."
    doLast {
        val configurations = listOf("releaseCompileClasspath", "releaseRuntimeClasspath")
        val outputDir = rootProject.file(providers.gradleProperty("resolvedDependencyOutput").orElse("build/resolved").get())
        val reportFile = rootProject.layout.buildDirectory.file("dependency-inventory.json").get().asFile
        outputDir.mkdirs()
        reportFile.parentFile.mkdirs()
        val gradleCache = gradle.gradleUserHomeDir.resolve("caches/modules-2/files-2.1")
        val rows = LinkedHashMap<String, MutableMap<String, Any?>>()
        fun sha256(file: java.io.File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(1024 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
        fun json(value: Any?): String = when (value) {
            null -> "null"
            is Boolean, is Number -> value.toString()
            else -> "\"${value.toString().replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")}\""
        }
        for (configurationName in configurations) {
            val configuration = project.configurations.getByName(configurationName)
            for (artifact in configuration.resolvedConfiguration.resolvedArtifacts) {
                val id = artifact.moduleVersion.id
                val key = "${id.group}:${id.name}:${id.version}:${artifact.file.name}"
                val cachePath = gradleCache.resolve(id.group).resolve(id.name).resolve(id.version)
                val pom = cachePath.walkTopDown().firstOrNull { it.isFile && it.name == "${id.name}-${id.version}.pom" }
                val targetDir = outputDir.resolve(id.group.replace('.', '/')).resolve(id.name).resolve(id.version)
                targetDir.mkdirs()
                val target = targetDir.resolve(artifact.file.name)
                if (!target.exists() || sha256(target) != sha256(artifact.file)) {
                    artifact.file.copyTo(target, overwrite = true)
                }
                val pomTarget = pom?.let {
                    val destination = targetDir.resolve(it.name)
                    if (!destination.exists() || sha256(destination) != sha256(it)) it.copyTo(destination, overwrite = true)
                    destination
                }
                val row = rows.getOrPut(key) {
                    linkedMapOf(
                        "group" to id.group,
                        "name" to id.name,
                        "version" to id.version,
                        "file" to target.relativeTo(outputDir).invariantSeparatorsPath,
                        "bytes" to target.length(),
                        "sha256" to sha256(target),
                        "pom" to pomTarget?.relativeTo(outputDir)?.invariantSeparatorsPath,
                        "pomSha256" to pomTarget?.let(::sha256),
                        "configurations" to linkedSetOf<String>()
                    )
                }
                @Suppress("UNCHECKED_CAST")
                (row["configurations"] as MutableSet<String>).add(configurationName)
            }
        }
        val entries = rows.values.sortedWith(compareBy({ it["group"].toString() }, { it["name"].toString() }, { it["version"].toString() }))
        reportFile.writeText(buildString {
            append("{\n  \"generatedBy\": \"exportResolvedDependencies\",\n")
            append("  \"gradleUserHome\": ").append(json(gradle.gradleUserHomeDir.absolutePath)).append(",\n")
            append("  \"resolvedRoot\": ").append(json(outputDir.absolutePath)).append(",\n  \"artifacts\": [\n")
            entries.forEachIndexed { index, row ->
                append("    {")
                val fields = row.filterKeys { it != "configurations" }
                fields.entries.forEachIndexed { fieldIndex, entry ->
                    if (fieldIndex > 0) append(", ")
                    append(json(entry.key)).append(": ")
                    when (val value = entry.value) {
                        is Iterable<*> -> append("[").append(value.joinToString(",") { json(it) }).append("]")
                        else -> append(json(value))
                    }
                }
                append(", \"configurations\": [")
                @Suppress("UNCHECKED_CAST")
                append((row["configurations"] as Set<String>).sorted().joinToString(",") { json(it) })
                append("]}")
                if (index + 1 < entries.size) append(",")
                append("\n")
            }
            append("  ]\n}\n")
        })
        println("RESOLVED_DEPENDENCY_ARTIFACTS=${entries.size}")
        println("DEPENDENCY_INVENTORY=${reportFile.absolutePath}")
    }
}
