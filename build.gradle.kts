
import java.util.Properties

plugins {
    id("com.android.application") version "8.9.1" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.20" apply false
    id("com.android.library") version "8.9.1" apply false
}

val bidinfluenceVersion: String =
    System.getenv("BidinfluenceVersion")?.takeIf { it.isNotBlank() }
        ?: (findProperty("bidinfluence.version") as String?)?.takeIf { it.isNotBlank() }
        ?: run {
            val versionFile = file("version.properties")
            if (versionFile.exists()) {
                Properties().apply { versionFile.inputStream().use { load(it) } }
                    .getProperty("bidinfluence.version")
            } else null
        }
        ?: "1.0.0"

subprojects {
    group = "com.bidinfluence"
    version = bidinfluenceVersion
}

allprojects {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
