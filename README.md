# xali-gradle

**xali-gradle** is the shared build system for all Xalitoria repositories: two Gradle plugins and one shared version catalog.

- **`mc.xalitoria.minecraft`** describes Paper and Velocity plugins, writes their metadata files, generates startup library loaders, and creates local dev server tasks using a plain Kotlin DSL.
- **`mc.xalitoria.conventions`** applies the shared setup every module uses: repositories, Kotlin and Java settings, source folders, jar naming, workspace live libraries, and publishing (see [The conventions plugin](#the-conventions-plugin)).
- **The version catalog** (`libs.versions.toml`) pins every library and plugin version in one place. It is published as `mc.xalitoria:xali-catalog`, while the workspace reads the file directly.

Quick glossary of Gradle terms used below: a **descriptor** is the metadata file a server reads (`paper-plugin.yml` or `velocity-plugin.json`), a **shadow jar** is a jar that packs chosen dependencies inside it, a **classifier** is a suffix at the end of a jar filename (like `-paper` or `-sources`), and a **loader** is a tiny startup class that downloads runtime libraries for your plugin.

**AI assistance:** We use AI to help write code, tests, and docs. A human carefully reviews and tests everything before release.

> [!WARNING]
> **0.x.x build-tool versions can change:** `xali-gradle` is on a `0.x.x` version (`0.5.0`). DSL options, Gradle tasks, and version catalog entries can change between minor bumps with no backward-compatibility shims. Pin an exact version in standalone repos and check the release notes or commit log before updating.

## Contents

- [Installation](#installation): [Requirements](#requirements), [Building](#building)
- [Configuration](#configuration): [The conventions plugin](#the-conventions-plugin), [The blocks](#the-blocks), [Loading libraries](#loading-libraries)
- [Usage](#usage): [The dev server](#the-dev-server)
- [Troubleshooting](#troubleshooting)
- [Development](#development)
- [See also](#see-also)
- [External resources](#external-resources)
- [License](#license)

## Installation

### Requirements

Gradle 9 (via the repository wrapper) and Java 25. The plugin and the startup loaders it copies into plugins target Java 25, matching Paper 26.x and Velocity 4. It works with Kotlin JVM projects, optionally paired with the Shadow plugin.

### Building

`xali-gradle` is its own Gradle build. The workspace includes it through `pluginManagement { includeBuild("xali-gradle") }` in `settings.gradle.kts`, so it compiles automatically before any module builds. A standalone module repo reads it from `maven.xali.host` (or from your local `~/.m2` cache). Run inside `xali-gradle/` (or pass `-p xali-gradle` from the workspace root):

```console
user $ ./gradlew publishToMavenLocal
```

This installs both plugins (`mc.xalitoria.minecraft` and `mc.xalitoria.conventions`, plus their markers) and `mc.xalitoria:xali-catalog` into your local Maven repository (`~/.m2`, or the `localRepository` in `~/.m2/settings.xml`). Nothing is uploaded online.

In the workspace root, declare the plugins once without applying them:

**File** `build.gradle.kts`

```kotlin
plugins {
    id("mc.xalitoria.minecraft") apply false
    id("mc.xalitoria.conventions") apply false
}
```

Then apply them in each module's build script:

**File** `chat/build.gradle.kts`

```kotlin
plugins {
    kotlin("jvm")
    id("mc.xalitoria.conventions")
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow) apply false // applied in paper/ and velocity/ for the loader
}
```

## Configuration

### The conventions plugin

Apply `mc.xalitoria.conventions` right after Kotlin. It configures the module and all of its subprojects so the exact same build script works both inside the workspace and in a standalone checkout.

**File** `util/build.gradle.kts`

```kotlin
plugins {
    kotlin("jvm") // use kotlin("multiplatform") first for a KMP module
    id("mc.xalitoria.conventions")
}
```

Here is what `mc.xalitoria.conventions` configures for you:

- **Repositories:** Registers Maven Central, `maven.xali.host`, and `mavenLocal` (for Xali groups only). Modules import extra third-party helpers (`mavenPaperMC()`, `mavenHelpChat()`, etc.) only when needed — see [Repositories](#repositories).
- **Kotlin & Java:** Sets Java 25 by default (lower-target modules override their toolchain afterward) and turns on the workspace Kotlin 2.5 language features (collection literals, name-based destructuring, and context-sensitive resolution — see the [root README](../README.md#compiler-options)).
- **Source layout:** Maps sources to `kotlin/`, `java/`, `resources/`, `test/`, and `test-resources/` instead of `src/main/...`.
- **Jar naming & safety:** Names jars consistently (see [Jar names](#jar-names)), fails early if two tasks would overwrite the same jar file, and makes archives reproducible (fixed timestamps and file order) so the build cache hits across machines.
- **Aggregator tasks:** Wires `:chat:build`, `:chat:check`, and `:chat:test` to run across every child part (`allTests` for KMP parts; parts without the task are skipped).
- **Workspace live substitution & dev servers:** When `xali.workspace=true` is set in the root `gradle.properties`, swaps published Xali library and API coordinates for checked-out sibling projects during compile/test, points the 12 shared modules at `run/folia` and `run/velocity`, writes jars to `build/libs/<module>/`, and copies the newest jar of each part into `build/dist/` (via `Dist`). In standalone builds, jars stay in the repo's own `build/libs/`.
- **Publishing & metadata:** Configures `maven-publish` with POM (Maven package metadata) `<licenses>` and `<organization>` blocks, packs `META-INF/LICENSE` into jars, and checks that `kotlin.version` in `gradle.properties` matches `kotlin` in `libs.versions.toml`.

To reference another part of the same module cleanly in both workspace and standalone builds, use `sibling("common")` (from `mc.xalitoria.gradle`). Inside `chat:paper`, it resolves to `:chat:common` in the workspace and `:common` in a standalone `xali-chat` checkout.

#### Repositories

Gradle checks repositories in order and uses the first match. An unfiltered repository gets asked for every library, which slows down builds and risks dependency spoofing. `mc.xalitoria.conventions` registers only three baseline repositories:

- `mavenXalitoria()` — restricted to Xali groups.
- `mavenCentral()` — excludes Xali groups.
- `mavenLocal()` — restricted to Xali groups only (first in standalone builds; last as `xali-local-fallback` in the workspace so published releases win unless you are testing an unpublished local build).

Modules import only the extra filtered helpers they need from `mc.xalitoria.gradle.repo`: `mavenPaperMC()`, `mavenHelpChat()`, `mavenCodeMC()`, `mavenCodeMCPublic()`, `mavenJitpack()`, `githubNuVotifier()`, `mavenDmulloy2()`, `mavenBgSoftware()`, `mavenEssentialsX()`, `mavenNexo()`, `mavenOpenCollab()`, `mavenEngineHub()`, `mavenViaVersion()`, `mavenDiscordSrv()` (local `~/.m2` for `com.discordsrv`), `mavenSonatype()`, and `mavenSpigotMC()`, plus the authenticated publishing/private-repo helpers `reposilite(project, url)` and `github(project, owner, repo)`. Any other Maven repo can be added directly with its own `content` filter:

```kotlin
import mc.xalitoria.gradle.repo.mavenHelpChat
import mc.xalitoria.gradle.repo.mavenPaperMC

repositories {
    mavenPaperMC()
    mavenHelpChat()
    maven("https://repo.example.com/releases") { content { includeGroup("com.example") } }
}
```

Never declare a dependency with `+` — dynamic versions change without a commit and break Gradle's configuration cache. Pin exact versions in the catalog. See [wiki/Plugin-DSL.md](wiki/Plugin-DSL.md) for complete examples.

#### Publishing

Any module that applies `` `maven-publish` `` automatically publishes its main jar and sources jar (for example, `xali-util-common-0.13.0-sources.jar`) as `mavenJava` to `https://maven.xali.host/releases` (or `/snapshots` for `-SNAPSHOT` versions). Credentials come from `MAVEN_USER` and `MAVEN_TOKEN` (or Gradle properties `maven.user` and `maven.token`).

Because servers cache downloaded jars under `libraries/`, `checkNotPublished` runs automatically before every upload on consumer modules and fails if that version's POM already exists on `maven.xali.host/releases`. Note that `xali-gradle`'s own `publish` task is the one exception and does not run `checkNotPublished`, so verify manually before publishing `xali-gradle`. Passing `-Pxali.overwrite=true` bypasses the check, but treat it strictly as a manual emergency escape hatch — never overwrite published releases casually.

#### Jar names

Every jar follows `xali-<module>[-<part>]-<version>[-<classifier>].jar`. Platform jars get a classifier (`-paper`, `-velocity`), while libraries and API jars keep an empty classifier so Maven consumers find them cleanly:

| Project | `jar` or `shadowJar` |
|---|---|
| A library part (`util:common`) | `xali-util-common-0.13.0.jar` |
| A plugin platform (`chat:paper`) | `xali-chat-1.9.1-paper.jar` |
| Any other part (`chat:api`, `chat:common`) | `xali-chat-api-1.9.1.jar` |

Extra jars get their own classifier (`-sources` for `sourcesJar`). Published parts (such as `chat:api` -> `net.xalitoria.chat:api:<version>`) have no classifier on their main jar. The build fails before writing any files if two tasks would emit the same filename.

### The blocks

`paper { }` and `velocity { }` describe your plugin. A platform turns on as soon as its block sets `main`:

- **Single project:** Putting a block in a plain project makes that project the plugin (both blocks together build one combined jar).
- **Submodules by platform:** In a multi-part plugin (`chat/paper`, `chat/velocity`), put the blocks in the parent `chat/build.gradle.kts` and each matching submodule inherits its block (a block inside the submodule itself wins).
- **Kotlin Multiplatform:** Supports `jvm("paper")` and `jvm("velocity")` targets, though current Xali plugins use plain submodules (`common`, `paper`, `velocity`) instead to avoid Kotlin's duplicate-JVM-target warning.

**File** `build.gradle.kts` (example)

```kotlin
import mc.xalitoria.gradle.Load
import mc.xalitoria.gradle.RelativeLoad

paper {
    name = "XaliVote"                       // default: project name (module name for a submodule)
    main = "mc.xalitoria.vote.paper.XaliVote"
    version = "0.7.4"                       // default: project version
    description = "Vote tracking and rewards" // default: project description
    apiVersion = "1.21"                     // vote uses "1.21"; plugins targeting Paper 26.x APIs use "26.1" or "26.2"
    author = "Xalitoria"                    // extra authors: authors += "audizian"
    website = "https://github.com/Xalitoria/xali-vote"
    prefix = "XaliVote"
    load = Load.POSTWORLD                   // STARTUP | POSTWORLD
    foliaSupported = true
    // Optional extras: contributors += "Name"; provides += "Alias"; bootstrapper = "com.example.Boot"; hasOpenClassloader = false
    serverDependencies {                    // also supports bootstrapDependencies { }
        register("Votifier") { load = RelativeLoad.BEFORE; required = true; joinClasspath = true }
    }
}

velocity {
    name = "XaliVote"
    id = "xalivote"                         // default: lowercased name
    main = "mc.xalitoria.vote.velocity.XaliVote"
    url = "https://github.com/Xalitoria/xali-vote"
    author = "Xalitoria"
    authors += "audizian"
    dependencies { register("nuvotifier") { required = true } }
}
```

Tasks `generatePaperPluginDescription` and `generateVelocityPluginDescription` write `paper-plugin.yml` and `velocity-plugin.json` into the jar resources automatically.

`RelativeLoad.BEFORE` loads the dependency before your plugin, `AFTER` loads it after, and `OMIT` (default) leaves load order unspecified. Dependencies default to `required = true` and `joinClasspath = true`.

Both blocks also support:

| Setting | What it does |
|---|---|
| `relocateSources` | Reads sources from `kotlin/`, `java/`, `resources/`, `test/`, and `test-resources/` beside the build script. **Off by default** unless `mc.xalitoria.conventions` or your block enables it. |
| `loader { }` | Configures runtime library loading (see below). |
| `server { }` | Configures local dev server tasks (see [The dev server](#the-dev-server)). |

### Loading libraries

External libraries declared with **`api(...)`** are downloaded by the server or proxy when the plugin loads, keeping them out of the shaded jar. Code declared with **`implementation(...)`** (including `project(...)` dependencies) is shaded into the jar as usual.

```kotlin
dependencies {
    api(libs.kaml)                     // downloaded at server startup
    implementation(project(":common")) // bundled inside the shadow jar
}
```

When the **Shadow plugin** is applied and at least one external library uses `api(...)`, `mc.xalitoria.minecraft` adds two things to the jar:

- `loader.json` listing repositories, coordinates, and (for Velocity) SHA-256 checksums.
- A **loader class** wired into `paper-plugin.yml` (`loader:`) or `velocity-plugin.json` (`main:`).

Libraries provided by the server itself (such as Adventure, Gson, SLF4J, Guice, and JetBrains annotations) are excluded automatically. Without Shadow or `api(...)` libraries, nothing extra is generated.

#### `loader.json`

**File** `loader.json`

```json
{
  "main": "mc.xalitoria.vote.velocity.XaliVote",
  "repositories": { "MavenRepo": "https://maven-central.storage-download.googleapis.com/maven2/" },
  "dependencies": [ "com.charleskorn.kaml:kaml-jvm:0.104.0" ],
  "libraries": [ { "coordinates": "com.charleskorn.kaml:kaml-jvm:0.104.0", "sha256": "..." } ]
}
```

- `repositories`: HTTP(S) Maven repos whose repository content filter matches at least one `api(...)` library, in declaration order. Compile-only plugin repos stay out automatically, and Maven Central swaps to Google's mirror unless `loader { centralProxy = false }`.
- `dependencies`: Direct `api(...)` coordinates for Paper's built-in resolver.
- `libraries`: Full resolved dependency list with SHA-256 checksums (filled for Velocity only, since Velocity has no built-in Maven resolver).
- `main`: The real Velocity plugin class that the loader creates after downloading libraries.

#### The loader class

By default, the loader sits in the same package as your `main` class with `Loader` appended (for example, `mc.xalitoria.vote.velocity.XaliVoteLoader`). Instead of generating source code, ASM (a Java bytecode editor) rewrites a precompiled Java class from `xali-gradle/java/` into your plugin's package, so your jar has zero runtime dependency on `xali-gradle`.

```kotlin
paper {
    loader {
        enabled = true              // false disables loader generation
        name = "Boot"               // default: <Main>Loader
        packageName = "demo.boot"   // default: main class package
        className = "demo.MyLoader" // Paper only: point at your own loader class
        centralProxy = true
        exclude += "com.example"    // skip: group or group:name, optional trailing *
    }
}
```

- **Paper:** The loader implements `PluginLoader`, reads `loader.json`, and registers `dependencies`. Your main plugin class stays unchanged.
- **Velocity:** Velocity loads the generated loader class first. On `ProxyInitializeEvent`, the loader downloads and SHA-256-verifies each jar in `libraries`, adds them with `PluginManager.addToClasspath`, and instantiates your real plugin class (which can therefore safely use Kotlin stdlib):

  ```kotlin
  class XaliVote(
      server: ProxyServer,
      logger: Logger,
      dataDirectory: Path, // optional trailing parameter
      plugin: Any,         // the loader instance; register listeners with this (optional)
  ) : Runnable, AutoCloseable { // run() after init, close() on shutdown (both optional)
      override fun run() { server.eventManager.register(plugin, this) }
      override fun close() {}
  }
  ```

Both loaders target Java 25, matching Paper 26.x and Velocity 4.

## Usage

### The dev server

Each configured platform gets ready-to-run dev server tasks that copy your plugin jar (`shadowJar` if Shadow is applied, otherwise `jar`) into `plugins/` and launch the server:

| Task | What it does |
|---|---|
| `downloadServer` | Downloads the pinned server jar (verified by SHA-256) if not already present. |
| `downloadServerPlugins` | Downloads extra plugin jars declared in `server { }` into `plugins/`. |
| `installPlugin` | Atomically copies your jar into `plugins/` (writes temp file, then moves) and removes older versions of the same plugin. |
| `runServer` / `runProxy` | Runs the setup tasks above and starts Paper/Folia (`runServer`) or Velocity (`runProxy`). |

Projects with both platforms in one build prefix task names with the platform (`installPaperPlugin`, `runVelocityProxy`).

**File** `build.gradle.kts`

```kotlin
import mc.xalitoria.gradle.Software

paper {
    server {
        directory = "run"                             // default: `run` inside the plugin subproject
        software = Software.FOLIA                     // PAPER (default) or FOLIA; Velocity is always VELOCITY
        memory = "2G"                                 // default 2G (512M for Velocity)
        hotSwap = true                                // JetBrains Runtime + debug port (never for Velocity)
        debugPort = 5005
        javaVersion = 25
        arguments = listOf("--nogui")
        acceptEula = true                             // writes eula.txt
        plugin("PlaceholderAPI.jar", "https://...")   // downloaded by downloadServerPlugins
    }
}
```

(Gradle `.gradle.kts` scripts use `listOf(...)` because Kotlin collection literals `[...]` apply to `.kt` source files.)

Server jars are pinned by SHA-256 in the `Software` enum. To test a different build, set `version`, `build`, and `sha256` together. Plugins pointing at the same `directory` share one server folder. Copy paid or login-gated plugins into `plugins/` manually.

> [!NOTE]
> In the workspace, `mc.xalitoria.conventions` (`SHARED_SERVER_MODULES` in `Conventions.kt`) points 12 modules — `anticheat`, `auctions`, `chat`, `crates`, `eco`, `friends`, `menu`, `playtime`, `redeem`, `refer`, `staff`, and `tags` — at the shared `run/folia` and `run/velocity` folders (see the [root README](../README.md#dev-servers)).

## Troubleshooting

### `kotlin.version is ... in gradle.properties but the catalog's kotlin is ...`

`settings.gradle.kts` reads `kotlin.version` from `gradle.properties` because it runs before the version catalog loads. Keep `gradle.properties` and `xali-gradle/libs.versions.toml` on the exact same Kotlin version.

### `Jar tasks write the same file`

Two jar tasks in one build produced the same filename. The error lists both tasks — give one a classifier or place it in a different submodule (see [Jar names](#jar-names)).

### A standalone module cannot find the plugin or catalog

Standalone checkouts read `mc.xalitoria.*` from `maven.xali.host` once published, or from `~/.m2` while developing locally. Run `./gradlew publishToMavenLocal` inside `xali-gradle` first.

### `Could not find ...` for a third-party library

Every repository helper filters by Maven group (see [Repositories](#repositories)). Import the matching helper from `mc.xalitoria.gradle.repo`, or add a custom `maven(...)` block with a `content` filter.

### Velocity fails with `"Can't create plugin"`

Velocity requires either an `@Inject` constructor (Velocity's constructor injection) or a generated loader. A module with no `api(...)` libraries gets no loader. Add at least one `api(...)` library (such as the Kotlin stdlib) with the Shadow plugin applied.

### A library is missing at runtime

External libraries declared with `implementation(...)` are not downloaded unless shaded, and `project(...)` dependencies in `api(...)` are never treated as downloadable libraries. Use `api(...)` for external runtime libraries and `implementation(...)` for internal project code.

### Two projects collide as `net.xalitoria:api`

Gradle tracks projects by `group:name`. Two submodules named `api` must have distinct groups (for example, `net.xalitoria.chat` vs `net.xalitoria.menu`), set in each module's `subprojects { group = ... }` block.

## Development

Kotlin plugin sources live in `kotlin/mc/xalitoria/gradle/`, precompiled Java loaders live in `java/mc/xalitoria/gradle/loader/`, and unit tests live in `test/`. Run tests from the workspace root with `./gradlew -p xali-gradle test` (or `./gradlew test` inside `xali-gradle/`). To verify descriptors and loaders end-to-end, build a real plugin (`./gradlew :chat:paper:shadowJar`), inspect `paper-plugin.yml` and `loader.json`, and boot a dev server (`runServer`).

The unit test suite covers the pure build rules without launching a server:

| Test | What it verifies |
|---|---|
| `RepositoriesTest` | How `Serves` content filters choose which repositories appear in `loader.json` (Xali releases/snapshots, Central exclusions, custom repos, and group/regex filters). |
| `DistTest` | Workspace `build/dist/` syncing and replacement of older jar versions. |
| `LicenseTest` | Automatic `LICENSE` discovery and POM license metadata generation. |

Each file in `xali-gradle` owns one slice of the build system:

| File | Role |
|---|---|
| `libs.versions.toml` | Shared version catalog for every library and plugin (published as `mc.xalitoria:xali-catalog`). |
| `kotlin/mc/xalitoria/gradle/Conventions.kt` | `mc.xalitoria.conventions` plugin, baseline repos, jar naming, live workspace substitution, shared dev servers, and `sibling()`. |
| `kotlin/mc/xalitoria/gradle/Repositories.kt` | Content-filtered repository helpers (`mavenXalitoria()`, `mavenPaperMC()`, `mavenHelpChat()`, etc.) and `Serves` metadata. |
| `kotlin/mc/xalitoria/gradle/Dist.kt` | Copies newest built jars into workspace `build/dist/` and removes older versions. |
| `kotlin/mc/xalitoria/gradle/License.kt` | Finds each module's `LICENSE` file and maps SPDX headers to POM license blocks. |
| `kotlin/mc/xalitoria/gradle/MinecraftPlugin.kt` | `mc.xalitoria.minecraft` plugin entrypoint that registers DSL blocks and tasks. |
| `kotlin/mc/xalitoria/gradle/Extensions.kt` | Kotlin DSL (`paper { }`, `velocity { }`, dependencies, and loader options). |
| `kotlin/mc/xalitoria/gradle/Bundles.kt` | Detects plugin layout (single JVM project, platform submodules, or KMP) and locates sources and `api` dependencies. |
| `kotlin/mc/xalitoria/gradle/Descriptors.kt` | Generates `paper-plugin.yml` and `velocity-plugin.json`. |
| `kotlin/mc/xalitoria/gradle/Libraries.kt` | Resolves `api(...)` libraries, filters `loader.json` repos by `Serves`, computes checksums, and applies exclusions. |
| `kotlin/mc/xalitoria/gradle/Tasks.kt` | Writes generated files into jars, rewrites loader bytecode via ASM, and implements `checkNotPublished`. |
| `kotlin/mc/xalitoria/gradle/Server.kt` | Dev server tasks and SHA-256-pinned `Software` builds. |
| `java/mc/xalitoria/gradle/loader/` | Precompiled `PaperLoader.java` and `VelocityLoader.java`. |

Run inside `xali-gradle/` (or pass `-p xali-gradle` from the workspace root):

```console
user $ ./gradlew build
user $ ./gradlew publishToMavenLocal
```

Because the workspace includes `xali-gradle` via `includeBuild`, edits take effect on the very next Gradle command.

**Releasing a version**

1. Bump `version` in `xali-gradle/build.gradle.kts` (currently `0.5.0`), the `minecraft` plugin entry in `libs.versions.toml`, and `template/settings.gradle.kts` (then run `scripts/xali sync` so every standalone repo's `settings.gradle.kts` matches):

   **File** `settings.gradle.kts` (standalone repo excerpt)

   ```kotlin
   pluginManagement {
       resolutionStrategy {
           eachPlugin {
               if (requested.id.id.startsWith("mc.xalitoria.")) useVersion("0.5.0")
           }
       }
   }

   dependencyResolutionManagement {
       versionCatalogs {
           create("libs") {
               from("mc.xalitoria:xali-catalog:0.5.0")
           }
       }
   }
   ```

2. Inside `xali-gradle/` (or with `-p xali-gradle`), run `./gradlew publishToMavenLocal` to test locally. When ready to release, first verify the version does not already exist (`xali-gradle`'s own `publish` task does not run `checkNotPublished`):

   ```console
   user $ curl -I https://maven.xali.host/releases/mc/xalitoria/xali-catalog/<version>/xali-catalog-<version>.pom
   ```

   Then upload with `./gradlew publish` inside `xali-gradle/` (credentials from `MAVEN_USER`/`MAVEN_TOKEN` or `maven.user`/`maven.token`).
3. Only raise Xali library pins (`xali-util-*`, `xali-*-api`) in `libs.versions.toml` after those artifacts are already published on `maven.xali.host` (see the [root README](../README.md#releasing)).

**Changing the Kotlin or Paper version**

Update `kotlin` in `libs.versions.toml` and `kotlin.version` in `template/gradle.properties` (plus `scripts/xali sync`) together — the build fails if they differ. Always pin `minecraft` to an exact stable Paper API build (`26.x.build.<N>-stable`, never `+`), because pre-releases can pull a mismatched Adventure version that fails at runtime. Folia has its own pinned `folia` entry. Run one build without `--offline` after bumping versions.

## See also

- [Root README](../README.md) — workspace overview, source layout, and dev servers
- [Wiki Home](wiki/Home.md) — full `xali-gradle` guide
  - [Installation](wiki/Installation.md) — workspace vs standalone setup
  - [Plugin DSL](wiki/Plugin-DSL.md) — `paper { }`, `velocity { }`, repositories, and loaders
  - [Version Catalog](wiki/Version-Catalog.md) — shared dependency pins and rules
  - [Dev Servers and Publishing](wiki/Dev-Servers-and-Publishing.md) — local servers, hot swap, and Maven publishing
  - [Troubleshooting](wiki/Troubleshooting.md) — common Gradle fixes

## External resources

- [Gradle: Writing custom plugins](https://docs.gradle.org/current/userguide/custom_plugins.html)
- [Paper plugins](https://docs.papermc.io/paper/dev/getting-started/paper-plugins/) — the `paper-plugin.yml` descriptor format
- [Velocity plugins](https://docs.papermc.io/velocity/dev/creating-your-first-plugin) — the `velocity-plugin.json` descriptor format

## License

Copyright (C) 2026 Xalitoria. Licensed under the **Mozilla Public License Version 2.0** (`MPL-2.0`), see [`LICENSE`](LICENSE).
