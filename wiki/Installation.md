# Installation

`xali-gradle` is an independent Gradle build that produces two plugins (`mc.xalitoria.conventions` and `mc.xalitoria.minecraft`) and a version catalog (`mc.xalitoria:xali-catalog`). How a module consumes them depends on whether it builds as a standalone repository or inside the unified `xali` workspace.

## Prerequisites

- **Gradle `9.9.2`** via the repository wrapper (`./gradlew`).
- **Java `25`** for the Gradle daemon JVM and default compilation toolchain. The wrapper pins the daemon JVM via `gradle/gradle-daemon-jvm.properties` (`toolchainVersion=25`) and enables automatic JDK downloads through `org.gradle.toolchains.foojay-resolver-convention`.
- **Kotlin `2.4.21`** declared in `gradle.properties`.

## Standalone Repository Setup

A standalone module repository fetches `xali-gradle` and `xali-catalog` from `https://maven.xali.host/releases`, checking `mavenLocal()` first so locally published development builds take precedence.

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

## Multi-Repo Workspace Setup

When Xali repositories are checked out side by side in the unified `xali` workspace, the root `settings.gradle.kts` includes `xali-gradle` as a composite build and loads `libs.versions.toml` directly from disk:

```kotlin
dependencyResolutionManagement {
    @Suppress("UnstableApiUsage")
    repositories {
        mavenCentral()
    }
    versionCatalogs {
        create("libs") {
            from(files("xali-gradle/libs.versions.toml"))
        }
    }
}

pluginManagement {
    includeBuild("xali-gradle")
    plugins {
        val kotlinVersion = providers.gradleProperty("kotlin.version").get()
        kotlin("jvm") version kotlinVersion
        kotlin("plugin.serialization") version kotlinVersion
    }
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
```

The root `build.gradle.kts` declares the plugins once with `apply false` so every module shares a single plugin classpath:

```kotlin
plugins {
    base
    kotlin("jvm") apply false
    kotlin("plugin.serialization") apply false
    alias(libs.plugins.shadow) apply false
    id("mc.xalitoria.minecraft") apply false
    id("mc.xalitoria.conventions") apply false
}
```

The root `gradle.properties` enables workspace mode and Configure on Demand:

```properties
xali.workspace=true
kotlin.version=2.4.21
org.gradle.configureondemand=true
```

### Standalone vs. Workspace Differences

Setting `xali.workspace=true` changes how `mc.xalitoria.conventions` wires repositories, outputs, and dev servers:

| Behavior | Standalone (`xali.workspace` unset) | Workspace (`xali.workspace=true`) |
|---|---|---|
| **Plugin & catalog source** | `mavenLocal()` then `maven.xali.host` | `includeBuild("xali-gradle")` and local `libs.versions.toml` |
| **Jar output directory** | `<module>/build/libs/` | `<root>/build/libs/<module>/` and `<root>/build/dist/` |
| **Sibling Xali libraries** | Resolved from `mavenLocal()` then `maven.xali.host` | Live project substitution (`:util:*`, `:<mod>:api`) on compile and test runtime classpaths |
| **Dev server directory** | `<project>/run` (Paper default) | Shared `<root>/run/folia` (Folia) and `<root>/run/velocity` for workspace plugin modules |
| **Local Maven lookup for Xali groups** | First (before `maven.xali.host`) | Last (`xali-local-fallback`), so published releases win unless a newer version is local-only |

> [!TIP]
> Always use `sibling("common")` (imported from `mc.xalitoria.gradle`) instead of hardcoded paths like `project(":chat:common")`. `sibling("common")` resolves to `:chat:common` inside the workspace and `:common` in a standalone clone, keeping build scripts portable between both layouts.

## Publishing Locally (`publishToMavenLocal`)

To test unreleased changes to `xali-gradle` or `libs.versions.toml` from a standalone repository outside the workspace, install them into your local Maven repository (`~/.m2`, or the `localRepository` configured in `~/.m2/settings.xml`):

```console
user $ cd xali-gradle
user $ ./gradlew build publishToMavenLocal
```

This publishes:

- `mc.xalitoria:xali-gradle:<version>`
- Plugin markers for `mc.xalitoria.conventions` and `mc.xalitoria.minecraft`
- `mc.xalitoria:xali-catalog:<version>`

Nothing is uploaded to any remote repository. Inside the `xali` workspace, `publishToMavenLocal` is unnecessary because `includeBuild("xali-gradle")` compiles `xali-gradle` automatically before the main build starts.

## Next Steps

- Configure source layout, compiler options, repositories, descriptors, and runtime loaders in [Plugin DSL](Plugin-DSL).
- Run dev servers and publish releases to `maven.xali.host` in [Dev Servers and Publishing](Dev-Servers-and-Publishing).
