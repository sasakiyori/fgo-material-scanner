import java.util.zip.ZipFile
import groovy.json.JsonSlurper

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.fgoscanner"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.fgoscanner"
        minSdk = 30
        targetSdk = 35
        versionCode = 3
        versionName = "0.1.1"
    }

    buildTypes {
        release {
            applicationIdSuffix = ".release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(platform("androidx.compose:compose-bom:2024.11.00"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.navigation:navigation-compose:2.8.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

// 在构建时从 Google AAR 中读取其内嵌的第三方声明，不把 SDK 二进制提交到仓库。
val noticeAssets = layout.buildDirectory.dir("generated/noticeAssets")
val collectNotices by tasks.registering {
    val libraries = configurations.named("releaseRuntimeClasspath")
    inputs.files(libraries)
    inputs.files(rootProject.file("LICENSE"), rootProject.file("THIRD_PARTY_NOTICES.md"))
    outputs.dir(noticeAssets)
    doLast {
        val directory = noticeAssets.get().dir("notices").asFile.apply { mkdirs() }
        rootProject.file("LICENSE").copyTo(directory.resolve("MIT.txt"), overwrite = true)
        rootProject.file("THIRD_PARTY_NOTICES.md").copyTo(directory.resolve("dependencies.txt"), overwrite = true)
        val notices = sortedSetOf<String>()
        for (aar in libraries.get().files.filter { it.extension == "aar" }) {
            ZipFile(aar).use { zip ->
                val index = zip.getEntry("third_party_licenses.json") ?: return@use
                val entries = zip.getInputStream(index).use { JsonSlurper().parse(it) } as Map<*, *>
                val data = zip.getInputStream(zip.getEntry("third_party_licenses.txt")).use { it.readBytes() }
                for ((name, value) in entries) {
                    val range = value as Map<*, *>
                    val start = (range["start"] as Number).toInt()
                    val length = (range["length"] as Number).toInt()
                    notices += "$name\n" + String(data, start, length, Charsets.UTF_8)
                }
            }
        }
        check(notices.isNotEmpty()) { "Missing SDK notices" }
        directory.resolve("sdk.txt").writeText(notices.joinToString("\n\n"))
    }
}
android.sourceSets["main"].assets.srcDir(noticeAssets)
tasks.named("preBuild") { dependsOn(collectNotices) }
