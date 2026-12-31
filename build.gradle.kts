// AGP に内蔵の Kotlin を 2.4.21 にする（Room などの部品を、Shiori で取得済みの組み合わせにそろえる）
buildscript {
    dependencies {
        classpath(libs.kotlin.gradlePlugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}
