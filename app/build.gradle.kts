import java.util.Properties

// release 版の署名。鍵とパスワードはプロジェクトの外（ホームの .meow-task-signing）に置き、
// tools/make-release-key.ps1 で作る。ない間は署名なしの APK になる
val releaseSigning = File(System.getProperty("user.home"), ".meow-task-signing/signing.properties")

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "com.meowtask.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.meowtask.app"
        minSdk = 31
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.0"
    }

    signingConfigs {
        if (releaseSigning.isFile) {
            create("release") {
                val p = Properties().apply { releaseSigning.inputStream().use(::load) }
                storeFile = File(releaseSigning.parentFile, p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // 試作版は別のアプリとして入る（release 版のデータに触らない）
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.room.runtime)
    implementation(libs.sqlite.framework)
    // バックアップの JSON。コンパイラプラグインは使わない
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
}
