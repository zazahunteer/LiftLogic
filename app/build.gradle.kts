import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
}

// A debug build often has the same package name and the usual debug key as another copy of the app, and Google accepts such a pair in one
// project only. A key of its own makes the debug build of this app different.
// Without the file nothing changes: the usual debug key signs the app.
val ownDebugKey = File(System.getProperty("user.home"), "keys/liftlogic-debug.keystore")

// Firebase needs the file app/google-services.json (see README.md).
// Without the file the project still builds, and the app shows a setup message.
// The qa build always has its own file, src/qa/google-services.json.
googleServices {
    missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN
}

android {
    namespace = "com.liftlogic.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.liftlogic.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (ownDebugKey.exists()) {
            getByName("debug") {
                storeFile = ownDebugKey
                storePassword = "android"
                keyAlias = "liftlogicdebug"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        // For checks on an emulator: installs next to the real app and can only reach the local
        // Firebase emulators, because src/qa/google-services.json describes a project that does not exist.
        create("qa") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".qa"
            matchingFallbacks += "debug"
            // Shrunk like the release build, so the UI tests can check that too: -Pshrink
            isMinifyEnabled = providers.gradleProperty("shrink").isPresent
            isShrinkResources = isMinifyEnabled
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // A debuggable app runs much slower than the real one (-Pmeasure), and R8 leaves its names alone.
            isDebuggable = !isMinifyEnabled && !providers.gradleProperty("measure").isPresent
            configure<CrashlyticsExtension> {
                mappingFileUploadEnabled = false
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Crash reports need mapping.txt to show the real names. Without the file there is nowhere to send it.
            configure<CrashlyticsExtension> {
                mappingFileUploadEnabled = file("google-services.json").exists()
            }
        }
    }

    sourceSets {
        getByName("qa") {
            manifest.srcFile("src/debug/AndroidManifest.xml")
            java.directories.add("src/debug/java")
            res.directories.add("src/debug/res")
            assets.directories.add("src/debug/assets")
        }
    }

    bundle {
        language {
            // Google Play would send only the languages of the phone, but Preferences offers all of them.
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    // Screens and design
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.core:core:1.18.0")
    implementation("androidx.activity:activity:1.13.1")
    implementation("androidx.fragment:fragment:1.9.2")
    implementation("androidx.recyclerview:recyclerview:1.4.0")

    // Credential Manager: stable versions documented by Firebase; no legacy GoogleSignIn API.
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")

    implementation("com.google.code.gson:gson:2.15.0") // durable local session journal

    // Background work once a day
    implementation("androidx.work:work-runtime:2.12.0")

    // Firebase: login, cloud database, AI coach (Gemini)
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-ai")
    // Crash reports, only after the user agrees. Without Google Analytics.
    implementation("com.google.firebase:firebase-crashlytics")
    // Proves to Firebase that a request comes from the real app. The built-in AI refuses other requests.
    "releaseImplementation"("com.google.firebase:firebase-appcheck-playintegrity")
    "debugImplementation"("com.google.firebase:firebase-appcheck-debug")
    "qaImplementation"("com.google.firebase:firebase-appcheck-debug")

    // Needed to call the AI model from Java
    implementation("com.google.guava:guava:31.0.1-android")
    implementation("org.reactivestreams:reactive-streams:1.0.4")

    // Tests of the algorithms, they run on the computer
    testImplementation("junit:junit:4.13.2")
    // Android's org.json is only a stub in computer tests; the AI adapters' JSON code needs the real one.
    testImplementation("org.json:json:20240303")
}
