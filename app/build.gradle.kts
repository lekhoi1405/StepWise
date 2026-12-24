import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.services) apply false
}

if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
}

val facebookProperties = Properties()
providers.fileContents(layout.projectDirectory.file("facebook.local.properties")).asText.orNull
    ?.reader()?.use { facebookProperties.load(it) }
val facebookAppId = facebookProperties.getProperty("appId", "").trim()
val facebookClientToken = facebookProperties.getProperty("clientToken", "").trim()
val facebookConfigured = facebookAppId.matches(Regex("[0-9]+")) &&
    facebookClientToken.matches(Regex("[A-Za-z0-9]+"))

android {
    namespace = "com.example.stepwise"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.stepwise"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        resValue("string", "facebook_app_id", if (facebookConfigured) facebookAppId else "")
        resValue("string", "facebook_client_token", if (facebookConfigured) facebookClientToken else "")
        resValue(
            "string", "facebook_login_scheme",
            if (facebookConfigured) "fb$facebookAppId" else "stepwise-facebook-unconfigured"
        )
        manifestPlaceholders["facebookConfigured"] = facebookConfigured

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        viewBinding = true
        resValues = true
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation("org.maplibre.gl:android-sdk-opengl:13.0.0")
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation("androidx.work:work-runtime:2.12.0")

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.database)
    implementation("com.google.firebase:firebase-ai")
    implementation("com.google.firebase:firebase-appcheck")
    implementation("com.google.firebase:firebase-appcheck-playintegrity")
    debugImplementation("com.google.firebase:firebase-appcheck-debug")

    // Guava & Reactive Streams (dùng cho FutureCallback, Futures trên Java)
    implementation("com.google.guava:guava:33.3.1-android")
    implementation("org.reactivestreams:reactive-streams:1.0.4")

    // Auth & Login
    implementation(libs.credentials.core)
    implementation(libs.credentials.play.services.auth)
    implementation(libs.google.id)
    implementation(libs.facebook.login)

    // TensorFlow Lite & Location
    implementation("org.tensorflow:tensorflow-lite:2.16.1")
    implementation("org.tensorflow:tensorflow-lite-support:0.4.4") {
        exclude(group = "org.tensorflow", module = "tensorflow-lite-support-api")
    }
    implementation("com.google.android.gms:play-services-location:21.4.0")

    // Thời tiết (INT-01, INT-02)
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
