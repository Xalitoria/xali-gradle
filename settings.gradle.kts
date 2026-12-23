// A separate build, included by the main one through pluginManagement, so the plugin is built before any module uses it.
dependencyResolutionManagement {
    @Suppress("UnstableApiUsage")
    repositories {
        exclusiveContent {
            forRepository { maven("https://repo.papermc.io/repository/maven-public/") }
            filter {
                includeGroupAndSubgroups("io.papermc")
                includeGroupAndSubgroups("com.velocitypowered")
                includeGroupAndSubgroups("dev.folia")
                includeGroupAndSubgroups("com.mojang")
                includeGroupAndSubgroups("net.md-5")
                includeGroupAndSubgroups("org.spigotmc")
                includeGroupAndSubgroups("com.destroystokyo")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
    // Gradle loads `gradle/libs.versions.toml` automatically as the `libs` catalog.
}

rootProject.name = "xali-gradle"
