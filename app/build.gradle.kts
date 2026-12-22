plugins {
    alias(libs.plugins.application)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.yp.jupiter.app"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.yp.jupiter"
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        minSdk = 29
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    // Connected tests uninstall their target. Keep the developer's installed library intact.
    buildTypes.getByName("debug") {
        if (providers.gradleProperty("jupiterIsolatedTest").isPresent) applicationIdSuffix = ".instrumented"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":data-local"))
    implementation(project(":playback"))
    implementation(project(":ui-mobile"))
    implementation(libs.coroutines.android)
    implementation(libs.hilt)
    ksp(libs.hilt.compiler)
    implementation(platform(libs.compose.bom))
    implementation(libs.activity)
    implementation(libs.compose.ui)
    implementation(libs.lifecycle)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(libs.android.test)
    androidTestImplementation(libs.android.runner)
    androidTestImplementation(libs.espresso)
    androidTestImplementation(libs.media.session)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test)
}
