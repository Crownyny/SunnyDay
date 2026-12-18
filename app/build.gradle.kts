import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

fun supabaseSetting(name: String): String =
    (localProperties.getProperty(name)
        ?: System.getenv(name)
        ?: rootProject.findProperty(name)?.toString())
        ?.trim()
        .orEmpty()

val supabaseUrl = supabaseSetting("SUPABASE_URL")
val supabaseKey = supabaseSetting("SUPABASE_KEY")
if (supabaseUrl.isBlank() || supabaseKey.isBlank()) {
    throw GradleException(
        "Faltan SUPABASE_URL y/o SUPABASE_KEY. Crea tu proyecto en Supabase, " +
            "ejecuta supabase/schema.sql y añade ambas claves a local.properties " +
            "(ver README → «Conecta tu propia base de datos»)."
    )
}

android {
    namespace = "com.apppao.couplecanvas"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.apppao.couplecanvas"
        minSdk = 26
        targetSdk = 35
        versionCode = 35
        versionName = "0.16.3"

        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_KEY", "\"$supabaseKey\"")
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
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
}
