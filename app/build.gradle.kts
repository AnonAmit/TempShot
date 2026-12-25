import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "dev.tempshot"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.tempshot"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "2048m"
            it.systemProperty(
                "robolectric.dependency.repo.url",
                System.getenv("TEMPSHOT_TEST_REPOSITORY") ?: "https://repo.maven.apache.org/maven2"
            )
        }
    }
    sourceSets {
        getByName("test").resources.srcDir("schemas")
        getByName("androidTest").assets.srcDir("schemas")
    }
}

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(libs.core)
    implementation(libs.activity)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.navigation)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.datastore)
    implementation(libs.work.runtime)
    implementation(libs.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.coroutines.test)
    debugImplementation(libs.compose.test.manifest)
    for (suite in listOf("testImplementation", "androidTestImplementation")) {
        add(suite, platform(libs.compose.bom))
        add(suite, libs.compose.test)
        add(suite, libs.test.core)
        add(suite, libs.test.junit)
        add(suite, libs.room.testing)
        add(suite, libs.work.testing)
        add(suite, libs.espresso)
    }
    androidTestImplementation(libs.test.runner)
}
