import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 워크플로가 $HOME/.android/debug.keystore로 복원한 고정 서명 키를 명시적으로 쓴다.
// (Ubuntu 24.04+ 러너의 XDG_CONFIG_HOME 때문에 AGP 기본 debug keystore 경로가
//  ~/.config/.android로 바뀌어 복원한 키가 무시되는 문제를 막는다.)
val fixedDebugKeystore: File? = (System.getenv("HOME") ?: System.getProperty("user.home"))
    ?.let { File(it, ".android/debug.keystore") }
    ?.takeIf { it.isFile }

android {
    namespace = "com.junghyun.koreatvplayer"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.junghyun.koreatvplayer"
        minSdk = 21
        targetSdk = 34
        versionCode = 15
        versionName = "1.14"
    }

    signingConfigs {
        if (fixedDebugKeystore != null) {
            create("fixedDebug") {
                storeFile = fixedDebugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (fixedDebugKeystore != null) {
                signingConfig = signingConfigs.getByName("fixedDebug")
            }
        }
        release {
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
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")

    val media3Version = "1.4.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
}
