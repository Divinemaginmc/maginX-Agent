// Independent instrumentation host: never installs a Gradle-signed target over a
// phone's persistent Velocity build. The target must already be installed.
plugins { alias(libs.plugins.android.library) }

android {
    namespace = "me.rerere.velocity"
    compileSdk = 37
    defaultConfig {
        minSdk = 29
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation("androidx.benchmark:benchmark-macro-junit4:${libs.versions.benchmarkMacroJunit4.get()}")
}
