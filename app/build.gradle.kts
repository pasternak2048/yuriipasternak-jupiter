plugins {
    alias(libs.plugins.application)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.yp.jupiter.app"
    compileSdk = 37
    // Language switching must work offline, including installs generated from a bundle.
    bundle.language.enableSplit = false
    defaultConfig {
        applicationId = "com.yp.jupiter"
        targetSdk = 37
        versionCode = providers.environmentVariable("VERSION_CODE").orNull?.toInt() ?: 38
        versionName = providers.environmentVariable("VERSION_NAME").orNull ?: "0.6.1"
        minSdk = 29
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true; buildConfig = true }
    providers.environmentVariable("KEYSTORE_PATH").orNull?.let { path ->
        val releaseKey = signingConfigs.create("release") {
            storeFile = file(path)
            storePassword = providers.environmentVariable("KEYSTORE_PASSWORD").get()
            keyAlias = providers.environmentVariable("KEY_ALIAS").get()
            keyPassword = providers.environmentVariable("KEY_PASSWORD").get()
        }
        buildTypes.getByName("release") { signingConfig = releaseKey }
    }
    // Connected tests uninstall their target. Keep the developer's installed library intact.
    buildTypes.getByName("debug") {
        if (providers.gradleProperty("jupiterIsolatedTest").isPresent) applicationIdSuffix = ".instrumented"
    }
    val receiverId = providers.gradleProperty("jupiterCastReceiverId")
        .orElse(providers.environmentVariable("JUPITER_CAST_RECEIVER_ID")).orNull.orEmpty().trim()
    require(receiverId.isEmpty() || receiverId.matches(Regex("[0-9a-fA-F]{8}"))) { "Invalid Cast receiver ID" }
    // Keep existing debug/release tasks and artifacts entirely offline.
    for (base in listOf("debug", "release")) {
        val variant = "cast" + base.replaceFirstChar { it.uppercase() }
        buildTypes.create(variant) {
            initWith(buildTypes.getByName(base))
            matchingFallbacks += base
            applicationIdSuffix = ".cast"
            buildConfigField("String", "CAST_RECEIVER_ID", "\"$receiverId\"")
        }
        sourceSets.getByName(variant) {
            manifest.srcFile("src/cast/AndroidManifest.xml")
            res.srcDir("src/cast/res")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

androidComponents.onVariants { variant ->
    val output = if (variant.buildType?.startsWith("cast") == true) "cast" else "offline"
    variant.sources.kotlin?.addStaticSourceDirectory("src/$output/kotlin")
}

dependencies {
    for (variant in listOf("castDebug", "castRelease")) {
        add("${variant}Implementation", "com.google.android.gms:play-services-cast-framework:22.3.1")
        add("${variant}Implementation", platform(libs.compose.bom))
        add("${variant}Implementation", "androidx.compose.material3:material3")
    }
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
