plugins {
    id("com.android.application")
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
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    // Screens and design
    implementation("androidx.appcompat:appcompat:1.7.1")

    implementation("com.google.code.gson:gson:2.13.2") // durable local session journal

    // Tests of the algorithms, they run on the computer
    testImplementation("junit:junit:4.13.2")
}
