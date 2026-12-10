# Dev Servers and Publishing

`mc.xalitoria.minecraft` runs local Paper, Folia, and Velocity dev servers. `mc.xalitoria.conventions` configures Maven publishing to `maven.xali.host` with release overwrite protection.

---

## Dev Servers

Each active `paper { }` or `velocity { }` block registers four tasks in the `run` task group:

| Task | Action |
|---|---|
| `downloadServer` | Downloads the pinned Paper, Folia, or Velocity jar and verifies its SHA-256 checksum (skipped if present). Writes `eula.txt` (`eula=true`) for Paper/Folia when `acceptEula = true`. |
| `downloadServerPlugins` | Downloads every URL registered via `plugin(fileName, url)` into `<directory>/plugins/` if absent. |
| `installPlugin` | Copies the built jar (`shadowJar` if Shadow is applied, otherwise `jar`) into `<directory>/plugins/`, deletes older versions of the same plugin, and swaps the new jar in atomically via a temporary file. |
| `runServer` / `runProxy` | Runs the three tasks above, then starts Paper/Folia (`runServer`) or Velocity (`runProxy`) interactively with stdin attached. |

> [!NOTE]
> When a single project declares both `paper { }` and `velocity { }` (or uses Kotlin Multiplatform), the platform name is inserted into the task names: `installPaperPlugin`, `runPaperServer`, `installVelocityPlugin`, and `runVelocityProxy`.

### Running a Dev Server

Start a Paper/Folia server or Velocity proxy:

```console
user $ ./gradlew :paper:runServer
user $ ./gradlew :velocity:runProxy
```

Rebuild and install the plugin jar without restarting the server:

```console
user $ ./gradlew :paper:installPlugin
```

### `server { }` Configuration

All options have defaults; add a `server { }` block in **`build.gradle.kts`** only to override them:

```kotlin
import mc.xalitoria.gradle.Software

paper {
    server {
        directory = "run"                  // default: `<project>/run`
        software = Software.FOLIA          // Software.PAPER (default) or Software.FOLIA
        memory = "2G"                      // default: 2G (Paper/Folia), 512M (Velocity)
        javaVersion = 25                   // default: 25
        hotSwap = true                     // default: true for Paper/Folia; always ignored for Velocity
        debugPort = 5005                   // default: 5005
        acceptEula = true                  // default: true (writes eula.txt)
        arguments = listOf("--nogui")      // default: ["--nogui"] for Paper/Folia, [] for Velocity
        plugin("PlaceholderAPI.jar", "https://example.com/PlaceholderAPI.jar")
    }
}
```

### Pinned Server Builds

Verified builds are pinned by SHA-256 checksum in the `Software` enum:

| `Software` | Version | Build | Notes |
|---|---|---|---|
| `Software.PAPER` | `26.2` | `129` | Default for `paper { }`. |
| `Software.FOLIA` | `26.2` | `7` | Opt-in Folia dev server (`software = Software.FOLIA`). |
| `Software.VELOCITY` | `4.2.0` | `30` | Always used for `velocity { }`. |

To run another build, specify `version`, `build`, and `sha256` together (downloaded from `https://fill-data.papermc.io/v1/objects/<sha256>/<software>-<version>-<build>.jar`):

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

When `hotSwap = true` (default for Paper and Folia; disabled for Velocity), `runServer`:

1. Requests a **JetBrains Runtime** (`JvmVendorSpec.JETBRAINS`) Java `25` toolchain with DCEVM enhanced class redefinition.
2. Passes `-XX:+AllowEnhancedClassRedefinition` and `-Dcom.mojang.eula.agree=true`.
3. Opens a JDWP listener on `debugPort` (default `5005`) with `suspend=n`:
   `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005`

To attach IntelliJ IDEA:

1. Create a **Remote JVM Debug** configuration targeting `localhost` and port `5005`.
2. Start the server with `./gradlew runServer`.
3. Attach the debugger, edit classes, and run **Build → Recompile** (or **Reload Changed Classes**) to apply changes without restarting.

> [!TIP]
> Set `hotSwap = false` inside `server { }` on headless CI hosts or when JetBrains Runtime downloads are undesired.

---

## Maven Publishing

To publish a library with `mc.xalitoria.conventions`, apply Gradle's `maven-publish` plugin in **`build.gradle.kts`** and omit any `publishing { repositories { ... } }` block:

```kotlin
plugins {
    kotlin("jvm")
    id("mc.xalitoria.conventions")
    `maven-publish`
}
```

### Automatic Configuration

1. **Default publication**: when no custom publication exists, enables `java.withSourcesJar()` (`<artifact>-<version>-sources.jar`) and creates a `mavenJava` publication from the `java` component with no classifier on the main jar.
2. **Target repository (`xali`)**:
   - Versions ending in `-SNAPSHOT` publish to `https://maven.xali.host/snapshots`.
   - All other versions publish to `https://maven.xali.host/releases`.
3. **Credentials**: resolved from environment variables first, then Gradle properties:

| Role | Environment Variable | Gradle Property |
|---|---|---|
| Username | `MAVEN_USER` | `maven.user` |
| Password / Token | `MAVEN_TOKEN` | `maven.token` |

Publish an artifact:

```console
user $ export MAVEN_USER="your-user"
user $ export MAVEN_TOKEN="your-token"
user $ ./gradlew :color:publish
```

### Overwrite Protection (`checkNotPublished`)

`maven.xali.host/releases` allows overwriting existing versions, while Minecraft servers cache downloaded libraries indefinitely. Re-uploading under the same version leaves servers running mismatched bytecode.

For every non-`-SNAPSHOT` version, `mc.xalitoria.conventions` runs **`checkNotPublished`** before publishing to `xali`:

- Probes `<repo>/<group>/<name>/<version>/<name>-<version>.pom` with an uncached HTTP `HEAD` request.
- Continues only on HTTP `404`.
- Fails the build on HTTP `200` or any unexpected HTTP/network error.

To override the guard intentionally:

```console
user $ ./gradlew :color:publish -Pxali.overwrite=true
```

> [!WARNING]
> Use `-Pxali.overwrite=true` only when no servers have cached the previous upload. For normal changes, raise the version instead.

### `-SNAPSHOT` vs. Releases

| Aspect | `-SNAPSHOT` Version | Release Version |
|---|---|---|
| Target repository | `https://maven.xali.host/snapshots` | `https://maven.xali.host/releases` |
| `checkNotPublished` guard | Skipped (snapshots are mutable) | Enforced before upload |
| Consumer repository filter | Served by `xalitoria-snapshots` | Served by `xalitoria-releases` |

> [!NOTE]
> `xali-gradle` does not apply `mc.xalitoria.conventions` to itself, so its `publish` task has no `checkNotPublished` guard. Check the remote POM manually before publishing a new version of `xali-gradle` (see [Version Catalog](Version-Catalog#releasing-a-new-catalog-version)).
