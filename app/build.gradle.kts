import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Every build gets a higher version code (seconds since 2025-01-01), so a phone always
// accepts the newest build as an update, whether it comes from Android Studio or the
// GitHub release. A fixed number would make Android refuse one as a "downgrade".
val buildTime: ZonedDateTime = ZonedDateTime.now()
val miseVersionCode = (buildTime.toEpochSecond() - 1_735_689_600L).toInt()
val miseVersionName = "0.1.0 (" + buildTime.format(DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)) + ")"

// GitHub repo ("owner/name") whose "updates" release phones download new versions from
// (publish-github-update.ps1 uploads them). The token to read it is entered on the phone.
val githubRepo = (findProperty("githubRepo") as String?) ?: "wysockiisaac-art/mise"

android {
    namespace = "app.mise"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.mise"
        minSdk = 26
        targetSdk = 35
        versionCode = miseVersionCode
        versionName = miseVersionName
        buildConfigField("String", "GITHUB_REPO", "\"$githubRepo\"")
    }

    buildTypes {
        debug {
            // Self-updating from the local server is for the debug builds passed around at home.
            buildConfigField("boolean", "SELF_UPDATE", "true")
        }
        release {
            buildConfigField("boolean", "SELF_UPDATE", "false")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

    testOptions {
        // Screenshot tests run the real app on Robolectric, which needs the app's resources.
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.systemProperty("roborazzi.test.record", "true") }
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/INDEX.LIST",
                "META-INF/*.kotlin_module",
                "META-INF/versions/9/previous-compilation-data.bin",
            )
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Builds the debug APK and puts it, named after its version, in build/github-update/ with a
// version.json describing it, for publish-github-update.ps1 to upload to the release.
tasks.register("prepareGitHubUpdate") {
    group = "distribution"
    description = "Builds the debug APK into build/github-update/ for the phone's in-app updater."
    dependsOn("assembleDebug")
    val apk = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk")
    val outDir = rootProject.layout.buildDirectory.dir("github-update")
    doLast {
        val dir = outDir.get().asFile.apply { deleteRecursively(); mkdirs() }
        val apkName = "mise-$miseVersionCode.apk"
        apk.get().asFile.copyTo(File(dir, apkName))
        File(dir, "version.json").writeText(
            """{"versionCode": $miseVersionCode, "versionName": "$miseVersionName", "apk": "$apkName"}""" + "\n",
        )
        println("Update ready: $miseVersionName (code $miseVersionCode) in $dir")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.jsoup)
    implementation(libs.coil.compose)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.pdfbox.android)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)

    // Screenshot tests (app/src/test/.../screenshots): Robolectric renders the app on the JVM.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
