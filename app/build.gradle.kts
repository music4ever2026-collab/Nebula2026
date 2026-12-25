import java.net.URL
import java.net.HttpURLConnection
import java.io.IOException
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}


// iAdb API is fetched from a pinned upstream revision and verified against Git object hashes.
val iadbRevision = "10e7456a012dbba02f67f429643542d7d3c8c620"
val iadbArtifacts = mapOf(
    "aidl-release.aar" to "7f0432e01d923f6e8fbf97d10868f02cdfd48b97",
    "api-release.aar" to "a792964cb3721b2f0fcee40e3e3a224c88b69ce1",
    "provider-release.aar" to "52bb19cb3fd474a39da56521f3bf9a970575fb9d",
    "shared-release.aar" to "ed706142fdc03e279b816e481fddda490b69a9d1"
)
val iadbAarFiles = iadbArtifacts.keys.map { layout.buildDirectory.file("iadb-libs/$it") }
val downloadIadbAars = tasks.register("downloadIadbAars") {
    outputs.files(iadbAarFiles)
    doLast {
        val outputDir = layout.buildDirectory.dir("iadb-libs").get().asFile
        outputDir.mkdirs()
        iadbArtifacts.forEach { (name, expectedGitSha) ->
            val output = outputDir.resolve(name)
            fun gitBlobSha(bytes: ByteArray): String {
                val digest = MessageDigest.getInstance("SHA-1")
                digest.update("blob ${bytes.size}\u0000".toByteArray(Charsets.UTF_8))
                return digest.digest(bytes).joinToString("") { byte -> byte.toUByte().toString(16).padStart(2, '0') }
            }
            if (!output.exists() || gitBlobSha(output.readBytes()) != expectedGitSha) {
                val url = URL("https://raw.githubusercontent.com/FileContainer/iAdb-api/$iadbRevision/release/$name")
                fun downloadPinned(): ByteArray {
                    var lastFailure: IOException? = null
                    repeat(4) { attempt ->
                        try {
                            val connection = url.openConnection() as HttpURLConnection
                            try {
                                connection.connectTimeout = 20000
                                connection.readTimeout = 30000
                                val code = connection.responseCode
                                if (code == 429 || code in 500..599) throw IOException("HTTP $code")
                                check(code in 200..299) { "iAdb-Download $name: HTTP $code" }
                                return connection.inputStream.use { input ->
                                    val bytes = input.readNBytes(32 * 1024 * 1024 + 1)
                                    check(bytes.size <= 32 * 1024 * 1024) { "iAdb-Datei $name ist unerwartet groß" }
                                    bytes
                                }
                            } finally {
                                connection.disconnect()
                            }
                        } catch (failure: IOException) {
                            lastFailure = failure
                            if (attempt < 3) {
                                logger.warn("iAdb-Download $name vorübergehend fehlgeschlagen (Versuch ${attempt + 1}/4); erneuter Versuch.")
                                Thread.sleep(2000L shl attempt)
                            }
                        }
                    }
                    throw IOException("iAdb-Download $name nach vier Versuchen fehlgeschlagen", lastFailure)
                }
                val bytes = downloadPinned()
                check(gitBlobSha(bytes) == expectedGitSha) { "iAdb-Datei $name hat eine unerwartete Prüfsumme" }
                val temp = File.createTempFile("iadb-", ".tmp", outputDir)
                try {
                    temp.writeBytes(bytes)
                    Files.move(temp.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } finally {
                    temp.delete()
                }
            }
        }
    }
}
tasks.named("preBuild").configure { dependsOn(downloadIadbAars) }

android {
    namespace = "de.firetvstick2k2.nebulastream"
    // Biometric 1.4.0 requires the Android 16 QPR2 (API 36.1) compile SDK.
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "de.firetvstick2k2.nebulastream"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("ANDROID_KEYSTORE_PATH") ?: "release-key.jks")
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS")
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
        }
    }

    flavorDimensions += "edition"

    productFlavors {
        create("share") {
            dimension = "edition"
            buildConfigField("boolean", "PERSONAL_EDITION", "false")
        }
        create("personal") {
            dimension = "edition"
            buildConfigField("boolean", "PERSONAL_EDITION", "true")
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }

    sourceSets {
        getByName("main").assets.srcDir(rootProject.file("vendor"))
    }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(files(iadbAarFiles))
    implementation("androidx.annotation:annotation:1.9.1")
    // Argon2id for the independent NFC container format; not used by Explorer archives.
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    // Legal archive support: Apache Commons Compress (7z) and XZ for Java (LZMA2).
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.tukaani:xz:1.11")
    // UnRAR-licensed, extraction-only RAR support (RAR 1.4 through RAR 7).
    implementation("com.github.junrar:junrar:8.1.2")
    // Zip4j adds AES-256 ZIP encryption and password-protected stream extraction.
    implementation("net.lingala.zip4j:zip4j:2.11.6")
    // Published stable Compose set compatible with Android API 36.
    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.biometric:biometric:1.4.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")

    // Playback and local persistence foundations; feature code will be added in later steps.
    implementation("androidx.media3:media3-exoplayer:1.9.1")
    implementation("androidx.media3:media3-session:1.9.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.9.1")
    implementation("androidx.media3:media3-ui:1.9.1")

    // Independent fallback engine; Media3 remains the default player.
    implementation("org.videolan.android:libvlc-all:3.7.8")
    implementation("androidx.room:room-runtime:2.8.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jsoup:jsoup:1.18.3")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    // Android-device compatibility tests; these dependencies are test APK only.
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
