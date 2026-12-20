plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val xtcShareSdkFile = file("libs/xtc-share-sdk.aar")
val xtcShareAppKey = providers.gradleProperty("xtcShareAppKey")
    .orElse(providers.environmentVariable("XTC_SHARE_APP_KEY"))
    .getOrElse("")
val escapedXtcShareAppKey = xtcShareAppKey
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")
    .replace("\n", "")

android {
    namespace = "cn.clbox.toolbox"
    compileSdk = 35

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "cn.clbox.toolbox"
        minSdk = 23
        targetSdk = 28
        versionCode = 220
        versionName = "2.2.0"
        buildConfigField("String", "XTC_SHARE_APP_KEY", "\"$escapedXtcShareAppKey\"")
        buildConfigField("boolean", "XTC_SHARE_SDK_PRESENT", xtcShareSdkFile.exists().toString())
    }

    val releaseStore = System.getenv("CLBOX_KEYSTORE_PATH")
    if (!releaseStore.isNullOrBlank()) {
        signingConfigs {
            create("personalRelease") {
                storeFile = file(releaseStore)
                storePassword = System.getenv("CLBOX_STORE_PASSWORD")
                keyAlias = System.getenv("CLBOX_KEY_ALIAS")
                keyPassword = System.getenv("CLBOX_KEY_PASSWORD")
                storeType = "PKCS12"
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }
    buildTypes {
        release {
            if (!releaseStore.isNullOrBlank()) signingConfig = signingConfigs.getByName("personalRelease")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources.excludes += setOf(
            "META-INF/DEPENDENCIES",
            "META-INF/LICENSE*",
            "META-INF/NOTICE*"
        )
    }
}

dependencies {
    implementation("androidx.core:core:1.15.0")
    testImplementation("junit:junit:4.13.2")
    if (xtcShareSdkFile.exists()) {
        implementation(files(xtcShareSdkFile))
    }
}
