pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // 仅用于图表库 MPAndroidChart 4.x（View 版 MPChartLib）。运行时不需要网络。
        maven("https://jitpack.io") {
            content {
                includeGroup("com.github.PhilJay.MPAndroidChart")
            }
        }
    }
}

rootProject.name = "LedgerLite"
include(":app")
// Test-only notification fixture variants (com.tencent.mm / com.eg.android.AlipayGphone /
// com.ledgerlite.fixture.other). They are never installed by LedgerLite itself.
include(":fixture")
