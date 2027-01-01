import groovy.json.JsonSlurper
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

/** The release key lives outside the repository. Without it a release build is signed with the debug key. */
val releaseKey = Properties().apply {
    rootProject.file("key.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}

val shared: Directory = rootProject.layout.projectDirectory.dir("../shared")

android {
    namespace = "app.minwise"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "app.minwise"
        minSdk = 28
        targetSdk = 36
        versionCode = 14
        versionName = "1.5.2"
    }

    signingConfigs {
        if (releaseKey.isNotEmpty()) create("release") {
            storeFile = file(releaseKey.getProperty("storeFile"))
            storePassword = releaseKey.getProperty("storePassword")
            keyAlias = releaseKey.getProperty("keyAlias")
            keyPassword = releaseKey.getProperty("keyPassword")
        }
    }

    // A list of dependencies that only Google can read has no place in an APK shared on GitHub.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Android's own Log then does nothing in a unit test instead of failing it.
    testOptions.unitTests.isReturnDefaultValues = true

    lint {
        abortOnError = true
        // These ask the network, so their answer changes with nothing in the repository changed.
        disable += listOf("NewerVersionAvailable", "GradleDependency", "AndroidGradlePluginVersion")
        // Compiled against 37, and held at 36 until its changes in behaviour have been tested.
        disable += "OldTargetApi"
    }
}

/** Copies files from ../shared into a generated source directory, so they live in git once. */
abstract class CopyShared : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val source: ConfigurableFileCollection

    @get:Input
    abstract val into: Property<String>

    /** Put before each name. Android allows no dash in the name of a resource. */
    @get:Input
    abstract val prefix: Property<String>

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun copy() {
        val folder = output.get().asFile.resolve(into.get())
        folder.deleteRecursively()
        folder.mkdirs()
        for (file in source) file.copyTo(folder.resolve(prefix.get() + file.name.replace('-', '_')))
    }
}

/** Turns shared/limits.json into constants, so a number that both sides use is typed once. */
abstract class WriteLimits : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val source: RegularFileProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun write() {
        val limits = JsonSlurper().parse(source.get().asFile) as Map<*, *>
        val lines = limits.map { (name, value) -> "    const val ${"$name".replace(Regex("[A-Z]"), "_$0").uppercase()} = $value" }
        val file = output.get().asFile.resolve("app/minwise/engine/Limits.kt")
        file.parentFile.mkdirs()
        file.writeText("package app.minwise.engine\n\nobject Limits {\n${lines.joinToString("\n")}\n}\n")
    }
}

androidComponents.onVariants { variant ->
    val name = variant.name.replaceFirstChar { it.uppercase() }
    val font = tasks.register<CopyShared>("copyFont$name") {
        source.from(shared.file("font/bricolage.ttf"))
        into = "font"
        prefix = ""
    }
    val photo = tasks.register<CopyShared>("copyPhoto$name") {
        source.from(shared.dir("photo").asFileTree)
        into = "drawable-nodpi"
        prefix = ""
    }
    val keeper = tasks.register<CopyShared>("copyKeeper$name") {
        source.from(shared.file("keeper.json"), shared.file("lines.json"))
        into = ""
        prefix = ""
    }
    val limits = tasks.register<WriteLimits>("writeLimits$name") { source = shared.file("limits.json") }
    variant.sources.kotlin?.addGeneratedSourceDirectory(limits, WriteLimits::output)
    variant.sources.res?.addGeneratedSourceDirectory(font, CopyShared::output)
    variant.sources.res?.addGeneratedSourceDirectory(photo, CopyShared::output)
    variant.sources.assets?.addGeneratedSourceDirectory(keeper, CopyShared::output)
}

tasks.withType<Test>().configureEach {
    systemProperty("minwise.shared", shared.asFile.absolutePath)
    inputs.dir(shared)
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)
    implementation(libs.core.ktx)
    // Hands the baseline profile to ART on phones that install the APK outside the Play Store.
    implementation(libs.profileinstaller)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
