import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.sayyanaty.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.sayyanaty.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 161
        versionName = "1.6.1"
        resourceConfigurations += listOf("ar", "en")
    }

    signingConfigs {
        create("release") {
            // الباسورد ومسار المفتاح بره الريبو: ~/.sayyanaty/signing.properties
            val props = Properties()
            val f = file(System.getProperty("user.home") + "/.sayyanaty/signing.properties")
            if (f.exists()) f.inputStream().use { props.load(it) }
            storeFile = file(
                props.getProperty("storeFile")
                    ?: (System.getProperty("user.home") + "/.sayyanaty/sayyanaty-release.jks")
            )
            storePassword = props.getProperty("storePassword")
            keyAlias = props.getProperty("keyAlias") ?: "sayyanaty-release"
            keyPassword = props.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug { isMinifyEnabled = false }
        // نسخة release حقيقية: R8 + تقليص الموارد، موقّعة بمفتاح الإصدار (مش الديبج).
        // المفتاح والباسورد بره الريبو في ~/.sayyanaty/signing.properties
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-analytics")
    testImplementation("junit:junit:4.13.2")
}
