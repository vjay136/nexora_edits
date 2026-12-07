plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}
android {
    namespace = "com.nexora.edits"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.nexora.edits"
        minSdk = 29
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 8
        versionName = "0.7.0"
        fun setting(name: String) = providers.environmentVariable(name).orElse(providers.gradleProperty(name)).orNull.orEmpty()
        val url = setting("SUPABASE_URL").ifBlank { "https://fjxoaibaoenbigncqtxr.supabase.co" }
        val key = setting("SUPABASE_PUBLISHABLE_KEY").ifBlank { "sb_publishable_j6dK2iYj16yTsknycBArxg_2wxSUytV" }
        require(Regex("https://[A-Za-z0-9.-]+").matches(url))
        require(key.startsWith("sb_publishable_") && key.all { it.isLetterOrDigit() || it in "_-" })
        buildConfigField("String", "SUPABASE_URL", "\"$url\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"$key\"")
    }
    // Install the Pro pilot alongside the older CI-signed app so existing drafts remain accessible.
    buildTypes.getByName("debug") { applicationIdSuffix = ".pro.pilot07" }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { jvmToolchain(17) }
dependencies {
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.03.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation(project(":core:editing"))
    implementation(platform("androidx.compose:compose-bom:2025.03.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.exifinterface:exifinterface:1.4.0")
    listOf("exoplayer", "ui", "transformer", "effect").forEach {
        implementation("androidx.media3:media3-$it:1.6.1")
    }
}
