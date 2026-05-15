// app/build.gradle.kts

plugins {
    id("com.android.application")
}

android {
    namespace = "com.placement.predictor"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.placement.predictor"
        minSdk = 23
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

dependencies {

    // Core Android UI
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")

    // RecyclerView (for history, lists, dashboard UI)
    implementation("androidx.recyclerview:recyclerview:1.3.2")

    // Optional but useful for future expansion
    implementation("androidx.activity:activity:1.8.0")
    implementation("androidx.fragment:fragment:1.6.2")
    implementation(libs.monitor)
    implementation(libs.firebase.firestore)
    implementation(libs.androidx.junit)
    testImplementation(libs.junit.junit)
    androidTestImplementation(libs.testng)
}