# Troubleshooting

Common build, repository, loader, and dev server errors with `xali-gradle`, why they happen, and how to fix them.

## Build and Repositories

### `kotlin.version` Mismatch

**Why this happens:** Gradle stops with `kotlin.version is ... in gradle.properties but the catalog's kotlin is ...`. Gradle runs `settings.gradle.kts` before it loads the version catalog, so it reads the Kotlin version from `gradle.properties` first. Later, `mc.xalitoria.conventions` checks that `gradle.properties` matches `libs.versions.toml`.

**How to fix it:** Update `kotlin.version` to match `kotlin` in `libs.versions.toml` (currently `2.5.0`):

**File:** `gradle.properties`
```properties
kotlin.version=2.5.0
```

### Dependency Not Found (`Could not find ...`)

**Why this happens:** `mc.xalitoria.conventions` registers only `mavenXalitoria()`, `mavenCentral()`, and Xali `mavenLocal()`, and every repository helper filters which groups it serves (see [Plugin DSL](Plugin-DSL#content-filtered-repositories)). If you forgot a helper or a library's group is outside the filter, Gradle skips that repository.

**How to fix it:** Import the matching helper from `mc.xalitoria.gradle.repo` (such as `mavenPaperMC()`, `mavenHelpChat()`, `mavenNexo()`, or `mavenSpigotMC()`), or add a filtered custom repository:

**File:** `build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.repo.mavenNexo
import mc.xalitoria.gradle.repo.mavenPaperMC

repositories {
    mavenPaperMC()
    mavenNexo()
    maven("https://repo.example.com/releases") {
        content { includeGroupAndSubgroups("com.example") }
    }
}
```

For `com.discordsrv:discordsrv-api:3.0.0-SNAPSHOT` (not on a public Maven repo yet), add `mavenDiscordSrv()` to `repositories { }`, clone [DiscordSRV/Ascension](https://github.com/DiscordSRV/Ascension), and publish its API locally:

```bash
git clone https://github.com/DiscordSRV/Ascension.git
cd Ascension
./gradlew :api:publishToMavenLocal
```

### Gradle Offline Mode (`--offline`) Fails After a Fresh Clone

**Why this happens:** `--offline` tells Gradle not to touch the network. If dependencies or plugin versions have never been downloaded on your machine, the local Gradle cache does not have them yet.

**How to fix it:** Run one online build first to fill Gradle's cache, then run offline builds afterward:

```bash
./gradlew build
./gradlew build --offline
```

> [!NOTE]
> `loader.json` decides which built-in `maven*()` repos to include using local metadata (no internet needed) across all `api(...)` libraries and the libraries they depend on. Custom `maven(...)` repos are always included because Gradle hides their `content { ... }` filters from plugins. As a result, online and `--offline` builds always create the exact same `loader.json`.

### Build Cannot Find a Local `xali-gradle` or `xali-catalog` Version

**Why this happens:** Another repository cannot resolve an unreleased version of `xali-gradle` or `xali-catalog` until it is installed into your local Maven cache (`~/.m2`).

**How to fix it:** Publish `xali-gradle` locally first:

```bash
cd xali-gradle
./gradlew publishToMavenLocal
```

## Runtime Library Loaders

### `NoClassDefFoundError` or `ClassNotFoundException` at Runtime

**Why this happens:** Your plugin tried to use a class that was neither packed into your **shadow jar** (a single jar containing your plugin plus its bundled dependencies) nor listed for automatic download by the runtime loader. Common causes:
- External libraries were declared with `implementation(...)`, but Shadow was not applied to pack them in.
- External libraries were declared with `api(...)`, but Shadow was not applied (so `PaperLoader` / `VelocityLoader` was never generated).
- `shadowJar { minimize() }` deleted a class that is only loaded dynamically by name (reflection).

**How to fix it:** Apply Shadow, put local sibling modules under `implementation(...)`, and put external runtime libraries under `api(...)` (see [Plugin DSL](Plugin-DSL#runtime-library-loading)):

**File:** `build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.sibling

plugins {
    alias(libs.plugins.shadow)
}

dependencies {
    implementation(sibling("common")) // Shaded into the jar
    api(kotlin("stdlib"))             // Downloaded at startup by the generated loader
}
```

### Stale or Corrupted `libraries/` Cache

**Why this happens:** A server cached an outdated or half-downloaded library jar on disk.

**How to fix it:**
- **Paper / Folia**: `PaperLoader` uses Paper's `MavenLibraryResolver`, which saves jars in `<server>/libraries/`. Delete the broken artifact folder and restart:

  ```bash
  rm -rf run/libraries/com/xalitoria/<artifact>/<version>
  ```

- **Velocity**: `VelocityLoader` stores jars in `<dataDirectory>/libraries/<group>.<name>-<version>.jar` and verifies every file's SHA-256 checksum against `loader.json` on startup. Missing or changed jars are re-downloaded to a `.part` file and moved into place once verified. If downloads fail, check the proxy log for repository URLs and HTTP status codes.

### Velocity Fails With `"Can't create plugin"`

**Why this happens:** Velocity expects either an `@Inject` constructor or a generated `VelocityLoader`. Without Shadow and at least one external `api(...)` dependency, `mc.xalitoria.minecraft` skips loader generation.

**How to fix it:** Apply Shadow and add at least one external runtime dependency with `api(...)`:

**File:** `build.gradle.kts`
```kotlin
plugins {
    alias(libs.plugins.shadow)
}

dependencies {
    api(kotlin("stdlib"))
}
```

## Toolchain and Gradle Daemon JVM

### Stale `JAVA_HOME` or Wrong JDK Version

**Why this happens:** `xali-gradle` requires **Java 25** for the Gradle daemon (`gradle/gradle-daemon-jvm.properties`: `toolchainVersion=25`) and default compilation toolchains. An older JDK or stale `JAVA_HOME` breaks `./gradlew`.

**How to fix it:**

1. Enable Foojay so Gradle can download JDK 25 automatically:

   **File:** `settings.gradle.kts`
   ```kotlin
   plugins {
       id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
   }
   ```

2. Point `JAVA_HOME` at JDK 25, or clear a stale `JAVA_HOME` so Gradle reads `gradle/gradle-daemon-jvm.properties`:

   ```bash
   unset JAVA_HOME
   ./gradlew --version
   ```

3. Update `gradle/gradle-daemon-jvm.properties` whenever changing the daemon JVM version:

   ```bash
   ./gradlew updateDaemonJvm --jvm-version=25
   ```

### JetBrains Runtime Unavailable for `runServer`

**Why this happens:** `runServer` enables `hotSwap = true` by default, which requests a Java 25 JetBrains Runtime (`JvmVendorSpec.JETBRAINS`) for DCEVM class reloading.

**How to fix it:** Run once online with Foojay enabled so Gradle downloads the toolchain, or turn off `hotSwap`:

**File:** `build.gradle.kts`
```kotlin
paper {
    server {
        hotSwap = false
    }
}
```

## Publishing and Jar Collisions

### `checkNotPublished` Fails on Upload

**Why this happens:** Publishing stops with `... is already on https://maven.xali.host/releases`. `checkNotPublished` got HTTP `200` from the target POM URL and blocked the overwrite because servers keep cached downloads indefinitely.

**How to fix it:** Bump `version` before publishing:

**File:** `build.gradle.kts`
```kotlin
version = "0.3.4"
```

For a rare emergency overwrite (only when no servers have cached the old upload):

```bash
./gradlew publish -Pxali.overwrite=true
```

> [!NOTE]
> If the error says `Could not tell whether ... is on ...`, check your internet connection or proxy settings for `https://maven.xali.host/releases`.

### `Jar tasks write the same file`

**Why this happens:** Two enabled `Jar` tasks (usually plain `jar` and `shadowJar`) are configured to output the exact same filename.

**How to fix it:** Disable the plain `jar` task when `shadowJar` is your main plugin jar (or give one task a different classifier):

**File:** `build.gradle.kts`
```kotlin
tasks {
    jar { enabled = false }
    build { dependsOn(shadowJar) }
}
```

### Two Subprojects Collide as `net.xalitoria:api`

**Why this happens:** Two subprojects both named `api` share the same `group`, so Gradle treats them as the same artifact and one hides the other.

**How to fix it:** Give each subproject a unique `group` in your root build script:

**File:** `build.gradle.kts`
```kotlin
subprojects {
    group = when (name) {
        "api" -> "net.xalitoria.<module>"
        "common" -> "com.xalitoria.<module>"
        "paper" -> "mc.xalitoria.<module>.paper"
        "velocity" -> "mc.xalitoria.<module>.velocity"
        else -> error("No group for $path")
    }
}
```

## See Also

- [Installation](Installation) — initial setup, `gradle.properties`, and daemon JVM configuration.
- [Plugin DSL](Plugin-DSL) — `api` vs. `implementation`, repository filters, and runtime loaders.
- [Dev Servers and Publishing](Dev-Servers-and-Publishing) — dev server tasks, hot-swap, and Maven publishing.
