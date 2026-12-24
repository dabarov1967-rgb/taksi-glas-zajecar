plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val kljucFajl: String? = System.getenv("KEYSTORE_FILE")
val kljucLozinka: String? = System.getenv("KEYSTORE_PASSWORD")
val kljucAlias: String? = System.getenv("KEY_ALIAS")
val imaKljuc: Boolean =
    kljucFajl != null && kljucLozinka != null && kljucAlias != null && file(kljucFajl).exists()

android {
    namespace = "rs.taksiglas.zajecar"
    compileSdk = 34

    defaultConfig {
        applicationId = "rs.taksiglas.zajecar"
        minSdk = 33
        targetSdk = 34
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "0.1"
    }

    signingConfigs {
        if (imaKljuc) {
            create("taksi") {
                storeFile = file(kljucFajl!!)
                storePassword = kljucLozinka
                keyAlias = kljucAlias
                keyPassword = kljucLozinka
            }
        }
    }

    buildTypes {
        debug {
            if (imaKljuc) {
                signingConfig = signingConfigs.getByName("taksi")
            }
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    // Biblioteka za imejl ima fajlove sa istim imenom; ovo sprečava grešku pri pravljenju APK-a.
    packaging {
        resources {
            excludes += setOf(
                "META-INF/LICENSE",
                "META-INF/LICENSE.md",
                "META-INF/NOTICE",
                "META-INF/NOTICE.md",
                "META-INF/DEPENDENCIES"
            )
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")

    // Slanje imejla sa kopijom na kraju dana (SMTP).
    implementation("com.sun.mail:android-mail:1.6.7")
    implementation("com.sun.mail:android-activation:1.6.7")

    testImplementation("junit:junit:4.13.2")
}
