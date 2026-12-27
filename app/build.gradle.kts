import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * 릴리스 서명 정보는 저장소 밖(/workspace/android-apps/.keys)에 둔다.
 *  - 파일: yeoboseyo-keystore.properties → 환경변수(YEOBOSEYO_STORE_FILE 등) 순서로 읽는다.
 *  - 키가 없으면 unsigned 로 빌드한다(클린 체크아웃 대비).
 */
val keystorePropertiesFile = rootProject.file("../.keys/yeoboseyo-keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

fun secret(key: String, env: String): String? =
    keystoreProperties.getProperty(key)?.takeIf { it.isNotBlank() }
        ?: System.getenv(env)?.takeIf { it.isNotBlank() }

val releaseStoreFile: File? = run {
    val raw = secret("storeFile", "YEOBOSEYO_STORE_FILE") ?: return@run null
    val file = File(raw)
    if (file.isAbsolute) file else rootProject.file(raw)
}

val hasReleaseKeystore = releaseStoreFile?.exists() == true

android {
    namespace = "com.dogyeom.yeoboseyo"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dogyeom.yeoboseyo"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "1.5.4"
    }

    signingConfigs {
        create("release") {
            if (hasReleaseKeystore) {
                storeFile = releaseStoreFile
                storePassword = secret("storePassword", "YEOBOSEYO_STORE_PASSWORD")
                keyAlias = secret("keyAlias", "YEOBOSEYO_KEY_ALIAS") ?: "yeoboseyo"
                keyPassword = secret("keyPassword", "YEOBOSEYO_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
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
        freeCompilerArgs += "-opt-in=kotlin.RequiresOptIn"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")

    val composeBom = platform("androidx.compose:compose-bom:2024.09.02")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    testImplementation("junit:junit:4.13.2")
}
