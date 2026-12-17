# Installation

`xali-gradle` is a standalone Gradle build published to `https://maven.xali.host/releases`. It ships two Gradle plugins (`mc.xalitoria.conventions` and `mc.xalitoria.minecraft`) plus the `mc.xalitoria:xali-catalog` **version catalog** (a shared list of pinned library versions).

## Prerequisites

- **Gradle `9.9.4`** through the repository wrapper (`./gradlew`).
- **Java `25`** for the Gradle daemon (the background process that runs your builds) and the default **toolchain** (the JDK Gradle uses to compile code). Pin it in `gradle/gradle-daemon-jvm.properties` (`toolchainVersion=25`) and enable `org.gradle.toolchains.foojay-resolver-convention` so Gradle downloads JDK 25 automatically if you do not have it yet.
- **Kotlin `2.5.0`** set in `gradle.properties`.

## Minimum Files for a New Paper Plugin

`mc.xalitoria.conventions` uses flat folders (`kotlin/` instead of `src/main/kotlin/`). A starter Paper plugin needs five files total: four Gradle files (`gradle/gradle-daemon-jvm.properties`, `gradle.properties`, `settings.gradle.kts`, and `build.gradle.kts`) and one plugin class.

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

1. Pin the Gradle daemon JVM version.

   **File:** `gradle/gradle-daemon-jvm.properties`
   ```properties
   toolchainVersion=25
   ```

2. Set the Kotlin version and Gradle speed flags. Gradle cannot read version catalogs inside `settings.gradle.kts`, so `kotlin.version` lives here and gets checked against `libs.versions.toml` when the build runs.

   **File:** `gradle.properties`
   ```properties
   kotlin.code.style=official
   kotlin.version=2.5.0

   org.gradle.configuration-cache=true
   org.gradle.configuration-cache.parallel=true
   org.gradle.parallel=true
   org.gradle.caching=true
   org.gradle.vfs.watch=true
   org.gradle.jvmargs=-Xmx4G -XX:MaxMetaspaceSize=1G
   kotlin.parallel.tasks.in.project=true
   ```

3. Configure **plugin management** (where Gradle downloads build plugins from), **dependency resolution** (where Gradle downloads libraries and the shared version catalog from), and Foojay. Putting `mavenLocal()` before `maven.xali.host` lets your local test builds win over remote releases.

   **File:** `settings.gradle.kts`
   ```kotlin
   rootProject.name = "my-plugin" // Produces xali-my-plugin-0.1.0.jar (`xali-` is always prepended)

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

   > [!IMPORTANT]
   > Both blocks limit `mavenLocal()` and `maven.xali.host` to `mc.xalitoria` using `includeGroupAndSubgroups`. `mc.xalitoria.conventions` adds `mavenXalitoria()`, `mavenCentral()`, and Xali `mavenLocal()` by default. Import only the extra platform or plugin repositories you need from `mc.xalitoria.gradle.repo` (like `mavenPaperMC()`).

4. Apply the plugins and configure your Paper plugin descriptor. The Shadow plugin (`shadowJar`) packs your plugin's own code and local modules into one ready-to-drop jar while keeping `api(...)` libraries outside so Paper downloads them automatically on startup.

   **File:** `build.gradle.kts`
   ```kotlin
   import mc.xalitoria.gradle.repo.mavenPaperMC

   plugins {
       kotlin("jvm")
       id("mc.xalitoria.conventions")
       id("mc.xalitoria.minecraft")
       alias(libs.plugins.shadow)
   }

   group = "com.example.myplugin"
   version = "0.1.0"

   repositories {
       mavenPaperMC()
   }

   paper {
       name = "MyPlugin"
       main = "com.example.myplugin.MyPlugin"
       apiVersion = "26.2"
       foliaSupported = true
   }

   dependencies {
       api(kotlin("stdlib"))       // Downloaded by PaperLoader when the server starts
       compileOnly(libs.paper.api) // Provided by the Paper server
   }

   tasks {
       jar { enabled = false }
       shadowJar { minimize() }
       build { dependsOn(shadowJar) }
   }
   ```

5. Create your plugin main class.

   **File:** `kotlin/com/example/myplugin/MyPlugin.kt`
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

   ```bash
   ./gradlew runServer
   ```

   > [!NOTE]
   > The default `runServer` build is Paper **26.2**. If your plugin sets `apiVersion = "26.3"`, a 26.2 server will reject it — either use `apiVersion = "26.2"` while testing on the default dev server, or pin a 26.3 Paper build in `paper { server { ... } }` (see [Pinned Server Builds](Dev-Servers-and-Publishing#pinned-server-builds)).

## Multi-Project Setup

When your repository has subprojects (such as `common`, `paper`, and `velocity`), apply Kotlin first, then `mc.xalitoria.conventions` and `mc.xalitoria.minecraft` in the root build script:

**File:** `build.gradle.kts`
```kotlin
plugins {
    kotlin("jvm")                          // or kotlin("multiplatform") before conventions
    id("mc.xalitoria.conventions")
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow) apply false // apply inside platform subprojects that build plugin jars
}
```

- `mc.xalitoria.conventions` automatically applies itself to the root project and every child subproject.
- `mc.xalitoria.minecraft` automatically applies itself to child subprojects named `paper` or `velocity`.

> [!TIP]
> Import `mc.xalitoria.gradle.sibling` and write `implementation(sibling("common"))` in subprojects to depend on a neighboring module without worrying about how deeply it is nested.

## Publishing Locally (`publishToMavenLocal`)

To test unpublished edits to `xali-gradle` or `libs.versions.toml` in another repo, install them into your local Maven cache (`~/.m2`, or whatever `localRepository` is set in `~/.m2/settings.xml`):

```bash
cd xali-gradle
./gradlew build publishToMavenLocal
```

This installs:

- `mc.xalitoria:xali-gradle:<version>`
- Plugin markers for `mc.xalitoria.conventions` and `mc.xalitoria.minecraft`
- `mc.xalitoria:xali-catalog:<version>`

Nothing is uploaded online. Because `settings.gradle.kts` checks `mavenLocal()` before `maven.xali.host`, your local copy takes priority automatically.

## See Also

- Learn about source folders, repositories, plugin descriptors, and runtime loaders in [Plugin DSL](Plugin-DSL).
- Run local test servers and publish libraries in [Dev Servers and Publishing](Dev-Servers-and-Publishing).
- Fix JDK or Gradle daemon problems in [Troubleshooting](Troubleshooting#toolchain-and-gradle-daemon-jvm).
