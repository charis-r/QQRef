import com.android.build.api.variant.ApplicationAndroidComponentsExtension

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.michrohm.qqref"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.michrohm.qqref"
        minSdk = 24
        targetSdk = 34
        versionCode = 100
        versionName = "2.0-db"
        manifestPlaceholders["appLabel"] = "@string/app_name"
    }

    buildTypes {
        debug {
            // Debug build installs NEXT TO the existing QQRef app instead of replacing it,
            // so the app you use daily (and its bookmarks) stays untouched while testing.
            applicationIdSuffix = ".dbtest"
            manifestPlaceholders["appLabel"] = "QQRef DB"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    buildFeatures {
        viewBinding = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    // quran.db is left compressed in the APK (19 MB -> ~6 MB). QuranDb streams it out with
    // assets.open() on first run, which works on compressed assets; only openFd()/mmap would not.
}

// ---------------------------------------------------------------------------
// Bundle the shared ../../quran.db (project root) as the asset "quran.db".
// There is only one copy of the database: the one the desktop ports also use.
// Every build picks up the current file, no manual copying.
// ---------------------------------------------------------------------------
abstract class CopyQuranDb : DefaultTask() {
    @get:InputFile
    abstract val dbFile: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        out.mkdirs()
        dbFile.get().asFile.copyTo(out.resolve("quran.db"), overwrite = true)
    }
}

val copyQuranDb = tasks.register<CopyQuranDb>("copyQuranDb") {
    dbFile.set(rootProject.layout.projectDirectory.file("../quran.db"))
}

extensions.getByType(ApplicationAndroidComponentsExtension::class.java).onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(copyQuranDb, CopyQuranDb::outputDir)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.webkit)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
}
