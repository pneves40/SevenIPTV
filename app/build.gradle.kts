plugins {
    alias(libs.plugins.android); alias(libs.plugins.kotlin); alias(libs.plugins.compose)
    alias(libs.plugins.serialization); alias(libs.plugins.ksp)
}
android {
    namespace = "tv.seven.iptv"
    compileSdk = 35
    defaultConfig {
        applicationId = "tv.seven.player"   // novo ID: a Stick não reutiliza o ícone antigo
        minSdk = 22   // Fire OS 5 (Fire TV Stick antigas)
        targetSdk = 34
        versionCode = 6
        versionName = "0.6"
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform(libs.bom))
    implementation(libs.activity); implementation(libs.foundation); implementation(libs.tv)
    implementation(libs.coroutines); implementation(libs.json)
    implementation(libs.retrofit); implementation(libs.converter); implementation(libs.okhttp)
    implementation(libs.room); ksp(libs.roomc); implementation(libs.datastore)
    implementation(libs.exo); implementation(libs.hls); implementation(libs.rtsp); implementation(libs.playerui)
    implementation(libs.coil)
}
