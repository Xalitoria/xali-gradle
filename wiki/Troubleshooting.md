# Troubleshooting

Common build, repository, loader, and dev server errors with `xali-gradle`.

---

## `kotlin.version` Mismatch

**Problem**: Build fails with `kotlin.version is ... in gradle.properties but the catalog's kotlin is ...`.

`settings.gradle.kts` reads the Kotlin plugin version from `gradle.properties` because version catalogs are unavailable during settings evaluation. `mc.xalitoria.conventions` verifies that both versions match.

**Fix**: Set `kotlin.version` in **`gradle.properties`** to match `kotlin` in `libs.versions.toml` (currently `2.4.21`):

```properties
kotlin.version=2.4.21
```

---

## Dependency Not Found (`Could not find ...`)

**Problem**: Gradle fails to resolve a dependency from a known Maven host.

Repositories added by `mc.xalitoria.conventions` use strict `mavenContent` filters (see [Plugin DSL](Plugin-DSL#content-filtered-repositories)). If a dependency's group is outside those filters or lives on an unregistered repository, Gradle skips it.

**Fix**: Import a built-in helper such as `mavenNexo()` or `mavenSpigotMC()`, or add a filtered repository in **`build.gradle.kts`**:

```kotlin
import mc.xalitoria.gradle.repo.mavenNexo

repositories {
    mavenNexo()
    maven("https://repo.example.com/releases") {
        content { includeGroupAndSubgroups("com.example") }
    }
}
```

For `com.discordsrv:discordsrv-api:3.0.0-SNAPSHOT` (not hosted on a public Maven repository), clone [DiscordSRV/Ascension](https://github.com/DiscordSRV/Ascension) and publish its API locally:

```console
user $ git clone https://github.com/DiscordSRV/Ascension.git
user $ cd Ascension
user $ ./gradlew :api:publishToMavenLocal
```

---

## `checkNotPublished` Fails on Upload

**Problem**: Publishing stops with:

```text
com.xalitoria:color:0.3.3 is already on https://maven.xali.host/releases. Raise the version, or pass -Pxali.overwrite=true to replace it (servers keep what they downloaded).
```

`checkNotPublished` received HTTP `200` from the target POM URL. Overwriting existing releases is blocked by default because servers cache downloaded jars indefinitely.

**Fix**: Raise `version` in **`build.gradle.kts`**:

```kotlin
version = "0.3.4"
```

For an emergency overwrite (only when no servers have cached the previous upload):

```console
user $ ./gradlew publish -Pxali.overwrite=true
```

> [!NOTE]
> If the error reads `Could not tell whether ... is on ...`, verify network connectivity and proxy settings for `https://maven.xali.host/releases`.

---

## Runtime Library Cache and Loader Problems

### `NoClassDefFoundError` or `ClassNotFoundException` at Runtime

**Problem**: Classes are missing when the server loads the plugin.

This occurs when external libraries are declared with `implementation(...)` without Shadow shading them, or when a sibling project (`sibling("common")`) is declared with `api(...)` (project dependencies are never written to `loader.json`).

**Fix**: Declare sibling projects with `implementation(...)` and external runtime libraries with `api(...)` (with Shadow applied) in **`build.gradle.kts`** (see [Plugin DSL](Plugin-DSL#runtime-library-loading)):

```kotlin
dependencies {
    implementation(sibling("common")) // Shaded into the jar
    api(kotlin("stdlib"))             // Downloaded at startup
}
```

### Stale or Corrupted `libraries/` Cache

**Problem**: A server loads an outdated or truncated library jar.

**Fix**:
- **Paper / Folia**: `PaperLoader` delegates to Paper's `MavenLibraryResolver`, which caches jars under `<server>/libraries/`. Remove the affected artifact directory and restart:

```console
user $ rm -rf run/libraries/com/xalitoria/<artifact>/<version>
```

- **Velocity**: `VelocityLoader` stores jars in `<dataDirectory>/libraries/<group>.<name>-<version>.jar` and verifies every file's SHA-256 against `loader.json` on startup. Missing or mismatched jars are re-downloaded to a `.part` file and moved into place once verified. Check the proxy log for suppressed repository URLs and HTTP status codes if downloads fail.

### Velocity Fails With `"Can't create plugin"`

**Problem**: Velocity fails to instantiate the plugin's `main` class.

Velocity requires either an `@Inject` constructor or a generated `VelocityLoader`. Without Shadow or at least one external `api(...)` dependency, no loader is generated.

**Fix**: Apply Shadow and declare at least one external runtime dependency with `api(...)` in **`build.gradle.kts`**:

```kotlin
plugins {
    alias(libs.plugins.shadow)
}

dependencies {
    api(kotlin("stdlib"))
}
```

---

## Toolchain and Gradle Daemon JVM

### Stale `JAVA_HOME` or Wrong JDK Version

**Problem**: `./gradlew` fails due to a missing or older JDK.

`xali-gradle` requires **Java 25** for both the Gradle daemon (`gradle/gradle-daemon-jvm.properties`: `toolchainVersion=25`) and default compilation toolchains.

**Fix**:

1. Enable Foojay in **`settings.gradle.kts`** for automatic JDK 25 downloads:

```kotlin
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
```

2. Point `JAVA_HOME` at JDK 25, or unset a stale `JAVA_HOME` so Gradle reads `gradle/gradle-daemon-jvm.properties`:

```console
user $ unset JAVA_HOME
user $ ./gradlew --version
```

3. Regenerate `gradle/gradle-daemon-jvm.properties` when changing the daemon JVM version:

```console
user $ ./gradlew updateDaemonJvm --jvm-version=25
```

### JetBrains Runtime Unavailable for `runServer`

**Problem**: `runServer` fails to provision a JetBrains Runtime toolchain.

`runServer` enables `hotSwap = true` by default, requesting `JvmVendorSpec.JETBRAINS` at Java 25 for DCEVM class redefinition.

**Fix**: Run once online with Foojay enabled to download the toolchain, or disable hot-swap in **`build.gradle.kts`**:

```kotlin
paper {
    server {
        hotSwap = false
    }
}
```

---

## Gradle Offline Mode (`--offline`)

**Problem**: Offline builds fail after a fresh clone or version bump, or `loader.json` lists extra repositories.

**Fix**: Run one online build first to populate Gradle's cache before using `--offline`:

```console
user $ ./gradlew build
user $ ./gradlew build --offline
```

> [!NOTE]
> Online builds probe repositories with HTTP `HEAD` (`RepositoryProbe`, cached 30 minutes per daemon for `200` hits; `404`/`410` and `maven-metadata.xml` are never cached) so `loader.json` lists only the repositories hosting resolved `api(...)` libraries. Under `--offline`, probing is skipped and every repository whose content filter matches is written instead. This works at runtime, though release builds should run online to keep `loader.json` minimal.

---

## Build Cannot Find `xali-gradle` or `xali-catalog`

**Problem**: Another repository cannot resolve an unreleased local version of `xali-gradle` or `xali-catalog`.

**Fix**: Install `xali-gradle` into `~/.m2` first:

```console
user $ cd xali-gradle
user $ ./gradlew publishToMavenLocal
```

---

## Jar Name and Project Coordinate Collisions

### `Jar tasks write the same file`

**Problem**: Two enabled `Jar` tasks resolve to the same output path (the error lists both task paths).

**Fix**: Disable the plain `jar` task in **`build.gradle.kts`** when `shadowJar` is the primary artifact (or assign a distinct classifier):

```kotlin
tasks {
    jar { enabled = false }
    build { dependsOn(shadowJar) }
}
```

### Two Subprojects Collide as `net.xalitoria:api`

**Problem**: Two subprojects both named `api` share the same `group` and shadow each other on classpaths.

**Fix**: Assign a unique per-part `group` in the root **`build.gradle.kts`**:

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
