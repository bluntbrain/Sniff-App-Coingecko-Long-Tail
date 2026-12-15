import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// Release signing. Nothing secret lives in the repo: the values come from local.properties
// (gitignored) or from environment variables. See docs/SETUP.md, "Signed release build".
//   sniff.release.storeFile          or SNIFF_RELEASE_STORE_FILE          path to the keystore
//   sniff.release.keyAlias           or SNIFF_RELEASE_KEY_ALIAS           defaults to "sniff"
//   sniff.release.storePassword      or SNIFF_RELEASE_STORE_PASSWORD      the password itself, or
//   sniff.release.storePasswordFile  or SNIFF_RELEASE_STORE_PASSWORD_FILE a file holding only the password
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

fun releaseSetting(key: String, env: String): String? =
    (localProperties.getProperty(key) ?: System.getenv(env))?.trim()?.takeIf { it.isNotEmpty() }

val releaseStoreFile = releaseSetting("sniff.release.storeFile", "SNIFF_RELEASE_STORE_FILE")?.let { file(it) }
val releaseKeyAlias = releaseSetting("sniff.release.keyAlias", "SNIFF_RELEASE_KEY_ALIAS") ?: "sniff"
val releaseStorePassword = releaseSetting("sniff.release.storePassword", "SNIFF_RELEASE_STORE_PASSWORD")
    ?: releaseSetting("sniff.release.storePasswordFile", "SNIFF_RELEASE_STORE_PASSWORD_FILE")
        ?.let { file(it) }?.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.isNotEmpty() }
val releaseSigningReady = releaseStoreFile?.isFile == true && releaseStorePassword != null

android {
    namespace = "app.sniff.seeker"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.sniff.seeker"
        minSdk = 26
        targetSdk = 37
        versionCode = 9
        versionName = "1.2.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseSigningReady) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                // A PKCS12 keystore uses one password for the store and the key.
                keyPassword = releaseStorePassword
            }
        }
    }

    buildTypes {
        release {
            if (releaseSigningReady) signingConfig = signingConfigs.getByName("release")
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

// A release APK must be signed with the release key. Without the keystore the build stops
// here with a clear message, so an unsigned APK is never produced by accident.
gradle.taskGraph.whenReady {
    val packagesRelease = allTasks.any { task ->
        task.project == project && task.name.endsWith("Release") &&
            (task.name.startsWith("package") || task.name.startsWith("bundle") || task.name.startsWith("assemble"))
    }
    if (packagesRelease && !releaseSigningReady) {
        throw GradleException(
            "Release signing is not set up, so no release APK was built. Set sniff.release.storeFile and " +
                "sniff.release.storePasswordFile (or sniff.release.storePassword) in local.properties, or the " +
                "SNIFF_RELEASE_* environment variables. The keystore file must exist. See docs/SETUP.md.",
        )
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
