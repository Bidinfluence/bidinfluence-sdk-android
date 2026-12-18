// Optional local publish/signing credentials (never commit — see gradle.properties.example).
file("gradle.secrets.properties").takeIf { it.exists() }?.inputStream()?.use { stream ->
    java.util.Properties().apply { load(stream) }.forEach { (key, value) ->
        extra[key.toString()] = value.toString()
    }
}

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "bidinfluence-sdk"
include(":sdk")

// PoC modules for Variant 3. They do not modify :sdk.
include(":bidinfluence-prebid-bridge")
include(":bidinfluence-omsdk")
include(":bidinfluence-diagnostics")
include(":bidinfluence-resilience")
include(":sample-v3-poc")

// Publisher test app (sibling repo folder): optional — CI / clean checkout without sibling still builds :sdk.
val testAppDir = file("../bidinfluence-testapp-android")
if (testAppDir.exists()) {
    include(":bidinfluence-testapp-android")
    project(":bidinfluence-testapp-android").projectDir = testAppDir
}
