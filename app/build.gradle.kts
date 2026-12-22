import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// رقم الإصدار من رقم البناء على GitHub عشان كل نسخة تتسطب فوق اللي قبلها
val buildNumber: Int = (System.getenv("VERSION_CODE") ?: "1").toInt()
val signingKeystorePath: String? = System.getenv("SIGNING_KEYSTORE_PATH")
// مفتاح التجربة الثابت اللي البناء على GitHub بيحفظه (كلمة السر الافتراضية بتاعة أندرويد للتجربة، مش سر)
val debugKeystorePath: String? = System.getenv("DEBUG_KEYSTORE_PATH")

android {
    namespace = "com.hayyalasalah"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hayyaalalfalah.app"
        minSdk = 26
        targetSdk = 36
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (debugKeystorePath != null) {
            create("ci") {
                storeFile = file(debugKeystorePath)
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        create("release") {
            if (signingKeystorePath != null) {
                storeFile = file(signingKeystorePath)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (debugKeystorePath != null) signingConfig = signingConfigs.getByName("ci")
        }
        release {
            // ملحوظة 20 (أ): R8 بيصغّر الكود ويخفيه (تنبيه Play)، وملف mapping بيتحط جوه الـ AAB لوحده عشان جوجل تقرا الأعطال
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signingKeystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }

    testOptions {
        unitTests.all {
            it.testLogging {
                events("failed")
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            }
        }
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    testImplementation(libs.junit)
    // b3: تجربة فتح صفحات المصحف على أكتر من إصدار أندرويد (محاكي في البناء)
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    // نسخة 5: صور للشاشات من المحاكي عشان نشوف الشكل قبل النشر
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
