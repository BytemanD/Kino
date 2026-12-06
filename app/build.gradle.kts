import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("androidx.navigation.safeargs")
    id("org.jlleitschuh.gradle.ktlint") version "12.3.0"
}

android {
    namespace = "com.cinewall.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.cinewall.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 3
        versionName = "1.0.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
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
}
kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_1_8
        freeCompilerArgs.add("-opt-in=androidx.media3.common.util.UnstableApi")
        freeCompilerArgs.addAll(listOf("-Xcontext-receivers", "-Xinline-classes"))
    }
}
dependencies {
    implementation("androidx.compose.foundation:foundation-layout")
    val composeBom = platform("androidx.compose:compose-bom:2024.10.00")
    val tvComposeVersion = "1.0.0"
    val roomVersion = "2.7.0"
//    val exoVersion = "2.18.7"
    val coilVersion = "2.6.0"
    val lifecycleVersion = "2.8.2"

    implementation(composeBom)

    // AndroidX Core & Activity Compose
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.fragment:fragment-ktx:1.8.2")
    implementation("androidx.core:core-splashscreen:1.0.1")

    // Compose for TV
    implementation("androidx.tv:tv-material:1.1.0")
    implementation("androidx.tv:tv-foundation:$tvComposeVersion")

    // Compose UI
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.runtime:runtime-livedata")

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
//    implementation("androidx.datastore:datastore-preferences-rxjava3:1.3.0")

    // ExoPlayer
//    implementation("com.google.android.exoplayer:exoplayer:$exoVersion")
//    implementation("com.google.android.exoplayer:extension-okhttp:$exoVersion")
    // ExoPlayer New
    implementation("androidx.media3:media3-exoplayer:1.12.0-rc01")
    implementation("androidx.media3:media3-datasource-okhttp:1.12.0-rc01")
    implementation("androidx.media3:media3-ui:1.12.0-rc01")
    implementation("androidx.media3:media3-ui-compose:1.12.0-rc01")
    implementation("androidx.media3:media3-ui-compose-material3:1.12.0-rc01")

    implementation("com.materialkolor:material-kolor:2.1.1")

    // Coil image loading
    implementation("io.coil-kt:coil:$coilVersion")
    implementation("io.coil-kt:coil-compose:$coilVersion")

    // Lifecycle
    implementation("androidx.lifecycle:lifecycle-runtime-compose:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:$lifecycleVersion")

    // TV Leanback (for leanback utilities if needed)
    implementation("androidx.leanback:leanback:1.2.0")

    // MediaStore / Storage helpers
    implementation("androidx.media:media:1.7.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    // Hoplite config library (reads application.yml from assets at runtime)
    implementation("com.sksamuel.hoplite:hoplite-core:2.9.0")
    implementation("com.sksamuel.hoplite:hoplite-yaml:2.9.0")

    // Test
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
