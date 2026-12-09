# xali-gradle

**xali-gradle** provides the shared Gradle build logic for the Xali ecosystem: two Gradle plugins and a centralized version catalog.

- **`mc.xalitoria.conventions`** — applies the standard build setup across a module and its subprojects: content-filtered repositories, Java 25 and Kotlin compiler flags, the compact `kotlin/`/`java/`/`resources/` source layout, deterministic jar naming, workspace live-dependency substitution, and Maven publishing with overwrite protection.
- **`mc.xalitoria.minecraft`** — generates `paper-plugin.yml` and `velocity-plugin.json` descriptors from a pure-Kotlin DSL, builds runtime library loaders (`PaperLoader` and `VelocityLoader`) backed by `loader.json` for `api(...)` dependencies, and registers Paper, Folia, and Velocity dev server tasks.
- **`mc.xalitoria:xali-catalog`** — publishes [`libs.versions.toml`](https://github.com/Xalitoria/xali-gradle/blob/main/libs.versions.toml) as a Gradle version catalog so every standalone repository and the multi-repo workspace pin identical dependency and plugin versions.

> [!NOTE]
> `xali-gradle` targets Paper/Folia and Velocity exclusively. Its DSL is plain Kotlin with no Groovy or legacy `plugin-yml` dependency.

## Requirements

| Component | Version | Notes |
|---|---|---|
| **xali-gradle / xali-catalog** | `0.4.5` | Published to `https://maven.xali.host/releases` under group `mc.xalitoria`. |
| **Gradle** | `9.9.2` | Provided by the repository Gradle wrapper (`./gradlew`). |
| **Java** | `25` | Required for the Gradle daemon JVM, plugin builds, and precompiled loaders (matches Paper 26 and Velocity 4). |
| **Kotlin** | `2.4.21` | Pinned in `libs.versions.toml` and verified against `kotlin.version` in `gradle.properties`. |
| **Shadow plugin** | `9.6.1` | Optional (`com.gradleup.shadow`); required when generating runtime library loaders. |

## Quick Start

In a standalone module's `settings.gradle.kts`, resolve the plugins and version catalog from `https://maven.xali.host/releases` (checking `mavenLocal()` first for local development):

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
            if (requested.id.id.startsWith("mc.xalitoria.")) useVersion("0.4.5")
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
            from("mc.xalitoria:xali-catalog:0.4.5")
        }
    }
}
```

Apply the plugins in `build.gradle.kts`:

```kotlin
plugins {
    kotlin("jvm")
    id("mc.xalitoria.conventions")
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow)
}

paper {
    name = "XaliExample"
    main = "mc.xalitoria.example.paper.XaliExample"
    apiVersion = "26.3"
    foliaSupported = true
}
```

Start a local dev server with the plugin installed:

```console
user $ ./gradlew runServer
```

## Wiki Index

- **[Installation](Installation)** — configuring `settings.gradle.kts`, `gradle.properties`, Gradle daemon JVM toolchains, standalone vs. workspace builds, and local publishing via `publishToMavenLocal`.
- **[Plugin DSL](Plugin-DSL)** — full reference for `mc.xalitoria.conventions` (source layout, compiler previews, content-filtered repositories, jar naming, `build/dist` layout) and `mc.xalitoria.minecraft` (`paper { }`, `velocity { }`, dependencies, runtime library loaders, and multi-platform examples).
- **[Dev Servers and Publishing](Dev-Servers-and-Publishing)** — Paper, Folia, and Velocity dev server tasks, JetBrains Runtime hot-swap and port `5005` debugging, plus `maven-publish` integration, credentials, and `checkNotPublished` overwrite guards.
- **[Version Catalog](Version-Catalog)** — consuming `mc.xalitoria:xali-catalog` (`libs.*`), overview of catalog groups and bundles, exact-pin rules, and releasing new catalog versions.
- **[Troubleshooting](Troubleshooting)** — diagnosing `kotlin.version` mismatches, content-filtered repository misses, `checkNotPublished` failures, runtime library caches, JVM toolchain issues, and Gradle offline mode.

## See Also

- [README](https://github.com/Xalitoria/xali-gradle/blob/main/README.md) — architecture overview and source file map.
- [`build.gradle.kts`](https://github.com/Xalitoria/xali-gradle/blob/main/build.gradle.kts) — plugin declarations and catalog publication setup.
- [`libs.versions.toml`](https://github.com/Xalitoria/xali-gradle/blob/main/libs.versions.toml) — canonical dependency and plugin pins.
