@file:Suppress("DEPRECATION")

import com.android.build.gradle.api.ApkVariantOutput
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("org.jlleitschuh.gradle.ktlint") version "12.3.0"
}

// 应用名 / 版本号：用于 APK 文件名，例如 kino-1.0.3-4.apk
val apkBaseName = "kino"
val appVersionName = "1.0.5"
val appVersionCode = 6

android {
    namespace = "com.byteman.kino"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.byteman.kino"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val keystoreProperties = Properties()
            val keystorePropertiesFile = rootProject.file("keystore.properties")
            if (keystorePropertiesFile.exists()) {
                keystoreProperties.load(FileInputStream(keystorePropertiesFile))
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
                storeFile = keystoreProperties["storeFile"]?.let { file(it) }
                storePassword = keystoreProperties["storePassword"] as String
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes.add("/META-INF/AL2.0")
            excludes.add("/META-INF/LGPL2.1")
        }
    }

    sourceSets {
        getByName("main") {
            res.srcDirs("src/main/res")
        }
    }

    // 输出 APK 统一命名为 应用名-版本名-版本号.apk
    applicationVariants.all {
        outputs.all {
            (this as ApkVariantOutput).outputFileName =
                "$apkBaseName-$appVersionName-$appVersionCode.apk"
        }
    }
}
kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_1_8
    }
}
dependencies {
    implementation("androidx.compose.foundation:foundation-layout")
    val composeBom = platform("androidx.compose:compose-bom:2024.10.00")
    val roomVersion = "2.7.0"
    val coilVersion = "2.6.0"
    val lifecycleVersion = "2.8.2"

    implementation(composeBom)

    // AndroidX Core & Activity Compose
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.fragment:fragment-ktx:1.8.2")
    implementation("androidx.core:core-splashscreen:1.0.1")

    // Compose for TV：tv-material 自带 tv-foundation，无需单独引入
    implementation("androidx.tv:tv-material:1.1.0")

    // Compose UI
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")

    // Navigation Compose
    implementation("androidx.navigation:navigation-compose:2.8.0")

    // Room
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // DataStore
    implementation("androidx.datastore:datastore-core:1.1.0")
    implementation("androidx.datastore:datastore-preferences-core:1.1.0")
    implementation("androidx.datastore:datastore-preferences:1.1.0")

    // ExoPlayer / media3
    implementation("androidx.media3:media3-exoplayer:1.12.0-rc01")
    // 在线源播放 m3u8（HLS）需要单独的扩展模块
    implementation("androidx.media3:media3-exoplayer-hls:1.12.0-rc01")
    implementation("androidx.media3:media3-datasource-okhttp:1.12.0-rc01")
    implementation("androidx.media3:media3-ui:1.12.0-rc01")
    implementation("androidx.media3:media3-ui-compose:1.12.0-rc01")
    implementation("androidx.media3:media3-ui-compose-material3:1.12.0-rc01")

    implementation("com.materialkolor:material-kolor:2.1.1")

    // Coil image loading
    implementation("io.coil-kt:coil:$coilVersion")
    implementation("io.coil-kt:coil-compose:$coilVersion")

    // EchoHub 在线源网络层（显式声明，避免只依赖 Coil / media3 的传递依赖）
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Lifecycle
    implementation("androidx.lifecycle:lifecycle-runtime-compose:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:$lifecycleVersion")

    // MediaStore / Storage helpers
    implementation("androidx.documentfile:documentfile:1.0.1")

    // Hoplite config library（读取 resources/application.yml）
    implementation("com.sksamuel.hoplite:hoplite-core:2.9.0")
    implementation("com.sksamuel.hoplite:hoplite-yaml:2.9.0")

    // Test
    testImplementation("junit:junit:4.13.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.7.3")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.7.3")
}
ktlint {
    // 发现代码风格问题时，只警告，不中断构建
    ignoreFailures.set(true)
}
// tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
//    compilerOptions {
//        freeCompilerArgs.add("-Xopt-in=kotlin.RequiresOptIn")
//    }
// }

// 将本地 application.yml 复制到 assets，供 Hoplite 运行时读取
// 若文件不存在，assets 中也不会有该文件，刮削功能将不可用但应用正常运行
// tasks.register("copyCinewallConfig") {
//    val src = rootProject.file("application.yml")
//    val destDir = file("${projectDir}/src/main/resources")
//    val dest = file("${destDir}/application-prod.yml")
//    doLast {
//        destDir.mkdirs()
//        if (src.exists()) {
//            src.copyTo(dest, overwrite = true)
//            println("CineWall config copied to: ${dest.absolutePath}")
//        } else {
//            println("CineWall config not found at ${src.absolutePath}. Scraping will be disabled.")
//        }
//    }
// }
// tasks.named("preBuild") {
//    dependsOn("copyCinewallConfig")
// }
