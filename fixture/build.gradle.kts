plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

// Test-only helper. The three flavors let an emulator receive notifications that
// really come from the packages LedgerLite filters on, without installing real payment apps.
// Do not install the wechat/alipay fixture next to the real apps on a personal phone.
android {
    namespace = "com.ledgerlite.fixture"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0-fixture"
        resValue("string", "app_name", "通知夹具")
    }

    flavorDimensions += "source"
    productFlavors {
        create("wechat") {
            dimension = "source"
            applicationId = "com.tencent.mm"
            resValue("string", "fixture_source", "wechat")
        }
        create("alipay") {
            dimension = "source"
            applicationId = "com.eg.android.AlipayGphone"
            resValue("string", "fixture_source", "alipay")
        }
        create("other") {
            dimension = "source"
            applicationId = "com.ledgerlite.fixture.other"
            resValue("string", "fixture_source", "other")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
}
