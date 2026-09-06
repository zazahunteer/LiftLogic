import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
}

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

    buildTypes {
        // For checks on an emulator: installs next to the real app and can only reach the local
        // Firebase emulators, because src/qa/google-services.json describes a project that does not exist.
        create("qa") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".qa"
            matchingFallbacks += "debug"
        }
        release {
            isMinifyEnabled = false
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
    implementation("androidx.activity:activity:1.13.0")
    implementation("androidx.fragment:fragment:1.9.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")

    implementation("com.google.code.gson:gson:2.14.0") // durable local session journal

    // Background work once a day
    implementation("androidx.work:work-runtime:2.11.2")

    // Firebase: login and cloud database
    implementation(platform("com.google.firebase:firebase-bom:34.18.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    // Proves to Firebase that a request comes from the real app.
    "releaseImplementation"("com.google.firebase:firebase-appcheck-playintegrity")
    "debugImplementation"("com.google.firebase:firebase-appcheck-debug")
    "qaImplementation"("com.google.firebase:firebase-appcheck-debug")

    // Tests of the algorithms, they run on the computer
    testImplementation("junit:junit:4.13.2")
}
