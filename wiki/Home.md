# xali-gradle

**xali-gradle** is a shared Gradle setup for building Kotlin Minecraft plugins on Paper, Folia, and Velocity. Instead of copying the same build boilerplate into every new plugin, you get two Gradle plugins and one shared version list:

- **`mc.xalitoria.conventions`** — sets up flat `kotlin/`/`java/`/`resources/` folders, Java 25 and Kotlin compiler flags, filtered Maven repositories, clean jar names, and safe Maven publishing.
- **`mc.xalitoria.minecraft`** — writes `paper-plugin.yml` and `velocity-plugin.json` from Kotlin code, generates tiny runtime loaders (`PaperLoader` and `VelocityLoader`) so servers auto-download `api(...)` libraries, and adds local test server tasks.
- **`mc.xalitoria:xali-catalog`** — publishes [`gradle/libs.versions.toml`](https://github.com/Xalitoria/xali-gradle/blob/main/gradle/libs.versions.toml) as a Gradle **version catalog** (`libs.*`) so every project shares the exact same library versions.

> [!NOTE]
> `xali-gradle` is built for Paper, Folia, and Velocity. Everything uses Kotlin DSL, so you do not need Groovy or the old `plugin-yml` plugin.

## Requirements

| Component | Version | Notes |
|---|---|---|
| **xali-gradle / xali-catalog** | `0.5.0` | Published to `https://maven.xali.host/releases` under group `mc.xalitoria`. |
| **Gradle** | `9.9.4` | Run through the project's Gradle wrapper (`./gradlew`). |
| **Java** | `25` | Used for the Gradle daemon, plugin builds, and precompiled loaders (matches Paper 26 and Velocity 4). |
| **Kotlin** | `2.5.0` | Pinned in `libs.versions.toml` and checked against `kotlin.version` in `gradle.properties`. |
| **Shadow plugin** | `9.6.1` | Optional (`com.gradleup.shadow`); required when generating runtime library loaders. |

## Quick Start

A brand-new Paper plugin needs five files total: four Gradle files (`gradle/gradle-daemon-jvm.properties`, `gradle.properties`, `settings.gradle.kts`, and `build.gradle.kts`) and one plugin class.

1. Pin the Gradle daemon to Java 25 and set the Kotlin version.

   **File:** `gradle/gradle-daemon-jvm.properties`
   ```properties
   toolchainVersion=25
   ```

   **File:** `gradle.properties`
   ```properties
   kotlin.code.style=official
   kotlin.version=2.5.0
   ```

2. Point Gradle at the plugins and shared version catalog.

   **File:** `settings.gradle.kts`
   ```kotlin
   pluginManagement {
       repositories {
           mavenLocal { content { includeGroupAndSubgroups("mc.xalitoria") } }
           maven("https://maven.xali.host/releases") { content { includeGroupAndSubgroups("mc.xalitoria") } }
           gradlePluginPortal()
           mavenCentral()
       }
       plugins {
           val kotlinVersion = providers.gradleProperty("kotlin.version").get()
           kotlin("jvm") version kotlinVersion
           kotlin("plugin.serialization") version kotlinVersion
       }
       resolutionStrategy {
           eachPlugin {
               if (requested.id.id.startsWith("mc.xalitoria.")) useVersion("0.5.0")
           }
       }
   }

   dependencyResolutionManagement {
       @Suppress("UnstableApiUsage")
       repositories {
           mavenLocal { content { includeGroupAndSubgroups("mc.xalitoria") } }
           maven("https://maven.xali.host/releases") { content { includeGroupAndSubgroups("mc.xalitoria") } }
           mavenCentral()
       }
       versionCatalogs {
           create("libs") {
               from("mc.xalitoria:xali-catalog:0.5.0")
           }
       }
   }

   plugins {
       id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
   }
   ```

3. Apply the plugins and describe your Paper plugin.

   **File:** `build.gradle.kts`
   ```kotlin
   import mc.xalitoria.gradle.repo.mavenPaperMC

   plugins {
       kotlin("jvm")
       id("mc.xalitoria.conventions")
       id("mc.xalitoria.minecraft")
       alias(libs.plugins.shadow)
   }

   group = "mc.xalitoria.example"
   version = "0.1.0"

   repositories {
       mavenPaperMC()
   }

   paper {
       name = "XaliExample"
       main = "mc.xalitoria.example.paper.XaliExample"
       apiVersion = "26.2"
       foliaSupported = true
   }

   dependencies {
       api(kotlin("stdlib"))       // Downloaded by the server on startup (not bundled inside the jar)
       compileOnly(libs.paper.api) // Already provided by the Paper server
   }

   tasks {
       jar { enabled = false }
       build { dependsOn(shadowJar) }
   }
   ```

4. Put `XaliExample.kt` inside `kotlin/mc/xalitoria/example/paper/` and launch a local test server:

   ```bash
   ./gradlew runServer
   ```

> [!NOTE]
> The built-in `runServer` task defaults to Paper (or Folia) **26.2**. If your plugin sets `apiVersion = "26.3"`, a 26.2 test server will refuse to load it. Either set `apiVersion = "26.2"` while testing on the default dev server, or pin a 26.3 Paper build in `paper { server { version = ...; build = ...; sha256 = ... } }` (see [Pinned Server Builds](Dev-Servers-and-Publishing#pinned-server-builds)).

> [!TIP]
> See [Installation](Installation#minimum-files-for-a-new-paper-plugin) for the full folder layout and starter plugin class.

## Documentation

| Page | What It Covers |
|---|---|
| [Installation](Installation) | Minimum files for a new Paper plugin, `settings.gradle.kts`, `gradle.properties`, Java 25 toolchains, and `publishToMavenLocal`. |
| [Plugin DSL](Plugin-DSL) | Reference for `mc.xalitoria.conventions` and `mc.xalitoria.minecraft`, `api` vs. `implementation`, runtime loaders, and Paper/Velocity examples. |
| [Dev Servers and Publishing](Dev-Servers-and-Publishing) | Paper, Folia, and Velocity dev servers, JetBrains Runtime hot-swap, debugging on port `5005`, and Maven publishing. |
| [Version Catalog](Version-Catalog) | Using `mc.xalitoria:xali-catalog` (`libs.*`), all catalog groups and bundles, version pin rules, and releasing updates. |
| [Troubleshooting](Troubleshooting) | Common errors, why they happen, and how to fix them. |

## See Also

- [README](https://github.com/Xalitoria/xali-gradle/blob/main/README.md) — architecture overview and source file map.
- [`build.gradle.kts`](https://github.com/Xalitoria/xali-gradle/blob/main/build.gradle.kts) — plugin declarations and catalog publishing setup.
- [`gradle/libs.versions.toml`](https://github.com/Xalitoria/xali-gradle/blob/main/gradle/libs.versions.toml) — complete dependency and plugin version list.

## External Resources

- **GitHub**: [Xalitoria/xali-gradle](https://github.com/Xalitoria/xali-gradle) ([Issues](https://github.com/Xalitoria/xali-gradle/issues), [License (MPL-2.0)](https://github.com/Xalitoria/xali-gradle/blob/main/LICENSE))
- **Maven Repository**: [maven.xali.host/releases](https://maven.xali.host/releases) (`mc.xalitoria:xali-catalog`, `mc.xalitoria.minecraft`, `mc.xalitoria.conventions`)
- **Documentation**: [Gradle User Guide](https://docs.gradle.org/current/userguide/userguide.html), [Paper Plugins](https://docs.papermc.io/paper/dev/getting-started/paper-plugins/), [Velocity Plugins](https://docs.papermc.io/velocity/dev/creating-your-first-plugin/)
