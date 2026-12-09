# Dev Servers and Publishing

`xali-gradle` automates two day-to-day workflows: launching local Paper, Folia, or Velocity dev servers via `mc.xalitoria.minecraft`, and publishing libraries to `maven.xali.host` via `mc.xalitoria.conventions`.

---

## Dev Servers

Every active platform (`paper { }` or `velocity { }`) registers four tasks in the `run` task group:

| Task | Action |
|---|---|
| `downloadServer` | Downloads the pinned Paper, Folia, or Velocity jar into the server directory and verifies its SHA-256 checksum. Skipped if the file already exists. Writes `eula.txt` (`eula=true`) for Paper/Folia when `acceptEula = true`. |
| `downloadServerPlugins` | Downloads every URL registered via `plugin(fileName, url)` into `<directory>/plugins/` if not already present. |
| `installPlugin` | Copies the project's built jar (`shadowJar` if Shadow is applied, otherwise `jar`) into `<directory>/plugins/`, removes earlier versions of the same plugin, and moves the new jar into place atomically via a temporary file so a still-running server never reads a half-written zip. |
| `runServer` / `runProxy` | Runs `downloadServer`, `downloadServerPlugins`, and `installPlugin`, then starts the server (`runServer` for Paper/Folia) or proxy (`runProxy` for Velocity) interactively with stdin attached. |

> [!NOTE]
> If a single project declares multiple platforms (both `paper { }` and `velocity { }` in one project, or a multiplatform build), the platform name is inserted into each task name: `installPaperPlugin`, `runPaperServer`, `installVelocityPlugin`, `runVelocityProxy`.

### Running a Dev Server

```console
user $ ./gradlew :chat:paper:runServer
user $ ./gradlew :chat:velocity:runProxy
```

To rebuild and install the plugin jar into the dev server without restarting it (for example while using hot-swap):

```console
user $ ./gradlew :chat:paper:installPlugin
```

### `server { }` Configuration

All settings have defaults, so the `server { }` block is optional unless you need to override them:

```kotlin
import mc.xalitoria.gradle.Software

paper {
    server {
        directory = "run"                  // default: `<project>/run` (or `<root>/run/folia` in workspace)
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

`xali-gradle` pins tested server builds by SHA-256 checksum in the `Software` enum:

| `Software` | Version | Build | Notes |
|---|---|---|---|
| `Software.PAPER` | `26.2` | `129` | Default for `paper { }` in standalone builds. |
| `Software.FOLIA` | `26.2` | `7` | Default for workspace shared-server modules. |
| `Software.VELOCITY` | `4.2.0` | `30` | Always used for `velocity { }`. |

To run a different build, specify all three of `version`, `build`, and `sha256` together (downloaded from `https://fill-data.papermc.io/v1/objects/<sha256>/<software>-<version>-<build>.jar`):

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

### Shared Workspace Servers

In workspace mode (`xali.workspace=true`), `mc.xalitoria.conventions` automatically points the core plugin modules (`auctions`, `chat`, `crates`, `eco`, `friends`, `menu`, `playtime`, `redeem`, `refer`, `sploit`, `staff`, `tags`) at two shared directories:

- `<root>/run/folia` (`Software.FOLIA`) for Paper/Folia subprojects
- `<root>/run/velocity` (`Software.VELOCITY`) for Velocity subprojects

Every module installs its own jar into the same `plugins/` directory while preserving other installed plugins. Plugins that require a login to download can be placed in `plugins/` manually.

### JetBrains Runtime Hot-Swap & Remote Debugging

When `hotSwap = true` (enabled by default for Paper and Folia; never enabled for Velocity), `runServer`:

1. Requests a **JetBrains Runtime** (`JvmVendorSpec.JETBRAINS`) toolchain at `javaVersion` (`25`), which includes DCEVM enhanced class redefinition.
2. Passes `-XX:+AllowEnhancedClassRedefinition` and `-Dcom.mojang.eula.agree=true`.
3. Opens a JDWP debug listener on `debugPort` (default `5005`) with `suspend=n`:
   `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005`

To attach IntelliJ IDEA:

1. Create a **Remote JVM Debug** run configuration targeting `localhost` and port `5005`.
2. Start the server with `./gradlew runServer`.
3. Attach the debugger, edit your Kotlin/Java classes, and run **Build → Recompile** (or **Reload Changed Classes**) to apply changes live without restarting the server.

> [!TIP]
> If you do not want Gradle to download a JetBrains Runtime toolchain (for example on a headless CI host), set `hotSwap = false` inside `server { }`.

---

## Maven Publishing

Any library project that applies `mc.xalitoria.conventions` only needs to apply Gradle's built-in `maven-publish` plugin — do **not** declare a duplicate `publishing { repositories { ... } }` block:

```kotlin
plugins {
    kotlin("jvm")
    id("mc.xalitoria.conventions")
    `maven-publish`
}
```

### What `mc.xalitoria.conventions` Configures

1. **Default publication**: if the project has no custom publications, enables `java.withSourcesJar()` (producing `<artifact>-<version>-sources.jar`) and creates a `mavenJava` `MavenPublication` from the `java` component with no classifier on the main jar.
2. **Target repository (`xali`)**:
   - Versions ending in `-SNAPSHOT` publish to `https://maven.xali.host/snapshots`.
   - All other versions publish to `https://maven.xali.host/releases`.
3. **Credentials**: resolved from environment variables first, then Gradle properties:

| Role | Environment Variable | Gradle Property |
|---|---|---|
| Username | `MAVEN_USER` | `maven.user` |
| Password / Token | `MAVEN_TOKEN` | `maven.token` |

Publish to the remote repository:

```console
user $ export MAVEN_USER="your-user"
user $ export MAVEN_TOKEN="your-token"
user $ ./gradlew :util:color:publish
```

### Overwrite Protection (`checkNotPublished`)

`maven.xali.host/releases` permits overwriting existing versions, and production Minecraft servers cache downloaded libraries indefinitely. Re-uploading a release under the same version therefore leaves different servers running different bytecode.

For every non-`-SNAPSHOT` version, `mc.xalitoria.conventions` registers a **`checkNotPublished`** task and makes every `PublishToMavenRepository` task targeting `xali` depend on it:

- Probes the target POM URL (`<repo>/<group>/<name>/<version>/<name>-<version>.pom`) with an uncached HTTP `HEAD` request.
- Proceeds only on HTTP `404`.
- Fails the build on HTTP `200` (or any unexpected HTTP/network error).

To intentionally replace an existing release version, pass `-Pxali.overwrite=true`:

```console
user $ ./gradlew :util:color:publish -Pxali.overwrite=true
```

> [!WARNING]
> Only use `-Pxali.overwrite=true` when you know no production servers have cached the previous upload. For normal changes, bump the version instead.

### `-SNAPSHOT` vs. Releases

| Aspect | `-SNAPSHOT` Version | Release Version |
|---|---|---|
| Target repository | `https://maven.xali.host/snapshots` | `https://maven.xali.host/releases` |
| `checkNotPublished` guard | Skipped (snapshots are mutable) | Enforced before upload |
| Consumer repository filter | Served by `xalitoria-snapshots` | Served by `xalitoria-releases` |

> [!NOTE]
> `xali-gradle` itself does not apply `mc.xalitoria.conventions`, so its own `build.gradle.kts` defines `publishing` directly without `checkNotPublished`. Always check the remote POM manually before publishing a new version of `xali-gradle` (see [Version Catalog](Version-Catalog#releasing-a-new-catalog-version)).
