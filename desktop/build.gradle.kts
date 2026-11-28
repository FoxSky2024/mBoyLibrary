import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.1"
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("net.java.dev.jna:jna:5.14.0")
}

compose.desktop {
    application {
        mainClass = "app.mboy.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "mBoyLibrary"
            packageVersion = "1.0.0"
            description = "mBoy Library para Windows"
        }
    }
}
