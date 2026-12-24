// SPDX-License-Identifier: GPL-3.0-only
import com.android.build.api.artifact.SingleArtifact
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.time.LocalDate
import java.util.Properties
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.roborazzi)
}

// The release key and its passwords live outside the repository.
val signingFile = File(
    providers.gradleProperty("signingFile").getOrElse("${System.getProperty("user.home")}/.quran-radio/signing.properties")
)
val signing = Properties().apply {
    if (signingFile.exists()) signingFile.inputStream().use { load(it) }
}

val githubRepository = providers.gradleProperty("githubRepository").getOrElse("")
require(githubRepository.isEmpty() || githubRepository.matches(Regex("[\\w.-]+/[\\w.-]+"))) { "githubRepository is OWNER/REPOSITORY" }
val sourceAddress = if (githubRepository.isEmpty()) "" else "https://github.com/$githubRepository"

android {
    namespace = "app.quranradio"
    compileSdk {
        version = release(37) { minorApiLevel = 1 } // the newest Compose needs 37.1
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "app.quranradio"
        minSdk = 28
        targetSdk = 37
        versionCode = 2
        versionName = "0.2.0"
        // A car clock earlier than this day is not set yet.
        buildConfigField("long", "BUILD_EPOCH_DAY", "${LocalDate.now().toEpochDay()}L")
        buildConfigField("String", "UPDATE_REPOSITORY", "\"\"") // a debug build has another key, so nothing could update it
        buildConfigField("String", "SOURCE_ADDRESS", "\"$sourceAddress\"")
    }

    signingConfigs {
        if (signingFile.exists()) {
            create("release") {
                storeFile = File(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
            buildConfigField("String", "UPDATE_REPOSITORY", "\"$githubRepository\"")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    jvmToolchain(21)
}

/** The app must stay light. A library that is too heavy for it stops the build here. */
abstract class ApkSizeCheck : DefaultTask() {
    @get:InputDirectory abstract val folder: DirectoryProperty
    @get:Input abstract val maxBytes: Property<Long>

    @TaskAction fun check() {
        folder.get().asFile.walk().filter { it.extension == "apk" }.forEach { apk ->
            logger.lifecycle("${apk.name}: ${apk.length()} bytes")
            if (apk.length() > maxBytes.get()) throw GradleException("The APK is larger than ${maxBytes.get()} bytes")
        }
    }
}

androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    val sizeCheck = tasks.register<ApkSizeCheck>("checkReleaseApkSize") {
        folder = variant.artifacts.get(SingleArtifact.APK)
        maxBytes = 8_000_000
    }
    tasks.matching { it.name == "assembleRelease" }.configureEach { dependsOn(sizeCheck) }
}

/**
 * No test may reach the internet. Every connection of the tests that leaves this computer ends here, as a SOCKS
 * proxy that refuses all of them and remembers their addresses. Java sends loopback connections past it.
 */
abstract class NetworkGuard : BuildService<BuildServiceParameters.None>, AutoCloseable {
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val seen = ConcurrentLinkedQueue<String>()
    val port get() = server.localPort

    init {
        thread(isDaemon = true) {
            try {
                while (true) server.accept().use(::refuse)
            } catch (_: IOException) { // closed at the end of the build
            }
        }
    }

    private fun refuse(socket: Socket) = try {
        socket.soTimeout = 5_000
        val input = DataInputStream(socket.getInputStream())
        input.readByte()
        input.readFully(ByteArray(input.readUnsignedByte()))
        socket.getOutputStream().write(byteArrayOf(5, 0))
        input.readFully(ByteArray(3))
        val host = when (input.readByte().toInt()) {
            3 -> String(ByteArray(input.readUnsignedByte()).also(input::readFully))
            4 -> InetAddress.getByAddress(ByteArray(16).also(input::readFully)).hostAddress
            else -> InetAddress.getByAddress(ByteArray(4).also(input::readFully)).hostAddress
        }
        seen += "$host:${input.readUnsignedShort()}"
    } catch (e: IOException) {
        seen += "an unknown address"
    }

    fun check() {
        val hosts = generateSequence(seen::poll).toSortedSet()
        if (hosts.isNotEmpty()) throw GradleException("A test tried to reach the internet: ${hosts.joinToString()}")
    }

    override fun close() = server.close()
}

/** The port is another one each time, so it is no input of the tests. */
class GuardArguments(@get:Internal val guard: Provider<NetworkGuard>) : CommandLineArgumentProvider {
    override fun asArguments() = listOf("-DsocksProxyHost=127.0.0.1", "-DsocksProxyPort=${guard.get().port}")
}

val networkGuard = gradle.sharedServices.registerIfAbsent("networkGuard", NetworkGuard::class) {}

// Robolectric would load Android itself while the tests run. So Gradle loads it before.
val androidForTests = configurations.create("androidForTests") { isTransitive = false }
val androidForTestsFolder = tasks.register<Sync>("copyAndroidForTests") {
    from(androidForTests)
    into(layout.buildDirectory.dir("android-for-tests"))
}

tasks.withType<Test>().configureEach {
    val guard = networkGuard
    usesService(guard)
    dependsOn(androidForTestsFolder)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("android-for-tests").get().asFile.path)
    jvmArgumentProviders += GuardArguments(guard)
    doLast { guard.get().check() }
}

roborazzi {
    outputDir = file("src/test/screens") // the reference pictures, kept in git
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.adhan2)

    androidForTests(libs.robolectric.android)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    debugImplementation(libs.compose.ui.test.manifest)
}
