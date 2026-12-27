plugins {
    alias(libs.plugins.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.yp.jupiter.playback"
    compileSdk = 37
    defaultConfig {
        minSdk = 29
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // Keep existing debug/release tasks and artifacts entirely offline.
    for (base in listOf("debug", "release")) {
        val variant = "cast" + base.replaceFirstChar { it.uppercase() }
        buildTypes.create(variant) {
            initWith(buildTypes.getByName(base))
            matchingFallbacks += base
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

androidComponents.beforeVariants(androidComponents.selector().withBuildType("castDebug")) {
    it.hostTests[com.android.build.api.variant.HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
}

androidComponents.onVariants { variant ->
    val output = if (variant.buildType?.startsWith("cast") == true) "cast" else "offline"
    variant.sources.kotlin?.addStaticSourceDirectory("src/$output/kotlin")
}

dependencies {
    for (variant in listOf("castDebug", "castRelease")) {
        add("${variant}Implementation", "com.google.android.gms:play-services-cast-framework:22.3.1")
    }
    implementation(project(":core"))
    implementation(libs.android.core)
    implementation(libs.coroutines.android)
    implementation(libs.hilt)
    ksp(libs.hilt.compiler)
    implementation(libs.media.exoplayer)
    implementation(libs.media.session)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(libs.android.test)
    androidTestImplementation(libs.android.runner)
}
