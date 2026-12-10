# Installation

`xali-gradle` is an independent Gradle build that produces two plugins (`mc.xalitoria.conventions` and `mc.xalitoria.minecraft`) and a version catalog (`mc.xalitoria:xali-catalog`).

## Prerequisites

- **Gradle `9.9.2`** via the repository wrapper (`./gradlew`).
- **Java `25`** for the Gradle daemon JVM and default compilation toolchain. The wrapper pins the daemon JVM via `gradle/gradle-daemon-jvm.properties` (`toolchainVersion=25`) and enables automatic JDK downloads through `org.gradle.toolchains.foojay-resolver-convention`.
- **Kotlin `2.4.21`** declared in `gradle.properties`.

## Repository Setup

A repository fetches `xali-gradle` and `xali-catalog` from `https://maven.xali.host/releases`, checking `mavenLocal()` first so locally published development builds take precedence.

### `settings.gradle.kts`

Configure `pluginManagement`, `dependencyResolutionManagement`, and the Foojay toolchain resolver:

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
        kotlin("multiplatform") version kotlinVersion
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

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
```

> [!IMPORTANT]
> Both `pluginManagement` and `dependencyResolutionManagement` restrict `mavenLocal()` and `maven.xali.host` to `mc.xalitoria` via `includeGroupAndSubgroups`. Module-level dependency repositories (PaperMC, CodeMC, JitPack, etc.) are configured automatically by `mc.xalitoria.conventions`.

### `gradle.properties`

Gradle cannot access version catalogs inside `settings.gradle.kts`, so every repository declares `kotlin.version` in `gradle.properties`. During configuration, `mc.xalitoria.conventions` verifies that `kotlin.version` equals `kotlin` in `libs.versions.toml` and fails the build if they differ.

```properties
kotlin.code.style=official
kotlin.version=2.4.21

org.gradle.configuration-cache=true
org.gradle.configuration-cache.parallel=true
org.gradle.parallel=true
org.gradle.caching=true
org.gradle.vfs.watch=true
org.gradle.jvmargs=-Xmx4G -XX:MaxMetaspaceSize=1G
kotlin.parallel.tasks.in.project=true
```

### Applying the Plugins

In the module's `build.gradle.kts`, apply the Kotlin plugin first, followed by `mc.xalitoria.conventions` and (for server plugins) `mc.xalitoria.minecraft`:

```kotlin
plugins {
    kotlin("jvm")                          // or kotlin("multiplatform") before conventions
    id("mc.xalitoria.conventions")
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow) apply false // apply in platform subprojects that shade/load libraries
}
```

`mc.xalitoria.conventions` automatically applies itself to the module and all child projects below it. Similarly, `mc.xalitoria.minecraft` automatically applies itself to child projects named `paper` or `velocity`.

> [!TIP]
> Use `sibling("common")` (imported from `mc.xalitoria.gradle`) in subproject build scripts to reference sibling subprojects cleanly regardless of project nesting.

## Publishing Locally (`publishToMavenLocal`)

To test unreleased changes to `xali-gradle` or `libs.versions.toml` from another repository, install them into your local Maven repository (`~/.m2`, or the `localRepository` configured in `~/.m2/settings.xml`):

```console
user $ cd xali-gradle
user $ ./gradlew build publishToMavenLocal
```

This publishes:

- `mc.xalitoria:xali-gradle:<version>`
- Plugin markers for `mc.xalitoria.conventions` and `mc.xalitoria.minecraft`
- `mc.xalitoria:xali-catalog:<version>`

Nothing is uploaded to any remote repository. Because `settings.gradle.kts` checks `mavenLocal()` before `maven.xali.host`, local snapshots and test builds take precedence automatically.

## Next Steps

- Configure source layout, compiler options, repositories, descriptors, and runtime loaders in [Plugin DSL](Plugin-DSL).
- Run dev servers and publish releases to `maven.xali.host` in [Dev Servers and Publishing](Dev-Servers-and-Publishing).
