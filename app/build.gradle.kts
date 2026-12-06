import org.gradle.process.CommandLineArgumentProvider
import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val localPropertiesText = providers
    .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText
    .orElse("")
    .get()

val localProps = Properties().apply {
    if (localPropertiesText.isNotEmpty()) {
        load(localPropertiesText.reader())
    }
}

fun String.escapeBuildConfigString(): String =
    replace("\\", "\\\\").replace("\"", "\\\"")

val gradleSupabaseUrl = providers.gradleProperty("SAWAL_SUPABASE_URL").orNull?.trim()
val gradleSupabaseAnonKey = providers.gradleProperty("SAWAL_SUPABASE_ANON_KEY").orNull?.trim()
val gradleGoogleWebClientId = (
    providers.gradleProperty("GOOGLE_WEB_CLIENT_ID").orNull?.trim()
        ?: providers.gradleProperty("SAWAL_GOOGLE_WEB_CLIENT_ID").orNull?.trim()
    )

val supabaseUrl = (
    gradleSupabaseUrl?.takeIf { it.isNotEmpty() }
        ?: localProps.getProperty("SUPABASE_URL")?.trim()
        ?: ""
    ).escapeBuildConfigString()
val supabaseAnonKey = (
    gradleSupabaseAnonKey?.takeIf { it.isNotEmpty() }
        ?: localProps.getProperty("SUPABASE_ANON_KEY")?.trim()
        ?: ""
    ).escapeBuildConfigString()
val googleWebClientId = (
    gradleGoogleWebClientId
        ?: localProps.getProperty("GOOGLE_WEB_CLIENT_ID")?.trim()
        ?: ""
    ).escapeBuildConfigString()

android {
    namespace = "com.devvardhan.sawal"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.devvardhan.sawal"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"$supabaseAnonKey\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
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
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

class RoomSchemaArgProvider(
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val schemaDir: File,
) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf("room.schemaLocation=${schemaDir.path}")
}

ksp {
    val schemaDir = file("$projectDir/schemas").apply { mkdirs() }
    arg(RoomSchemaArgProvider(schemaDir))
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth.kt)
    implementation(libs.supabase.postgrest.kt)
    implementation(libs.supabase.storage.kt)
    implementation(libs.ktor.client.okhttp)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.androidx.exifinterface)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.pdfbox.android)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.text.recognition.devanagari)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.apache.pdfbox)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}