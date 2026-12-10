# xali-gradle

**xali-gradle** provides shared Gradle build logic for Kotlin Minecraft plugins targeting Paper, Folia, and Velocity. It consists of two Gradle plugins and one version catalog:

- **`mc.xalitoria.conventions`** — configures a flat `kotlin/`/`java/`/`resources/` source layout, Java 25 and Kotlin compiler flags, content-filtered repositories, consistent jar naming, and Maven publishing with overwrite protection.
- **`mc.xalitoria.minecraft`** — generates `paper-plugin.yml` and `velocity-plugin.json` from a Kotlin DSL, builds runtime library loaders (`PaperLoader` and `VelocityLoader` backed by `loader.json`) for `api(...)` dependencies, and adds Paper, Folia, and Velocity dev server tasks.
- **`mc.xalitoria:xali-catalog`** — publishes [`libs.versions.toml`](https://github.com/Xalitoria/xali-gradle/blob/main/libs.versions.toml) as a Gradle version catalog (`libs.*`) so projects share exact dependency and plugin versions.

> [!NOTE]
> `xali-gradle` targets Paper/Folia and Velocity only. Its DSL is pure Kotlin and requires no Groovy or legacy `plugin-yml` plugin.

## Requirements

| Component | Version | Notes |
|---|---|---|
| **xali-gradle / xali-catalog** | `0.4.6` | Published to `https://maven.xali.host/releases` under group `mc.xalitoria`. |
| **Gradle** | `9.9.2` | Invoked through the repository wrapper (`./gradlew`). |
| **Java** | `25` | Used for the Gradle daemon, plugin builds, and precompiled loaders (matches Paper 26 and Velocity 4). |
| **Kotlin** | `2.4.21` | Pinned in `libs.versions.toml` and verified against `kotlin.version` in `gradle.properties`. |
| **Shadow plugin** | `9.6.1` | Optional (`com.gradleup.shadow`); required when generating runtime library loaders. |

## Quick Start

A new Paper plugin needs three Gradle files and a plugin main class.

1. Set the Kotlin version:

**File:** `gradle.properties`
```properties
kotlin.code.style=official
kotlin.version=2.4.21
```

2. Resolve the plugins and version catalog:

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
            if (requested.id.id.startsWith("mc.xalitoria.")) useVersion("0.4.6")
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
            from("mc.xalitoria:xali-catalog:0.4.6")
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
```

3. Apply the plugins and configure Paper:

**File:** `build.gradle.kts`
```kotlin
plugins {
    kotlin("jvm")
    id("mc.xalitoria.conventions")
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow)
}

version = "0.1.0"

paper {
    name = "XaliExample"
    main = "mc.xalitoria.example.paper.XaliExample"
    apiVersion = "26.3"
    foliaSupported = true
}

dependencies {
    api(kotlin("stdlib"))       // Downloaded by the server at startup (not shaded)
    compileOnly(libs.paper.api) // Provided by the Paper server
}

tasks {
    jar { enabled = false }
    build { dependsOn(shadowJar) }
}
```

4. Place `XaliExample.kt` in `kotlin/mc/xalitoria/example/paper/` and start a local dev server:

```console
user $ ./gradlew runServer
```

> [!TIP]
> See [Installation](Installation#minimum-files-for-a-new-paper-plugin) for the complete file tree, daemon JVM configuration, and starter main class.

## Documentation

| Page | Covers |
|---|---|
| [Installation](Installation) | Minimum files for a new Paper plugin, `settings.gradle.kts`, `gradle.properties`, Java 25 toolchains, and `publishToMavenLocal`. |
| [Plugin DSL](Plugin-DSL) | Reference for `mc.xalitoria.conventions` and `mc.xalitoria.minecraft`, `api` vs. `implementation`, runtime loaders, and Paper/Velocity examples. |
| [Dev Servers and Publishing](Dev-Servers-and-Publishing) | Paper, Folia, and Velocity dev servers, JetBrains Runtime hot-swap, debugging on port `5005`, and Maven publishing. |
| [Version Catalog](Version-Catalog) | Consuming `mc.xalitoria:xali-catalog` (`libs.*`), catalog groups and bundles, version pin rules, and releasing updates. |
| [Troubleshooting](Troubleshooting) | Cause-and-fix recipes for `kotlin.version` mismatches, repository misses, `checkNotPublished`, loader caches, and toolchains. |

## See Also

- [README](https://github.com/Xalitoria/xali-gradle/blob/main/README.md) — architecture overview and source file map.
- [`build.gradle.kts`](https://github.com/Xalitoria/xali-gradle/blob/main/build.gradle.kts) — plugin declarations and catalog publication setup.
- [`libs.versions.toml`](https://github.com/Xalitoria/xali-gradle/blob/main/libs.versions.toml) — canonical dependency and plugin pins.

## External Resources

- **GitHub**: [Xalitoria/xali-gradle](https://github.com/Xalitoria/xali-gradle) ([Issues](https://github.com/Xalitoria/xali-gradle/issues), [License](https://github.com/Xalitoria/xali-gradle/blob/main/LICENSE))
- **Maven Repository**: [maven.xali.host/releases](https://maven.xali.host/releases) (`mc.xalitoria:xali-catalog`, `mc.xalitoria.minecraft`, `mc.xalitoria.conventions`)
- **Documentation**: [Gradle User Guide](https://docs.gradle.org/current/userguide/userguide.html), [Paper Plugins](https://docs.papermc.io/paper/dev/getting-started/paper-plugins/), [Velocity Plugins](https://docs.papermc.io/velocity/dev/creating-your-first-plugin/)
