plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "it.pryder.explodearena"
    compileSdk = 34

    defaultConfig {
        applicationId = "it.pryder.explodearena"
        minSdk = 24
        targetSdk = 34
        versionCode = 43
        versionName = "0.43"
    }
    buildTypes {
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // i file audio devono restare non compressi per SoundPool/MediaPlayer
    androidResources { noCompress.addAll(listOf("wav", "ogg", "m4a")) }
}

// Generate release and debug assets identically. Keep source rasters and all
// level fingerprints untouched in the checkout. Requires the same JDK as AGP.
val surfaceAssets = layout.buildDirectory.dir("generated/arenaSurfaceAssets")
val bakeArenaSurfaces by tasks.registering(Exec::class) {
    val tool = rootProject.file("tools/SurfaceBake.java")
    val art = rootProject.file("tools/art")
    val original = file("src/main/assets")
    val output = surfaceAssets.get().asFile
    inputs.file(tool)
    inputs.dir(art)
    inputs.dir(original)
    outputs.dir(output)
    doFirst { output.deleteRecursively() }
    commandLine(File(System.getProperty("java.home"), "bin/java"), "-Xmx768m",
        "-Djava.awt.headless=true", tool, original, output, art)
}
android.sourceSets.getByName("main").assets.setSrcDirs(listOf(surfaceAssets.get().asFile))
tasks.named("preBuild").configure { dependsOn(bakeArenaSurfaces) }
