// Tests that use the app like a person does. They run in a process of their own, so they can close
// the app in the middle of a workout. They need a phone or an emulator and the local Firebase
// emulators (see README.md):  ./gradlew :uitests:connectedQaAndroidTest
plugins {
    id("com.android.test")
}

android {
    namespace = "com.liftlogic.uitests"
    compileSdk = 36
    targetProjectPath = ":app"
    experimentalProperties["android.experimental.self-instrumenting"] = true

    defaultConfig {
        // The tests choose the language of the app, which a shell command can do since Android 13.
        minSdk = 33
        targetSdk = 36
        testInstrumentationRunner = "com.liftlogic.uitests.Runner"
    }

    buildTypes {
        // The app for checks: it installs next to the real one and only knows the local emulators.
        create("qa") {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

androidComponents {
    beforeVariants { variant ->
        variant.enable = variant.buildType == "qa"
    }
}

dependencies {
    implementation("junit:junit:4.13.2")
}
