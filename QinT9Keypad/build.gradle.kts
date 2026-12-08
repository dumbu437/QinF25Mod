plugins {
    id("com.android.application") version "8.5.2"
}

android {
    namespace = "com.qint9.keyboard"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.qint9.keyboard"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "2.0"
    }

    // Flat layout: java in src/, resources in res/, plain-SDK manifest in src/main/.
    sourceSets["main"].manifest.srcFile("src/main/AndroidManifest.xml")
    sourceSets["main"].java.srcDirs("src")
    sourceSets["main"].res.srcDirs("res")
    sourceSets["main"].assets.srcDirs("assets")

    buildTypes {
        getByName("release") { isMinifyEnabled = false }
    }
}
