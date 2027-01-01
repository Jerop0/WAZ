import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

/** Where the direct copy asks for its next version. */
val updateBase = "https://wazaker.amporia.net/api/v1"

android {
    namespace = "com.wadhakkir"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.wadhakkir"
        minSdk = 26
        targetSdk = 36
        // Single source of truth. Bump versionCode monotonically (never reset); use a
        // semantic versionName. See downloads/versions/README.md for the release procedure.
        // Only the round on the test device asks for another number (tools/device/update_round.py).
        versionCode = providers.gradleProperty("wazTestVersionCode").orNull?.toInt() ?: 12
        versionName = "1.2.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    // Two copies of one app: the same id, key and version. «direct» is the APK from us, which installs its own new
    // versions; «play» is the bundle for Google Play, which only Google may update.
    flavorDimensions += "dist"
    productFlavors {
        create("direct") {
            dimension = "dist"
            isDefault = true
        }
        create("play") { dimension = "dist" }
    }

    // Release signing comes only from the environment (GitHub Secrets in .github/workflows/android-release.yml).
    // Without it the release build stays unsigned; no keystore or password is ever stored in the repository.
    val releaseKeystore = System.getenv("WAZ_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.isFile }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = System.getenv("WAZ_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("WAZ_KEY_ALIAS")
                keyPassword = System.getenv("WAZ_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
            // The test server of the round on the test device (tools/device/update_round.py). A release never reads it.
            buildConfigField("String", "UPDATE_BASE", "\"${providers.gradleProperty("wazTestUpdateBase").getOrElse(updateBase)}\"")
        }
        release {
            buildConfigField("String", "UPDATE_BASE", "\"$updateBase\"")
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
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
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        // Release builds run the fatal lint checks too. Findings are reported; abortOnError = false means
        // that lint alone never fails a build, so read the report before publishing.
        abortOnError = false
        checkReleaseBuilds = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    bundle {
        // The app is Arabic only, and the in-app text must never wait for a language download.
        language { enableSplit = false }
    }
}

/** Google Play removes an app that can install apps by itself, so the bundle for it is never built with these permissions. */
abstract class CheckPlayManifest : DefaultTask() {
    @get:InputFile
    abstract val manifest: RegularFileProperty

    @TaskAction
    fun check() {
        val text = manifest.get().asFile.readText()
        val found = listOf("REQUEST_INSTALL_PACKAGES", "UPDATE_PACKAGES_WITHOUT_USER_ACTION", "com.wadhakkir.update.InstallAnswer").filter { it in text }
        if (found.isNotEmpty()) throw GradleException("The play build must not contain: $found")
    }
}

androidComponents {
    onVariants(selector().withFlavor("dist" to "play")) { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val check = tasks.register<CheckPlayManifest>("verifyManifestOf$name") { manifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)) }
        tasks.matching { it.name == "bundle$name" || it.name == "assemble$name" || it.name == "test${name}UnitTest" }.configureEach { dependsOn(check) }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.ui)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.androidx.profileinstaller)
    "playImplementation"(libs.play.app.update)

    testImplementation(libs.junit)
    // Real org.json for JVM unit tests (the android.jar stubs throw); production uses the platform one.
    testImplementation(libs.org.json)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)

    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
