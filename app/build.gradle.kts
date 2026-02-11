
val ktor_version: String by project
val markwon_version: String by project


plugins {
    alias(libs.plugins.android.application)
    id("com.chaquo.python")
}

android {
    namespace = "org.ciploDown"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "org.ciploDown"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "v1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
    }
}

chaquopy {
    defaultConfig{
        version = "3.12"
        buildPython("/usr/bin/python3")
        pip{
            install("yt-dlp")
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)



    /** * EXTERNAL RESOURCE MANIFEST
     * ID: ffmpeg-kit-full-gpl
     * VERSION: 6.0-2.LTS
     * SOURCE: https://artifactory.appodeal.com/appodeal-public/com/arthenica/ffmpeg-kit-full-gpl/6.0-2.LTS/
     */
    implementation(files("libs/ffmpeg-kit-full-gpl-6.0-2.LTS.aar"))
    implementation("com.arthenica:smart-exception-java:0.2.1")

    implementation("io.ktor:ktor-client-android:${ktor_version}")
    implementation("io.ktor:ktor-client-core:${ktor_version}")
    implementation("io.ktor:ktor-client-cio:${ktor_version}")


    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.10.0")


    implementation("io.noties.markwon:core:${markwon_version}")
    implementation("io.noties.markwon:ext-tables:${markwon_version}")
    implementation("io.noties.markwon:image:${markwon_version}")
    implementation("io.noties.markwon:linkify:${markwon_version}")
    implementation("io.noties.markwon:recycler:${markwon_version}")
    implementation("io.noties.markwon:recycler-table:${markwon_version}")
    implementation("com.caverock:androidsvg:1.4")
    implementation("pl.droidsonroids.gif:android-gif-drawable:1.2.30")


    implementation("com.github.bumptech.glide:glide:5.0.5")

}