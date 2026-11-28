import com.sprint.buildpolicy.BackendPolicy
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

fun buildConfigString(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

fun parseBooleanFlag(propName: String, envName: String): Boolean {
    val raw = providers.gradleProperty(propName).orNull
        ?: providers.environmentVariable(envName).orNull
        ?: return false
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return false
    check(trimmed == "true" || trimmed == "false") {
        "Invalid boolean value for $propName/$envName: expected true or false"
    }
    return trimmed == "true"
}

fun input(prop: String, env: String): String =
    (providers.gradleProperty(prop).orNull ?: providers.environmentVariable(env).orNull ?: "").trim()

val localDebug = parseBooleanFlag("sprint.localBackend", "SPRINT_LOCAL_BACKEND")
val hostedDebug = parseBooleanFlag("sprint.allowHostedDebug", "SPRINT_ALLOW_HOSTED_DEBUG")
val unsignedVerification = parseBooleanFlag("sprint.allowUnsignedRelease", "SPRINT_ALLOW_UNSIGNED_RELEASE")
val signedVerification = parseBooleanFlag("sprint.releaseVerification", "SPRINT_RELEASE_VERIFICATION")
val previewDistribution = parseBooleanFlag("sprint.previewDistribution", "SPRINT_PREVIEW_DISTRIBUTION")
check(!(unsignedVerification && signedVerification)) { "Choose either signed or unsigned release verification" }
val verification = unsignedVerification || signedVerification
check(!(verification && previewDistribution)) { "Choose either preview distribution or release verification" }
val selectedMode = input("sprint.environment", "SPRINT_ENVIRONMENT")
val mode = selectedMode.ifEmpty { if (localDebug) "local" else "offline" }
val approvedStagingOrigin = input("sprint.approvedStagingOrigin", "SPRINT_APPROVED_STAGING_ORIGIN")
val approvedProductionOrigin = input("sprint.approvedProductionOrigin", "SPRINT_APPROVED_PRODUCTION_ORIGIN")
val approvedHostedOrigin = when (mode) {
    "staging" -> approvedStagingOrigin
    "production" -> approvedProductionOrigin
    else -> ""
}
val hostedUrl = input("sprint.supabaseUrl", "SPRINT_SUPABASE_URL")
val hostedKey = input("sprint.supabaseAnonKey", "SPRINT_SUPABASE_ANON_KEY")

check(mode in setOf("offline", "local", "staging", "production")) { "Unknown Sprint backend environment" }
check(localDebug == (mode == "local") && hostedDebug == (mode == "staging")) {
    "Sprint backend mode and debug opt-in flags conflict"
}
check(!verification || mode != "production") { "Verification release requires a backend-free release" }
check(!previewDistribution || mode == "offline") { "Preview distribution requires offline configuration" }
if (mode in setOf("staging", "production")) {
    check(approvedStagingOrigin.isEmpty() || approvedStagingOrigin != approvedProductionOrigin) {
        "Staging and production require distinct approved backend origins"
    }
    BackendPolicy.requireHosted(mode, approvedHostedOrigin, hostedUrl, hostedKey)
} else {
    check(hostedUrl.isEmpty() && hostedKey.isEmpty()) { "Hosted inputs require an explicit hosted environment" }
}

val localAnon = if (localDebug) {
    val file = rootProject.file(providers.gradleProperty("sprint.localBackendConfig").orNull ?: "local.backend.properties")
    check(file.isFile) { "Run backend-configure-android.py before selecting the local backend" }
    Properties().apply { file.inputStream().use { load(it) } }.getProperty("anonKey", "").trim()
        .also(BackendPolicy::requireClientKey)
} else ""

val signingProperties = listOf("StoreFile", "StorePassword", "KeyAlias", "KeyPassword", "CertificateSha256")
val signingVariables = listOf("STORE_FILE", "STORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD", "CERTIFICATE_SHA256")
fun hasAnySigningInput(propPrefix: String, envPrefix: String): Boolean =
    signingProperties.zip(signingVariables).any { (prop, env) ->
        input("sprint.$propPrefix$prop", "${envPrefix}_$env").isNotEmpty()
    }

when {
    previewDistribution -> check(
        !hasAnySigningInput("release", "SPRINT_RELEASE") &&
            !hasAnySigningInput("verification", "SPRINT_VERIFICATION")
    ) { "Preview distribution cannot reuse release or verification signing inputs" }
    verification -> check(
        !hasAnySigningInput("release", "SPRINT_RELEASE") &&
            !hasAnySigningInput("preview", "SPRINT_PREVIEW")
    ) { "Verification release cannot reuse release or preview signing inputs" }
    else -> check(
        !hasAnySigningInput("verification", "SPRINT_VERIFICATION") &&
            !hasAnySigningInput("preview", "SPRINT_PREVIEW")
    ) { "Signing namespace does not match selected release mode" }
}

val signingNamespace = when {
    verification -> "verification"
    previewDistribution -> "preview"
    else -> "release"
}
val signingEnvironment = when {
    verification -> "SPRINT_VERIFICATION"
    previewDistribution -> "SPRINT_PREVIEW"
    else -> "SPRINT_RELEASE"
}
fun signingInput(property: String, variable: String) =
    input("sprint.$signingNamespace$property", "${signingEnvironment}_$variable")

// Offline normal tasks never read the production keystore or its settings.
val signingEnabled = (verification && !unsignedVerification) || previewDistribution || mode == "production"
val storePath = if (signingEnabled) signingInput("StoreFile", "STORE_FILE") else ""
val storePasswordValue = if (signingEnabled) signingInput("StorePassword", "STORE_PASSWORD") else ""
val aliasValue = if (signingEnabled) signingInput("KeyAlias", "KEY_ALIAS") else ""
val keyPasswordValue = if (signingEnabled) signingInput("KeyPassword", "KEY_PASSWORD") else ""
val expectedCertificate = if (signingEnabled) signingInput("CertificateSha256", "CERTIFICATE_SHA256") else ""
val completeSigning = listOf(storePath, storePasswordValue, aliasValue, keyPasswordValue).all(String::isNotEmpty)
val selectedKeystore = storePath.takeIf(String::isNotEmpty)?.let { rootProject.file(it) }

when {
    verification -> layout.buildDirectory.set(layout.projectDirectory.dir("build/verification"))
    previewDistribution -> layout.buildDirectory.set(layout.projectDirectory.dir("build/preview"))
}

val validateReleaseOutput = tasks.register("validateReleaseOutput") {
    group = "verification"
    description = "Authorizes release APK, bundle and signing outputs."
    doLast {
        if (previewDistribution) {
            check(mode == "offline") { "Preview distribution requires offline configuration" }
        } else if (!verification) {
            check(mode == "production") { "Distribution packaging requires explicit production backend configuration" }
        }
        if (unsignedVerification) return@doLast
        check(completeSigning && selectedKeystore?.isFile == true) {
            "Release packaging requires explicit signing credentials"
        }
        check(Regex("[A-Fa-f0-9]{64}").matches(expectedCertificate)) {
            "Release packaging requires the approved signing certificate SHA-256"
        }
        val fingerprint = runCatching {
            val store = KeyStore.getInstance(requireNotNull(selectedKeystore), storePasswordValue.toCharArray())
            check(store.isKeyEntry(aliasValue))
            check(store.getKey(aliasValue, keyPasswordValue.toCharArray()) is java.security.PrivateKey)
            MessageDigest.getInstance("SHA-256").digest(store.getCertificate(aliasValue).encoded)
                .joinToString("") { "%02x".format(it) }
        }.getOrElse { error("Release signing material could not be validated") }
        check(fingerprint.equals(expectedCertificate, ignoreCase = true)) {
            "Release signing certificate does not match the approved SHA-256"
        }
    }
}

// Wire authorization to AGP's output producers. Aliases and indirect task dependencies
// resolve to these same tasks. Resource packaging and compilation remain independent.
val releaseOutputTasks = setOf(
    "assembleRelease", "bundleRelease", "packageRelease", "packageReleaseBundle",
    "packageReleaseUniversalApk", "signReleaseBundle", "signingConfigWriterRelease",
    "validateSigningRelease", "writeReleaseSigningConfigVersions", "buildReleasePreBundle",
    "extractApksForRelease", "extractApksFromBundleForRelease", "makeApkFromBundleForRelease",
    "zipApksForRelease", "installRelease"
)
tasks.configureEach {
    if (name in releaseOutputTasks) dependsOn(validateReleaseOutput)
    // When packaging is selected, reject before AGP starts compilation or reads signing inputs.
    if (name != "validateReleaseOutput") mustRunAfter(validateReleaseOutput)
}

android {
    namespace = "com.sprint.health"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.sprint.health"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-alpha.1"
        manifestPlaceholders["appLabel"] = "@string/app_name"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (completeSigning && selectedKeystore != null) {
            create("release") {
                storeFile = selectedKeystore
                storePassword = storePasswordValue
                keyAlias = aliasValue
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "SPRINT_LOCAL_BACKEND", localDebug.toString())
            buildConfigField("String", "SPRINT_LOCAL_ANON_KEY", buildConfigString(localAnon))
            buildConfigField("boolean", "SPRINT_HOSTED_DEBUG", hostedDebug.toString())
            buildConfigField("String", "SPRINT_APPROVED_BACKEND_ORIGIN", buildConfigString(if (hostedDebug) approvedHostedOrigin else ""))
            buildConfigField("String", "SPRINT_PROD_URL", buildConfigString(if (hostedDebug) hostedUrl else ""))
            buildConfigField("String", "SPRINT_PROD_ANON_KEY", buildConfigString(if (hostedDebug) hostedKey else ""))
            buildConfigField("String", "SPRINT_ENVIRONMENT", buildConfigString(if (localDebug || hostedDebug) mode else "offline"))
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            when {
                verification -> {
                    applicationIdSuffix = ".verification"
                    versionNameSuffix = "-verification"
                }
                previewDistribution -> {
                    applicationIdSuffix = ".preview"
                    manifestPlaceholders["appLabel"] = "Sprint Preview"
                }
            }
            signingConfig = if (completeSigning) signingConfigs.getByName("release") else null
            buildConfigField("String", "SPRINT_APPROVED_BACKEND_ORIGIN", buildConfigString(if (mode == "production") approvedHostedOrigin else ""))
            buildConfigField("String", "SPRINT_PROD_URL", buildConfigString(if (mode == "production") hostedUrl else ""))
            buildConfigField("String", "SPRINT_PROD_ANON_KEY", buildConfigString(if (mode == "production") hostedKey else ""))
            buildConfigField("String", "SPRINT_ENVIRONMENT", buildConfigString(if (mode == "production") mode else "unconfigured"))
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlinOptions {
        jvmTarget = "21"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
        getByName("main").java.srcDir(rootProject.file("buildSrc/src/main/java"))
    }

    lint {
        // Sprint is a pure single-Activity Jetpack Compose application (ComponentActivity)
        // with zero Fragments. Android Lint's InvalidFragmentVersionForActivityResult check
        // falsely triggers when androidx.fragment is not explicitly declared as a dependency.
        disable += "InvalidFragmentVersionForActivityResult"
    }
}

if (previewDistribution) {
    androidComponents {
        onVariants(selector().withBuildType("release")) { variant ->
            variant.outputs.forEach { output ->
                output.versionCode.set(2)
                output.versionName.set("0.1.0-alpha.2")
            }
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation("com.google.code.gson:gson:2.11.0")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.health.connect)
    implementation(libs.google.play.fitness)
    implementation(libs.androidx.work)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
    testImplementation("org.json:json:20240303")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.room.testing)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
