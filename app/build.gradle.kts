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

if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
    apply(plugin = libs.plugins.firebase.crashlytics.get().pluginId)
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

val appVersionCode = providers.gradleProperty("SAWAL_VERSION_CODE").orNull
    ?.trim()
    ?.toIntOrNull()
    ?: 1
val appVersionName = providers.gradleProperty("SAWAL_VERSION_NAME").orNull
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: "1.0"
val supportEmail = (
    providers.gradleProperty("SUPPORT_EMAIL").orNull?.trim()
        ?: providers.gradleProperty("SAWAL_SUPPORT_EMAIL").orNull?.trim()
        ?: ""
    ).escapeBuildConfigString()

// Release builds MUST receive explicit Gradle project properties and never read local.properties.
val prodSupabaseUrl = providers.gradleProperty("SAWAL_PROD_SUPABASE_URL").orNull?.trim().orEmpty()
val prodSupabaseAnonKey = providers.gradleProperty("SAWAL_PROD_SUPABASE_ANON_KEY").orNull?.trim().orEmpty()
val prodGoogleWebClientId = providers.gradleProperty("SAWAL_PROD_GOOGLE_WEB_CLIENT_ID").orNull?.trim().orEmpty()
val prodKeystorePath = providers.gradleProperty("SAWAL_KEYSTORE_PATH").orNull?.trim().orEmpty()
val prodKeystoreAlias = providers.gradleProperty("SAWAL_KEYSTORE_ALIAS").orNull?.trim().orEmpty()
val prodKeystorePassword = providers.gradleProperty("SAWAL_KEYSTORE_PASSWORD").orNull?.trim().orEmpty()
val prodKeyPassword = providers.gradleProperty("SAWAL_KEY_PASSWORD").orNull?.trim().orEmpty()

val requiredReleaseProps = listOf(
    "SAWAL_PROD_SUPABASE_URL" to prodSupabaseUrl,
    "SAWAL_PROD_SUPABASE_ANON_KEY" to prodSupabaseAnonKey,
    "SAWAL_PROD_GOOGLE_WEB_CLIENT_ID" to prodGoogleWebClientId,
    "SAWAL_KEYSTORE_PATH" to prodKeystorePath,
    "SAWAL_KEYSTORE_ALIAS" to prodKeystoreAlias,
    "SAWAL_KEYSTORE_PASSWORD" to prodKeystorePassword,
    "SAWAL_KEY_PASSWORD" to prodKeyPassword,
)
val missingReleaseProps = requiredReleaseProps
    .filter { (_, value) -> value.isEmpty() }
    .map { (name, _) -> name }
val hasReleaseSigningProps = listOf(
    prodKeystorePath,
    prodKeystoreAlias,
    prodKeystorePassword,
    prodKeyPassword,
).all { it.isNotEmpty() }

val resolvedKeystoreFile = prodKeystorePath.takeIf { it.isNotEmpty() }?.let { raw ->
    val candidate = File(raw)
    if (candidate.isAbsolute) candidate else rootProject.layout.projectDirectory.file(raw).asFile
}

gradle.taskGraph.whenReady {
    val executingReleaseBuild = allTasks.any { task ->
        task.project == project &&
            task.name.contains("Release") &&
            (
                task.name.startsWith("assemble") ||
                    task.name.startsWith("bundle") ||
                    task.name.startsWith("package") ||
                    task.name.startsWith("minify") ||
                    task.name.startsWith("sign") ||
                    task.name.startsWith("lintVital")
                )
    }
    if (executingReleaseBuild) {
        if (missingReleaseProps.isNotEmpty()) {
            throw GradleException(
                "Release build aborted. Missing required Gradle properties: " +
                    missingReleaseProps.joinToString(", "),
            )
        }
        if (resolvedKeystoreFile == null || !resolvedKeystoreFile.exists()) {
            throw GradleException(
                "Release build aborted. Keystore file specified by SAWAL_KEYSTORE_PATH was not found.",
            )
        }
    }
}

val releaseAbis = (
    providers.gradleProperty("SAWAL_RELEASE_ABIS").orNull
        ?.split(',')
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.takeIf { it.isNotEmpty() }
        ?: listOf("arm64-v8a", "armeabi-v7a")
    )

android {
    namespace = "com.devvardhan.sawal"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.devvardhan.sawal"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"$supabaseAnonKey\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        buildConfigField("String", "SUPPORT_EMAIL", "\"${supportEmail}\"")
    }

    signingConfigs {
        if (hasReleaseSigningProps && resolvedKeystoreFile != null) {
            create("release") {
                storeFile = resolvedKeystoreFile
                storePassword = prodKeystorePassword
                keyAlias = prodKeystoreAlias
                keyPassword = prodKeyPassword
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            ndk {
                abiFilters += releaseAbis
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            buildConfigField("String", "SUPABASE_URL", "\"${prodSupabaseUrl.escapeBuildConfigString()}\"")
            buildConfigField("String", "SUPABASE_ANON_KEY", "\"${prodSupabaseAnonKey.escapeBuildConfigString()}\"")
            buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${prodGoogleWebClientId.escapeBuildConfigString()}\"")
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
    implementation(libs.androidx.core.splashscreen)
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
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)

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