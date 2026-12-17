# Dev Servers and Publishing

`mc.xalitoria.minecraft` downloads and runs local Paper, Folia, and Velocity test servers. `mc.xalitoria.conventions` sets up Maven publishing to `maven.xali.host` with release overwrite protection, license packaging, and **POM metadata** (the XML file Maven uses to describe a library's name, license, and dependencies).

## Dev Servers

Each active `paper { }` or `velocity { }` block registers four tasks in Gradle's `run` group:

| Task | What It Does |
|---|---|
| `downloadServer` | Downloads the pinned Paper, Folia, or Velocity jar and checks its SHA-256 checksum (skipped if already present). Writes `eula.txt` (`eula=true`) when `acceptEula && !proxy` (Paper and Folia). |
| `downloadServerPlugins` | Downloads every jar listed via `plugin(fileName, url)` into `<directory>/plugins/` if missing. |
| `installPlugin` | Copies your built jar (`${bundle.key}Jar` on Kotlin Multiplatform; otherwise `shadowJar` if Shadow is applied, or `jar`) into `<directory>/plugins/`, deletes older versions of the same plugin, and swaps the new jar in safely via a temp file. |
| `runServer` / `runProxy` | Runs the three tasks above, then starts Paper/Folia (`runServer`) or Velocity (`runProxy`) interactively so you can type console commands. |

> [!NOTE]
> When one project declares more than one active platform target (for example both `paper { }` and `velocity { }`), Gradle adds the platform name to each task: `installPaperPlugin`, `runPaperServer`, `installVelocityPlugin`, and `runVelocityProxy`. A single-target Kotlin Multiplatform project keeps the plain task names.

### Running a Dev Server

Start a Paper/Folia server or Velocity proxy:

```bash
./gradlew :paper:runServer
./gradlew :velocity:runProxy
```

Rebuild and replace your plugin jar without restarting the server:

```bash
./gradlew :paper:installPlugin
```

### `server { }` Configuration

Every option already has a default. Only add a `server { }` block when you want to change something:

**File:** `build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.Software

paper {
    server {
        directory = "run"                  // default: `<project>/run`
        software = Software.FOLIA          // Software.PAPER (default) or Software.FOLIA
        memory = "2G"                      // default: 2G (Paper/Folia), 512M (Velocity)
        javaVersion = 25                   // default: 25
        hotSwap = true                     // default: true for Paper/Folia; ignored for Velocity
        debugPort = 5005                   // default: 5005
        acceptEula = true                  // default: true (writes eula.txt for Paper/Folia)
        arguments = listOf("--nogui")      // default: ["--nogui"] for Paper/Folia, [] for Velocity
        plugin("PlaceholderAPI.jar", "https://example.com/PlaceholderAPI.jar")
    }
}
```

### Pinned Server Builds

Verified builds are pinned by SHA-256 checksum inside the `Software` enum:

| `Software` | Version | Build | Notes |
|---|---|---|---|
| `Software.PAPER` | `26.2` | `129` | Default for `paper { }`. |
| `Software.FOLIA` | `26.2` | `7` | Opt-in Folia server (`software = Software.FOLIA`). |
| `Software.VELOCITY` | `4.2.0` | `30` | Default for `velocity { }` (stored in the mutable `software` property). |

> [!WARNING]
> **Match `apiVersion` with your dev server version!**
> The default `runServer` downloads Paper or Folia **26.2**. If your `paper { }` block sets `apiVersion = "26.3"`, Paper 26.2 will refuse to load your plugin. Either set `apiVersion = "26.2"` while testing against the default dev server, or override `version`, `build`, and `sha256` below to run a 26.3 build.

To test a different build, set `version`, `build`, and `sha256` together — all three are required so Gradle can verify the download (fetched from `https://fill-data.papermc.io/v1/objects/<sha256>/<software>-<version>-<build>.jar`):

**File:** `build.gradle.kts`
```kotlin
paper {
    server {
        software = Software.PAPER
        version = "26.2"
        build = 135
        sha256 = "0123456789abcdef..."
    }
}
```

### Hot-Swap and Remote Debugging

**Hot-swap** lets you edit code and reload classes inside a running test server without restarting Minecraft. When `hotSwap = true` (default for Paper and Folia; always off for Velocity), `runServer`:

1. Requests a **JetBrains Runtime** (`JvmVendorSpec.JETBRAINS`) Java `25` toolchain with **DCEVM** (Dynamic Code Evolution VM, which lets you change class methods and fields while the server keeps running).
2. Passes `-XX:+AllowEnhancedClassRedefinition`, plus `-Dcom.mojang.eula.agree=true` when `hotSwap && acceptEula`. (Note: `downloadServer` also writes `eula.txt` whenever `acceptEula && !proxy`, even if `hotSwap = false`.)
3. Opens a remote debug port on `debugPort` (default `5005`) with `suspend=n`:
   `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005`

To connect IntelliJ IDEA:

1. Create a **Remote JVM Debug** run configuration pointing at `localhost` and port `5005`.
2. Start the server with `./gradlew runServer`.
3. Attach the debugger, edit your code, and click **Build → Recompile** (or **Reload Changed Classes**) to apply edits live.

> [!TIP]
> Set `hotSwap = false` inside `server { }` on CI servers or whenever you do not want Gradle to download JetBrains Runtime.

## Maven Publishing

To publish a library with `mc.xalitoria.conventions`, apply Gradle's `maven-publish` plugin and leave out any `publishing { repositories { ... } }` block:

**File:** `build.gradle.kts`
```kotlin
plugins {
    kotlin("jvm")
    id("mc.xalitoria.conventions")
    `maven-publish`
}
```

### Automatic Configuration

1. **Default publication and sources jar**: if no custom publication exists, `mc.xalitoria.conventions` enables `java.withSourcesJar()` (`<artifact>-<version>-sources.jar`) and creates a `mavenJava` publication from the `java` component with no platform classifier on the main jar.
2. **License packaging and POM metadata**:
   - **Bundled license file**: if a `LICENSE` file exists in the subproject or module root, Gradle automatically copies it to `META-INF/LICENSE` inside `jar`, `shadowJar`, and `sourcesJar`.
   - **Automatic POM metadata**: published POM files detect **MPL-2.0** and **GPL-3.0-or-later** license headers automatically and add the `Xalitoria` (`https://xalitoria.com`) organization block.
   - **Legacy LGPL v3 support**: if a module still uses LGPL v3, Gradle also recognizes its header and copies a companion GPL v3 file (`COPYING`, `LICENSE.GPL`, or module-root `LICENSE`) to `META-INF/LICENSE.GPL` when present.
3. **Target repository (`xali`)**:
   - Versions ending in `-SNAPSHOT` publish to `https://maven.xali.host/snapshots`.
   - All other versions publish to `https://maven.xali.host/releases`.
4. **Credentials**: read from environment variables first, then Gradle properties:

| Role | Environment Variable | Gradle Property |
|---|---|---|
| Username | `MAVEN_USER` | `maven.user` |
| Password / Token | `MAVEN_TOKEN` | `maven.token` |

Publish an artifact:

```bash
export MAVEN_USER="your-user"
export MAVEN_TOKEN="your-token"
./gradlew :color:publish
```

### Overwrite Protection (`checkNotPublished`)

`maven.xali.host/releases` allows overwriting existing versions, while Minecraft servers cache downloaded libraries forever. Re-uploading under the same version leaves servers running mismatched jars.

Before uploading any non-`-SNAPSHOT` version to `xali`, `mc.xalitoria.conventions` runs **`checkNotPublished`**:

- Sends an uncached HTTP `HEAD` check (falling back to `GET` on HTTP `405` or `501`) for `${project.group}:${project.name}:${project.version}` at `<repo>/<group>/<name>/<version>/<name>-<version>.pom`.
- Lets the upload continue only on HTTP `404`.
- Stops the build on HTTP `200` or any unexpected network error.

To bypass the guard on purpose:

```bash
./gradlew :color:publish -Pxali.overwrite=true
```

> [!WARNING]
> Only use `-Pxali.overwrite=true` when no servers have downloaded the old upload yet. For normal updates, bump the version number instead.

### `-SNAPSHOT` vs. Releases

| Detail | `-SNAPSHOT` Version | Release Version |
|---|---|---|
| Target repository | `https://maven.xali.host/snapshots` | `https://maven.xali.host/releases` |
| `checkNotPublished` guard | Skipped (snapshots change often) | Enforced before upload |
| Consumer repository filter | Served by `xalitoria-snapshots` | Served by `xalitoria-releases` |

What the last row means for people using your library: projects using `mc.xalitoria.conventions` automatically fetch `-SNAPSHOT` versions from `maven.xali.host/snapshots` and stable versions from `maven.xali.host/releases`. If someone configures Gradle manually without `xali-gradle`, they must add the `/snapshots` repo URL to download `-SNAPSHOT` builds.

> [!NOTE]
> `xali-gradle` does not apply `mc.xalitoria.conventions` to itself, so its own `publish` task has no `checkNotPublished` check. Verify the remote POM manually before publishing a new version of `xali-gradle` (see [Version Catalog](Version-Catalog#releasing-a-new-catalog-version)).

## See Also

- [Installation](Installation) — prerequisites, `settings.gradle.kts`, and local publishing.
- [Plugin DSL](Plugin-DSL) — jar naming, source layout, and runtime loader configuration.
- [Version Catalog](Version-Catalog) — releasing new `xali-catalog` versions.
- [Troubleshooting](Troubleshooting) — JetBrains Runtime, `JAVA_HOME`, and `checkNotPublished` fixes.
