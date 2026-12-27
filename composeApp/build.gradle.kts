import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeHotReload)
}

val ffmpegClassifier: String = run {
    val os = System.getProperty("os.name").lowercase()
    val arch = System.getProperty("os.arch").lowercase()
    val arm64 = arch.contains("aarch64") || arch.contains("arm64")
    when {
        os.contains("win") -> "windows-x86_64"
        os.contains("mac") -> if (arm64) "macosx-arm64" else "macosx-x86_64"
        else -> if (arm64) "linux-arm64" else "linux-x86_64"
    }
}

kotlin {
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.components.uiToolingPreview)
            implementation(libs.material3.desktop)
            implementation(libs.compose.desktop)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.kotlinx.coroutinesSwing)

            implementation(libs.platformtools.core)
            implementation(libs.platformtools.darkmodedetector)

            implementation(libs.exposed.core)
            implementation(libs.exposed.dao)
            implementation(libs.exposed.jdbc)
            implementation(libs.sqlite.jdbc)

            implementation(libs.webp.imageio)

            implementation(libs.filekit.dialogs.compose)

            implementation(libs.javacv)
            implementation(libs.ffmpeg)
            // Only the native FFmpeg binaries for the build host are needed.
            // The *-platform artifacts pull in every OS/architecture (~150 MB extra).
            implementation("org.bytedeco:ffmpeg:${libs.versions.ffmpeg.get()}:$ffmpegClassifier")
        }
        val desktopMain = getByName("desktopMain") {
            dependencies {
                // Resource files and desktop-specific sources live in this source set.
            }
        }
    }
}

tasks.named<JavaExec>("hotRunDesktop") {
    // Hot reload sometimes fails with hardware rendering in virtual machines.
    jvmArgs("-Dskiko.renderApi=SOFTWARE")
}

val appVersion = "1.5.1"

compose.desktop {
    application {
        mainClass = "org.example.project.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Deb, TargetFormat.Dmg, TargetFormat.Msi)
            packageName = "VideoImageConverter"
            packageVersion = appVersion
            // java.sql — SQLite/JDBC, jdk.security.auth — UnixSystem, используемый dbus-java
            modules("java.sql", "jdk.security.auth")

            windows {
                packageVersion = appVersion
                exePackageVersion = appVersion
                msiPackageVersion = appVersion
                iconFile.set(project.file("src/desktopMain/composeResources/drawable/icon.ico"))
            }
            linux {
                packageVersion = appVersion
                debPackageVersion = appVersion
                iconFile.set(project.file("src/desktopMain/composeResources/drawable/icons.png"))
                shortcut = true
            }
        }
    }
}

tasks.register<Exec>("buildFlatpak") {
    group = "distribution"
    description = "Builds the Linux Flatpak bundle into build/flatpak"
    dependsOn("createDistributable")

    val outputDir = layout.projectDirectory.dir("../build/flatpak").asFile
    val manifest = rootProject.file("flatpak/org.example.project.VideoImageConverter.json")

    doFirst {
        outputDir.mkdirs()
    }

    commandLine(
        "flatpak-builder",
        "--force-clean",
        "--repo=${outputDir.resolve("repo")}",
        "--state-dir=${outputDir.resolve("builder")}",
        "--disable-rofiles-fuse",
        "--default-branch=stable",
        outputDir.resolve("app").absolutePath,
        manifest.absolutePath
    )
}

tasks.register<Exec>("exportFlatpak") {
    group = "distribution"
    description = "Exports the built Flatpak repository as a single .flatpak bundle"
    dependsOn("buildFlatpak")

    val outputDir = layout.projectDirectory.dir("../build/flatpak").asFile
    val bundle = outputDir.resolve("VideoImageConverter-${appVersion}-x86_64.flatpak")

    commandLine(
        "flatpak",
        "build-bundle",
        outputDir.resolve("repo").absolutePath,
        bundle.absolutePath,
        "org.example.project.VideoImageConverter",
        "stable"
    )
}
