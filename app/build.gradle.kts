plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "app.sniff.seeker"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.sniff.seeker"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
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
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests {
            // The screenshot test draws real screens on a computer and needs the app's resources.
            isIncludeAndroidResources = true
            all {
                // Screenshots are only drawn when asked for: ./gradlew testDebugUnitTest -Pscreenshots
                it.systemProperty("sniff.screenshots", project.hasProperty("screenshots").toString())
                it.systemProperty("roborazzi.test.record", project.hasProperty("screenshots").toString())
            }
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    // Loads and caches token images (memory and disk) for the Explore list.
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.multimult)
    implementation(libs.seeker.connect)
    // Reads QR codes on the phone. No Google Play services needed.
    implementation(libs.zxing.core)
    testImplementation(libs.junit)
    // Android ships org.json on the phone. Plain JVM unit tests need the real library.
    testImplementation(libs.org.json)
    // Draws Compose screens to PNG files on a computer, for the screenshot test only.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.coil.test)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
