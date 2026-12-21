plugins {
    alias(libs.plugins.android.library)
    `maven-publish`
}

android {
    namespace = "io.github.vivekkumar9798.launcher"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 24
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    resourcePrefix = "vrlauncher_"
    buildFeatures {
        viewBinding = true
    }
    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

kotlin {
    explicitApi()
}

dependencies {
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    // Android's org.json is a stub in local unit tests.
    testImplementation(libs.json)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
}

// JitPack runs publishToMavenLocal and serves this as com.github.vivekkumar9798:VRLauncherRestriction:<tag>.
publishing {
    publications {
        register<MavenPublication>("release") {
            groupId = "com.github.vivekkumar9798"
            artifactId = "VRLauncherRestriction"
            version = providers.environmentVariable("VERSION").getOrElse("0.3.0")
            afterEvaluate { from(components["release"]) }
        }
    }
}
