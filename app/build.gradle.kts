plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Signierdaten kommen aus ~/.gradle/gradle.properties (außerhalb des Repos), nie aus dem Projekt.
val signingPropertyNames = listOf(
    "SIMPLEMIRROR_STORE_FILE",
    "SIMPLEMIRROR_STORE_PASSWORD",
    "SIMPLEMIRROR_KEY_ALIAS",
    "SIMPLEMIRROR_KEY_PASSWORD",
)
val signingProperties = signingPropertyNames.associateWith { providers.gradleProperty(it).orNull }
val missingSigningProperties = signingProperties.filterValues { it.isNullOrBlank() }.keys.toList()

val appVersionName = "1.1.0"

// Ergibt SimpleMirror-1.0.0-release.apk bzw. -debug.apk.
base {
    archivesName = "SimpleMirror-$appVersionName"
}

android {
    namespace = "de.benjaminseunig.simplemirror"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "de.benjaminseunig.simplemirror"
        minSdk = 33
        targetSdk = 37
        versionCode = 2
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (missingSigningProperties.isEmpty()) {
                storeFile = file(signingProperties.getValue("SIMPLEMIRROR_STORE_FILE")!!)
                storePassword = signingProperties.getValue("SIMPLEMIRROR_STORE_PASSWORD")
                keyAlias = signingProperties.getValue("SIMPLEMIRROR_KEY_ALIAS")
                keyPassword = signingProperties.getValue("SIMPLEMIRROR_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            // R8 für den gesamten Code samt Bibliotheken, inklusive Entfernen ungenutzter Ressourcen.
            optimization {
                enable = true
            }
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

// Fehlende Signierdaten brechen nur Release-Builds ab, mit klarer Meldung statt einem AGP-Fehler.
tasks.named { it == "preReleaseBuild" }.configureEach {
    val missing = missingSigningProperties
    doFirst {
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Release-Signierung nicht konfiguriert. Fehlende Properties in ~/.gradle/gradle.properties: " +
                    missing.joinToString(),
            )
        }
    }
}
