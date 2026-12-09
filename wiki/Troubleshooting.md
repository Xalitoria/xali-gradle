# Troubleshooting

Common build, repository, loader, and runtime issues when working with `xali-gradle`.

---

## `kotlin.version is ... in gradle.properties but the catalog's kotlin is ...`

**Cause**: `settings.gradle.kts` cannot read `libs.versions.toml`, so it loads the Kotlin Gradle plugin version from `kotlin.version` in `gradle.properties`. `mc.xalitoria.conventions` checks that `kotlin.version` matches `kotlin` in `libs.versions.toml` so plugin compilation and runtime libraries never diverge.

**Fix**: Update `kotlin.version` in `gradle.properties` (and `kotlin` in `libs.versions.toml` if upgrading Kotlin) so both values are identical (currently `2.4.21`).

---

## Content-Filtered Repository Misses (`Could not find ...`)

**Cause**: Every repository configured by `mc.xalitoria.conventions` uses strict `mavenContent` group and release/snapshot filters (see [Plugin DSL](Plugin-DSL#content-filtered-repositories)). If a dependency belongs to a group that is not included in its repository's filter — or comes from a repository not registered by default — Gradle will not query that repository for it.

**Fixes**:
- Check whether `mc.xalitoria.gradle.repo` already provides an opt-in helper such as `mavenNexo()` or `mavenSpigotMC()`.
- Otherwise, add the repository in the module's `build.gradle.kts` with an explicit content filter:

  ```kotlin
  repositories {
      maven("https://repo.example.com/releases") {
          content { includeGroupAndSubgroups("com.example") }
      }
  }
  ```

- If the missing artifact is `com.discordsrv:discordsrv-api:3.0.0-SNAPSHOT`, no public repository hosts it yet. Build DiscordSRV Ascension locally (`./gradlew :api:publishToMavenLocal`) or run the workspace bootstrap script.

---

## `checkNotPublished` Fails on Upload

**Symptom**:

```text
com.xalitoria:color:0.3.3 is already on https://maven.xali.host/releases. Raise the version, or pass -Pxali.overwrite=true to replace it (servers keep what they downloaded).
```

**Cause**: `checkNotPublished` probed the target POM on `https://maven.xali.host/releases` and received HTTP `200`. Because servers cache downloaded jars permanently, overwriting an existing release is blocked by default.

**Fixes**:
- **Recommended**: Bump the artifact `version` in `build.gradle.kts` and publish the new version.
- **Emergency overwrite only**: If you are certain no external servers have cached the previous upload, override the guard explicitly:

  ```console
  user $ ./gradlew publish -Pxali.overwrite=true
  ```

- **Unexpected status (`Could not tell whether ... is on ...`)**: Check network connectivity to `https://maven.xali.host/releases` or verify that `maven.xali.host` is reachable without a proxy error.

---

## Runtime Library Cache & Loader Problems

### Libraries Missing at Runtime (`NoClassDefFoundError` / `ClassNotFoundException`)

**Cause**:
- External libraries were declared with `implementation(...)` in a project without Shadow shading them, or
- A sibling project (`sibling("common")`) was declared with `api(...)` — project dependencies are never written to `loader.json` because no Maven repository hosts them.

**Fix**: Declare external runtime libraries with `api(...)` (with `com.gradleup.shadow` applied) and sibling project dependencies with `implementation(...)`.

### Stale or Corrupted Server `libraries/` Cache

- **Paper / Folia**: `PaperLoader` delegates to Paper's `MavenLibraryResolver`, which caches jars in the server's shared `libraries/` directory. If a release was overwritten or a download was truncated, delete the affected artifact directory under `<server>/libraries/` and restart the server.
- **Velocity**: `VelocityLoader` stores jars in `<dataDirectory>/libraries/<group>.<name>-<version>.jar` and checks every file's SHA-256 against `loader.json` on every startup. Any missing or mismatched jar is automatically re-downloaded to a `.part` file and moved into place once verified. If downloads fail, inspect the proxy log for the suppressed repository URLs and HTTP status codes.

### Velocity Fails With `"Can't create plugin"`

**Cause**: Velocity requires either an `@Inject` constructor or a generated `VelocityLoader`. If a Velocity plugin declares **no** external `api(...)` libraries (or does not apply `com.gradleup.shadow`), no loader is generated and Velocity tries to instantiate your plain `main` class directly.

**Fix**: Apply `alias(libs.plugins.shadow)` and declare at least one external runtime library with `api(...)` (such as `api(kotlin("stdlib"))`).

---

## Toolchain & Gradle Daemon JVM Setup

### Stale `JAVA_HOME` or Wrong JDK Version

**Cause**: `xali-gradle` requires **Java 25** for both the Gradle daemon (`gradle/gradle-daemon-jvm.properties`: `toolchainVersion=25`) and default compilation toolchains. A shell `JAVA_HOME` pointing to a removed directory or older JDK breaks `./gradlew`.

**Fixes**:
- Ensure `org.gradle.toolchains.foojay-resolver-convention` is enabled in `settings.gradle.kts` so Gradle can auto-provision Java 25 toolchains.
- Point `JAVA_HOME` at an installed JDK 25 (or unset a broken `JAVA_HOME` and let Gradle resolve the daemon JVM from `gradle/gradle-daemon-jvm.properties`).
- When raising the daemon JVM version across repositories, run `./gradlew updateDaemonJvm --jvm-version=<n>` at the root and keep `gradle/gradle-daemon-jvm.properties` synchronized.

### JetBrains Runtime Unavailable for `runServer`

**Cause**: By default, `runServer` sets `hotSwap = true`, which requests a `JvmVendorSpec.JETBRAINS` Java 25 toolchain for DCEVM class redefinition.

**Fixes**:
- Run once with internet access and Foojay enabled so Gradle downloads the JetBrains Runtime toolchain automatically.
- Or disable hot-swap for environments without JetBrains Runtime:

  ```kotlin
  paper {
      server {
          hotSwap = false
      }
  }
  ```

---

## Gradle Offline Mode (`--offline`)

- **First build or after version bumps**: Run one build **without** `--offline` so Gradle downloads newly pinned artifacts (including Kotlin, Paper, Folia, or updated Xali libraries) into its cache.
- **Effect on `loader.json` generation**: Normally `RepositoryProbe` sends HTTP `HEAD` requests (cached for 30 minutes per Gradle daemon for HTTP `200` hits; never caching `404`/`410` or `maven-metadata.xml`) to include only the minimal set of repositories that actually host your `api(...)` libraries. Under `--offline`, `RepositoryProbe` skips all network calls and writes every declared repository whose content filter accepts each dependency. This is safe at runtime (a slightly longer repository list resolves the same artifacts), though release builds should run online to keep `loader.json` minimal.

---

## Standalone Module Cannot Find `xali-gradle` or `xali-catalog`

**Cause**: Outside the `xali` workspace, modules resolve `mc.xalitoria.*` plugins and `mc.xalitoria:xali-catalog` from `mavenLocal()` and `https://maven.xali.host/releases`. If you bumped the version locally before publishing it to `maven.xali.host`, standalone builds cannot find it yet.

**Fix**: Publish locally from the `xali-gradle` repository first:

```console
user $ cd xali-gradle
user $ ./gradlew publishToMavenLocal
```

---

## Jar Name & Project Coordinate Collisions

### `Jar tasks write the same file`

**Cause**: Two enabled `Jar` tasks in the same build resolved to the same output filename. The error message lists both task paths.

**Fix**: Disable the plain `jar` task when `shadowJar` is the primary artifact (`tasks.jar { enabled = false }`), give one of the tasks a distinct classifier, or move it to a separate subproject.

### Two Subprojects Collide as `net.xalitoria:api`

**Cause**: Gradle identifies projects by `group:name`. In a multi-module build, two submodules both named `api` with the same `group` shadow each other on classpaths.

**Fix**: Give every module a unique per-part `group` in its root `build.gradle.kts` matching its package convention:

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
