# Installation

`xali-gradle` is a standalone Gradle build published to `https://maven.xali.host/releases`. It provides `mc.xalitoria.conventions`, `mc.xalitoria.minecraft`, and the `mc.xalitoria:xali-catalog` version catalog.

## Prerequisites

- **Gradle `9.9.2`** via the repository wrapper (`./gradlew`).
- **Java `25`** for the Gradle daemon and default compilation toolchain. Pin it in `gradle/gradle-daemon-jvm.properties` (`toolchainVersion=25`) and enable `org.gradle.toolchains.foojay-resolver-convention` for automatic JDK downloads.
- **Kotlin `2.4.21`** declared in `gradle.properties`.

## Minimum Files for a New Paper Plugin

`mc.xalitoria.conventions` uses a flat directory layout (`kotlin/` instead of `src/main/kotlin/`). A minimal Paper plugin requires five files:

```text
my-plugin/
├── gradle/
│   └── gradle-daemon-jvm.properties
├── gradle.properties
├── settings.gradle.kts
├── build.gradle.kts
└── kotlin/
    └── com/example/myplugin/
        └── MyPlugin.kt
```

1. Pin the Gradle daemon JVM in **`gradle/gradle-daemon-jvm.properties`**:

```properties
toolchainVersion=25
```

2. Set the Kotlin version and Gradle flags in **`gradle.properties`**. Gradle cannot read version catalogs inside `settings.gradle.kts`, so `kotlin.version` is declared here and checked against `libs.versions.toml` during configuration:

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

3. Configure repositories, the version catalog, and Foojay in **`settings.gradle.kts`**. `mavenLocal()` is listed before `maven.xali.host` so local builds take precedence:

```kotlin
rootProject.name = "my-plugin"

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
> Both blocks restrict `mavenLocal()` and `maven.xali.host` to `mc.xalitoria` via `includeGroupAndSubgroups`. Minecraft dependency repositories (PaperMC, CodeMC, JitPack, and others) are registered automatically by `mc.xalitoria.conventions`.

4. Apply the plugins and declare the Paper descriptor in **`build.gradle.kts`**:

```kotlin
plugins {
    kotlin("jvm")
    id("mc.xalitoria.conventions")
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow)
}

group = "com.example.myplugin"
version = "0.1.0"

paper {
    name = "MyPlugin"
    main = "com.example.myplugin.MyPlugin"
    apiVersion = "26.3"
    foliaSupported = true
}

dependencies {
    api(kotlin("stdlib"))       // Downloaded by PaperLoader at server startup
    compileOnly(libs.paper.api) // Provided by the Paper server
}

tasks {
    jar { enabled = false }
    shadowJar { minimize() }
    build { dependsOn(shadowJar) }
}
```

5. Add the entry point in **`kotlin/com/example/myplugin/MyPlugin.kt`**:

```kotlin
package com.example.myplugin

import org.bukkit.plugin.java.JavaPlugin

class MyPlugin : JavaPlugin() {
    override fun onEnable() {
        logger.info("MyPlugin enabled.")
    }
}
```

6. Build the plugin and start a local Paper dev server:

```console
user $ ./gradlew runServer
```

## Multi-Project Setup

In a multi-project repository (for example `common`, `paper`, and `velocity`), apply Kotlin first, then `mc.xalitoria.conventions` and `mc.xalitoria.minecraft` in the root **`build.gradle.kts`**:

```kotlin
plugins {
    kotlin("jvm")                          // or kotlin("multiplatform") before conventions
    id("mc.xalitoria.conventions")
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow) apply false // apply in platform subprojects that shade/load libraries
}
```

- `mc.xalitoria.conventions` applies itself automatically to the root project and every child subproject.
- `mc.xalitoria.minecraft` applies itself automatically to child subprojects named `paper` or `velocity`.

> [!TIP]
> Import `mc.xalitoria.gradle.sibling` and use `implementation(sibling("common"))` in subproject build scripts to reference sibling projects cleanly regardless of nesting depth.

## Publishing Locally (`publishToMavenLocal`)

To test unreleased changes to `xali-gradle` or `libs.versions.toml` from another repository, install them into the local Maven repository (`~/.m2`, or the `localRepository` configured in `~/.m2/settings.xml`):

```console
user $ cd xali-gradle
user $ ./gradlew build publishToMavenLocal
```

This installs:

- `mc.xalitoria:xali-gradle:<version>`
- Plugin markers for `mc.xalitoria.conventions` and `mc.xalitoria.minecraft`
- `mc.xalitoria:xali-catalog:<version>`

Nothing is uploaded to any remote repository. Because `settings.gradle.kts` checks `mavenLocal()` before `maven.xali.host`, local builds take precedence automatically.

## Next Steps

- Configure source layout, repositories, descriptors, and runtime loaders in [Plugin DSL](Plugin-DSL).
- Run dev servers and publish libraries in [Dev Servers and Publishing](Dev-Servers-and-Publishing).
- Diagnose JDK or Gradle daemon issues in [Troubleshooting](Troubleshooting#toolchain-and-gradle-daemon-jvm).
