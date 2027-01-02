import java.time.Duration

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.goreecloud.memos"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        applicationId = "com.goreecloud.memos"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "0.3.0-dev"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        release {
            // Says which source it was made from. Android's own note does not find the repository, because it starts one folder above.
            vcsInfo.include = false
            manifestPlaceholders["source"] = providers.exec { commandLine("git", "rev-parse", "HEAD") }.standardOutput.asText.get().trim()
        }
        debug { manifestPlaceholders["source"] = "development" }
    }
    // The part that reads photos is the same as in the web app. Where it comes from is in IMPORTS.md.
    sourceSets["main"].assets.srcDir("../../public/reader")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        abortOnError = true
        checkDependencies = false
    }
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}
dependencies {
    // Brings Compose and Material 3 with it. After changing the version, update its checksums in gradle/verification-metadata.xml.
    implementation("com.goreecloud.ui:gc-ui-compose:1.3.0")
    implementation("androidx.activity:activity-compose:1.12.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Reads and writes the backup file. Strict, unlike the reader that Android brings.
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.13.0")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}

// Explicit host-only integration test. Build the synthetic service fixture first (service/README.md).
tasks.register<JavaExec>("checkLocalSync") {
    group = "verification"
    val unit = tasks.named<Test>("testDebugUnitTest")
    dependsOn(unit)
    classpath = files(unit.map { it.classpath })
    mainClass.set("com.goreecloud.memos.LocalSyncFixture")
    args(rootProject.file("../node_modules/.cache/memos-fixture").absolutePath)
    providers.environmentVariable("TMPDIR").orNull?.let { systemProperty("java.io.tmpdir", it) }
    timeout.set(Duration.ofSeconds(60))
}
