plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.firebase.crashlytics")
    id("com.google.gms.google-services")
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.hortusapp.hortuslogbook"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hortusapp.hortuslogbook"
        minSdk = 26
        targetSdk = 36
        versionCode = 34
        versionName = "1.5.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        ndk {
            debugSymbolLevel = "FULL"
        }

        // IDs sensibles injectés via BuildConfig (non visibles dans le code source)
        buildConfigField("String", "PREMIUM_PRODUCT_ID", "\"hortus_logbook_premium\"")

        // Clé API PlantNet — lue depuis local.properties, jamais committée
        val plantnetApiKey = rootProject.file("local.properties").let { f ->
            if (f.exists()) {
                f.useLines { lines ->
                    lines.firstOrNull { it.startsWith("plantnet.api.key=") }
                        ?.substringAfter("=")?.trim() ?: ""
                }
            } else ""
        }
        buildConfigField("String", "PLANTNET_API_KEY", "\"$plantnetApiKey\"")
    }

    buildTypes {
        debug {
            isDebuggable = true
            versionNameSuffix = "-debug"
            ndk {
                debugSymbolLevel = "FULL"
            }
            buildConfigField("String", "BANNER_AD_ID", "\"ca-app-pub-3940256099942544/6300978111\"")
            buildConfigField("String", "INTERSTITIAL_AD_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
        }

        create("staging") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            isDebuggable = true
            // Firebase/Crashlytics désactivés pour le staging (pas de client dans google-services.json)
            configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension> {
                mappingFileUploadEnabled = false
            }
        }

        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            ndk {
                debugSymbolLevel = "FULL"
            }
            buildConfigField("String", "BANNER_AD_ID", "\"ca-app-pub-6632111848398238/8769885969\"")
            buildConfigField("String", "INTERSTITIAL_AD_ID", "\"ca-app-pub-6632111848398238/6996304130\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }


    kotlin {
        sourceSets {
            all {
                languageSettings.apply {
                    optIn("kotlin.RequiresOptIn")
                }
            }
        }
    }

    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        // Désactiver explicitement ce que vous n'utilisez pas
        dataBinding = false
        compose = false
    }

    @Suppress("UnstableApiUsage")
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    ndkVersion = "26.1.10909125"

    // Configuration pour réduire la taille de l'APK
    packaging {
        resources {
            excludes += listOf(
                "META-INF/LICENSE.txt",
                "META-INF/LICENSE",
                "META-INF/NOTICE.txt",
                "META-INF/NOTICE",
                "META-INF/*.kotlin_module"
            )
        }
    }
}

dependencies {
    // AndroidX Core & UI
    implementation(libs.androidx.core.ktx.v1160)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.glide)
    implementation(libs.view)
    implementation(libs.core)

    // Lifecycle & Components
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx.v270)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.runner)

    // Room Database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.datastore)
    implementation(libs.transport.api)
    ksp(libs.androidx.room.compiler)

    // Firebase & Google Services
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.appcheck.playintegrity)
    implementation(libs.firebase.vertexai)
    implementation(libs.places)
    implementation(libs.play.services.ads)

    // Data storage & serialization
    implementation("androidx.datastore:datastore-preferences:1.0.0")
    implementation("androidx.datastore:datastore-core:1.0.0") 
    implementation(libs.kotlinx.serialization.json)

    // Charts & PDF
    implementation(libs.mpandroidchart)
    implementation(libs.itextpdf)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // Billing (les extensions KTX sont fusionnées dans l'artefact principal depuis la v8)
    implementation(libs.billing)

    // WorkManager
    implementation(libs.androidx.work.runtime.ktx)

    // ML Kit & Network
    implementation(libs.mlkit.text.recognition)
    implementation(libs.okhttp)

    // SpeedDial FAB
    implementation(libs.speed.dial)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)

    // Material 3
    implementation(libs.androidx.compose.material3)

    // Test dependencies
    testImplementation(libs.junit)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.test.core)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.androidx.core.testing)
    testImplementation(libs.kotlinx.coroutines.test)

    // Android Test
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.core.testing)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=kotlin.RequiresOptIn",
            "-Xjvm-default=all"
        )
    }
}

// Désactiver la validation google-services.json pour le build staging
// (pas de client Firebase configuré pour le package .staging)
tasks.matching { it.name.contains("Staging") && it.name.contains("GoogleServices") }.configureEach {
    enabled = false
}