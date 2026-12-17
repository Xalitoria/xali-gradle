# Plugin DSL

`xali-gradle` gives you two Gradle plugins:

1. **`mc.xalitoria.conventions`** — sets up flat source folders, Java 25 and Kotlin compiler flags, filtered Maven repositories, clean jar names, and Maven publishing.
2. **`mc.xalitoria.minecraft`** — adds `paper { }` and `velocity { }` blocks for plugin descriptors, runtime library loaders, and local test servers.

## `mc.xalitoria.conventions`

Apply `mc.xalitoria.conventions` right after `kotlin("jvm")` (or `kotlin("multiplatform")`). It automatically configures the current project and every child subproject under it.

### Source Layout

For Kotlin JVM projects, `mc.xalitoria.conventions` adds flat folders right inside each module alongside Gradle's default `src/main/...` tree (using additive `srcDirs(...)`, not replacing it):

| Purpose | Folder |
|---|---|
| Kotlin main sources | `kotlin/` |
| Java main sources | `java/` |
| Main resources | `resources/` |
| Kotlin test sources | `test/` |
| Test resources | `test-resources/` |

Only `main` gets a `java/` folder (there is no `test-java/`). It also adds `testImplementation("org.jetbrains.kotlin:kotlin-test")`, sets UTF-8 encoding on `JavaCompile`, sets `DuplicatesStrategy.INCLUDE` on `processResources`, and turns on **reproducible archives** (`isPreserveFileTimestamps = false`, `isReproducibleFileOrder = true`) so the exact same source code produces identical jar bytes on every machine.

> [!NOTE]
> If you apply `org.jetbrains.kotlin.multiplatform` before `mc.xalitoria.conventions`, your multiplatform targets and source sets stay untouched.

### Compiler Options and Toolchains

Java and Kotlin toolchains default to **Java 25** (`JvmTarget.JVM_25`), and `kotlin.coreLibrariesVersion` matches `kotlin` in `libs.versions.toml`.

If a shared library needs to support an older Java version — such as Java 17 for `common`, Java 11 for most `util` libraries (with Java 8 for `util-color` and Java 17 for `database`/`redis`/`velocity`) — override the toolchain after applying the plugin:

**File:** `build.gradle.kts`
```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    toolchain { languageVersion = JavaLanguageVersion.of(17) }
}
kotlin {
    jvmToolchain(17)
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}
```

Every Kotlin JVM project automatically enables these compiler flags:

| Flag | What It Does |
|---|---|
| `-Xcollection-literals` | Lets you write list literals like `[a, b]` and `[]` when the expected type is known. |
| `-Xname-based-destructuring=complete` | Splits destructuring clearly: `val [a, b] = pair` by position, `val (x, y) = point` by property name. |
| `-Xcontext-sensitive-resolution` | Lets you leave off the class name on enum entries and sealed subtypes when the expected type is known. |
| `-opt-in=kotlin.time.ExperimentalTime` | Opts into `kotlin.time` experimental APIs. |
| `-opt-in=kotlin.uuid.ExperimentalUuidApi` | Opts into `kotlin.uuid.Uuid`. |
| `-opt-in=kotlin.concurrent.atomics.ExperimentalAtomicApi` | Opts into Kotlin atomic APIs. |
| `-opt-in=kotlinx.serialization.ExperimentalSerializationApi` | Added automatically when `kotlin("plugin.serialization")` or a `kotlinx-serialization*` dependency is used. |
| `-opt-in=kotlinx.serialization.InternalSerializationApi` | Added automatically under the same serialization condition. |

Here is what those three Kotlin 2.5 syntax previews look like in action:

```kotlin
enum class Mode { FAST, SAFE }

val tags: List<String> = ["vip", "mvp"]      // -Xcollection-literals
val [first, second] = "Steve" to 100         // -Xname-based-destructuring=complete
val mode: Mode = SAFE                        // -Xcontext-sensitive-resolution
```

### Content-Filtered Repositories

Gradle checks Maven repositories in the order you list them and stops at the first match. A **content filter** tells Gradle exactly which group IDs live on each server, avoiding slow 404 lookups and preventing one server from hijacking another server's packages.

`mc.xalitoria.conventions` adds only the three base repositories every Xali project needs:

| Order | Repository | URL | Serves / Filter |
|---|---|---|---|
| 1 | `mavenLocal` | Local `~/.m2` (standalone builds) | `com.xalitoria`, `net.xalitoria`, `mc.xalitoria` |
| 2 | `xalitoria-releases` / `xalitoria-snapshots` | `https://maven.xali.host/{releases,snapshots}` | `com.xalitoria.*`, `net.xalitoria.*`, `mc.xalitoria.*` (releases vs. snapshots only) |
| 3 | `mavenCentral` | Maven Central | Everything except Xali groups |

In each project's `build.gradle.kts`, import only the extra platform or plugin repositories you need from `mc.xalitoria.gradle.repo`:

| Helper | URL | Serves / Filter |
|---|---|---|
| `mavenPaperMC()` | `https://repo.papermc.io/repository/maven-{releases,public}` | `io.papermc`, `dev.folia`, `com.velocitypowered`, `com.mojang`, `net.md-5`, `org.spigotmc`, `com.destroystokyo` |
| `mavenHelpChat()` | `https://repo.extendedclip.com/{snapshots,releases}` | `me.clip` (snapshots vs. releases only) |
| `mavenCodeMC()` | `https://repo.codemc.io/repository/creatorfromhell/` | `net.milkbowl.vault` |
| `mavenCodeMCPublic()` | `https://repo.codemc.io/repository/maven-public/` | `de.tr7zw`, `net.skinsrestorer`, `com.github.retrooper`, `me.filoghost.holographicdisplays` |
| `mavenJitpack()` | `https://jitpack.io` | Regex `com\.github\.(?!NuVotifier\b).*` |
| `githubNuVotifier()` | `https://github.com/NuVotifier/NuVotifier/releases/download` (Ivy) | `com.github.NuVotifier.NuVotifier` (`v[revision]/nuvotifier-[revision].jar`) |
| `mavenDmulloy2()` | `https://repo.dmulloy2.net/repository/public/` | `net.dmulloy2`, `com.comphenix.protocol` |
| `mavenBgSoftware()` | `https://repo.bg-software.com/repository/api/` | `com.bgsoftware` |
| `mavenEssentialsX()` | `https://repo.essentialsx.net/releases` | `net.essentialsx` (releases only) |
| `mavenNexo()` | `https://repo.nexomc.com/releases` | `com.nexomc`, `team.unnamed` (releases only) |
| `mavenOpenCollab()` | `https://repo.opencollab.dev/main/` | `org.geysermc`, `org.cloudburstmc` |
| `mavenEngineHub()` | `https://maven.enginehub.org/repo/` | `com.sk89q`, `org.enginehub` |
| `mavenViaVersion()` | `https://repo.viaversion.com/` | `com.viaversion` |
| `mavenDiscordSrv()` | Local `~/.m2` | `com.discordsrv` |
| `mavenSonatype()` | `https://oss.sonatype.org/content/repositories/snapshots` | Snapshots only |
| `mavenSpigotMC()` | `https://hub.spigotmc.org/nexus/content/repositories/snapshots/` | `org.spigotmc`, `net.md-5` (snapshots only) |
| `reposilite(project, url)` | Custom Reposilite / Maven URL | Authenticated via `MAVEN_USER`/`MAVEN_TOKEN` (or `maven.user`/`maven.token`) |
| `github(project, owner, repo)` | `https://maven.pkg.github.com/<owner>/<repo>` | Authenticated via `GITHUB_USER`/`GITHUB_TOKEN` (or `github.user`/`github.token`) |

Import the helpers you need and add a `content` filter on any custom repository:

**File:** `build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.repo.mavenHelpChat
import mc.xalitoria.gradle.repo.mavenNexo
import mc.xalitoria.gradle.repo.mavenPaperMC

repositories {
    mavenPaperMC()
    mavenHelpChat()
    mavenNexo()
    maven("https://repo.example.com/releases") {
        content { includeGroupAndSubgroups("com.example") }
    }
}
```

### Jar Naming and Shadow

Jars follow the pattern `xali-<module>[-<part>]-<version>[-<classifier>].jar` (a **classifier** is an optional trailing tag such as `-paper` or `-sources` that tells variants apart):

| Project Type | Example Gradle Project Name | Output Jar (`jar` or `shadowJar`) |
|---|---|---|
| Single-project module | `example` | `xali-example-0.1.0.jar` |
| Platform plugin subproject | `:paper` (in `chat`) | `xali-chat-1.9.1-paper.jar` |
| Non-platform or published subproject | `:api`, `:common`, `:paper` (published) | `xali-chat-api-1.9.1.jar`, `xali-util-paper-0.13.0.jar` |
| Secondary jar task | `sourcesJar` | `xali-chat-api-1.9.1-sources.jar` |

`mc.xalitoria.conventions` always prepends `xali-` to the project name, so leave `xali-` out of `rootProject.name` (naming a project `xali-example` would produce `xali-xali-example-0.1.0.jar`). Rules enforced by `mc.xalitoria.conventions`:

- **Published libraries drop the platform classifier**: a `paper` or `velocity` project that applies `maven-publish` produces a normal Maven jar with no `-paper` or `-velocity` suffix.
- **Container projects skip empty jars**: parent projects with child subprojects disable their own `Jar` tasks and wire `build`, `check`, and `test` across their children (mapping `test` to `allTests` for Kotlin Multiplatform children). They also auto-register `publishToMavenLocal` to run across all publishable children.
- **Collision guard**: if two enabled `Jar` tasks point at the same output file, Gradle fails early with `Jar tasks write the same file`.

## `mc.xalitoria.minecraft`

`mc.xalitoria.minecraft` adds the `paper { }` and `velocity { }` blocks. A platform turns on as soon as you set its `main` class.

### Project Layouts

- **Single JVM project**: add `paper { }`, `velocity { }`, or both in one `build.gradle.kts` to build one jar.
- **Multi-project module**: put `paper { }` and `velocity { }` in the root `build.gradle.kts` alongside `paper/` and `velocity/` subprojects. Each subproject inherits its matching block unless you override it locally.
- **Kotlin Multiplatform**: declare `jvm("paper")` and `jvm("velocity")` targets; each target gets its own descriptor, loader, and jar.

### `paper { }` Reference

Generates `paper-plugin.yml` via `generatePaperPluginDescription`.

| Property | Type | Default | What It Sets |
|---|---|---|---|
| `main` | `String?` | `null` | **Required to activate Paper.** Full class name of your plugin's main class. |
| `name` | `String?` | Project name (or parent module name) | Plugin name. |
| `version` | `String?` | `project.version` | Plugin version string. |
| `description` | `String?` | `project.description` | Short description. |
| `apiVersion` | `String?` | `null` | Target Paper API version (for example `"26.3"` or `"1.21"`). |
| `author` / `authors` | `String?` / `MutableList<String>` | `[]` | Single author shortcut (setting `author` appends to `authors` instead of replacing it) or list of authors. |
| `contributors` | `MutableList<String>` | `[]` | Extra contributors. |
| `website` | `String?` | `null` | Plugin homepage or repo URL. |
| `prefix` | `String?` | `null` | Custom console logger prefix. |
| `load` | `Load?` | `null` | Load phase: `Load.STARTUP` or `Load.POSTWORLD`. |
| `foliaSupported` | `Boolean?` | `null` | Writes `folia-supported: true/false`. |
| `hasOpenClassloader` | `Boolean?` | `null` | Writes `has-open-classloader`. |
| `bootstrapper` | `String?` | `null` | Full `PluginBootstrap` class name. |
| `provides` | `MutableList<String>` | `[]` | Virtual plugin names this plugin provides. |
| `serverDependencies { }` | `Dependencies` | empty | Server-phase plugin dependencies (`dependencies.server` in `paper-plugin.yml`). |
| `bootstrapDependencies { }` | `Dependencies` | empty | Bootstrap-phase plugin dependencies (`dependencies.bootstrap`). |
| `relocateSources` | `Boolean` | `false` | Adds `kotlin/`, `java/`, `resources/`, `test/`, `test-resources/` next to the build script (already done by `mc.xalitoria.conventions`). |
| `loader { }` | `LoaderOptions` | enabled | Configures runtime library loading (see [Runtime Library Loading](Plugin-DSL#runtime-library-loading)). |
| `server { }` | `ServerOptions` | Paper | Configures local dev server tasks (see [Dev Servers and Publishing](Dev-Servers-and-Publishing#dev-servers)). |

### `velocity { }` Reference

Generates `velocity-plugin.json` via `generateVelocityPluginDescription`.

| Property | Type | Default | What It Sets |
|---|---|---|---|
| `main` | `String?` | `null` | **Required to activate Velocity.** Full class name of your plugin's main class. |
| `name` | `String?` | Project name (or parent module name) | Display name of the plugin. |
| `id` | `String?` | Lowercased `name` (`[^a-z0-9_-]` removed) | Velocity plugin ID. |
| `version` | `String?` | `project.version` | Plugin version string. |
| `description` | `String?` | `project.description` | Short description. |
| `url` | `String?` | `website` (or `null`) | Plugin homepage or repo URL. Falls back to `website` if `url` is not set. |
| `website` | `String?` | `null` | Shared URL property inherited from `PlatformExtension`; used as fallback for `url`. |
| `author` / `authors` | `String?` / `MutableList<String>` | `[]` | Single author shortcut (setting `author` appends to `authors` instead of replacing it) or list of authors. |
| `dependencies { }` | `Dependencies` | empty | Plugin dependencies (`"optional": !required` in `velocity-plugin.json`). |
| `relocateSources` | `Boolean` | `false` | Adds flat source folders next to the build script. |
| `loader { }` | `LoaderOptions` | enabled | Configures runtime library loading. |
| `server { }` | `ServerOptions` | Velocity | Configures local dev proxy tasks. |

### Plugin Dependencies (`Load` and `RelativeLoad`)

Import `mc.xalitoria.gradle.Load` and `mc.xalitoria.gradle.RelativeLoad` to control load order and plugin dependencies:

**File:** `build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.Load
import mc.xalitoria.gradle.RelativeLoad

paper {
    load = Load.POSTWORLD
    serverDependencies {
        register("Votifier") {
            load = RelativeLoad.BEFORE
            required = true
            joinClasspath = true
        }
        register("PlaceholderAPI") {
            load = RelativeLoad.BEFORE
            required = false
        }
    }
}
```

| Option | Default | What It Means |
|---|---|---|
| `required` | `true` | If `true`, the server refuses to load your plugin when this dependency is missing. |
| `load` *(Paper only)* | `RelativeLoad.OMIT` | `BEFORE` loads the dependency first; `AFTER` loads it afterward; `OMIT` sets no order. |
| `joinClasspath` *(Paper only)* | `true` | Controls whether your plugin can see classes from this dependency. |

## Runtime Library Loading

**Shading** (bundling libraries directly inside your jar) makes every plugin file megabytes larger. Instead, `mc.xalitoria.minecraft` can let the server download external Maven libraries automatically when the plugin loads.

### `api` vs. `implementation` vs. `compileOnly`

| Configuration | Shaded in Jar | Downloaded on Startup | Use For |
|---|---|---|---|
| **`api(...)`** *(external Maven library)* | No (excluded from `shadowJar`) | **Yes** (via `loader.json`) | External Maven libraries needed at runtime (Kotlin stdlib, coroutines, `kaml`, Exposed, XaliUtil). |
| **`implementation(...)`** | **Yes** (bundled by Shadow) | No | Local sibling modules (`sibling("common")`) or libraries you want packed inside the jar. |
| **`compileOnly(...)`** | No | No | APIs already provided by the server or another plugin (Paper/Folia/Velocity API, PlaceholderAPI, LuckPerms). |

**File:** `build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.sibling

dependencies {
    // Shaded into the plugin jar (local subproject, not hosted on Maven)
    implementation(sibling("common"))

    // Downloaded by the server on startup (excluded from shadowJar)
    api(kotlin("stdlib"))
    api(libs.kotlinx.coroutines)
    api(libs.kaml)

    // Already provided at runtime by the server or another plugin
    compileOnly(libs.folia.api)
    compileOnly(libs.placeholderapi)
}
```

> [!NOTE]
> `api(...)` only triggers runtime downloading for **external Maven dependencies**. Local project modules (`project(":common")` or `sibling("common")`) and local jar files are not written to `loader.json` and stay shaded by Shadow. Always declare local modules with `implementation(...)` so it is clear at a glance what gets shaded vs. downloaded.

### How Loader Generation Works

When **both** `com.gradleup.shadow` is applied **and** at least one external `api(...)` dependency exists, `mc.xalitoria.minecraft` adds two generated files to your jar:

1. **`loader.json`** (`generateLoaderManifest`):
   - `repositories` (what gets listed): checks every HTTP(S) repository declared on your project, its parent, and its subprojects in order. For built-in `maven*()` helpers, it includes a repo only if that repo serves at least one `api(...)` library or one of the extra libraries those `api(...)` dependencies pull in. This uses local metadata with zero network calls, so online and `--offline` builds always produce the exact same file.
   - `repositories` (why custom repos are always included): Gradle does not let plugins inspect `content { ... }` filters on custom `maven(...)` blocks, so any custom HTTP(S) `maven(...)` repository you declare is **always** written into `loader.json`.
   - `dependencies`: direct `api(...)` coordinates (`group:name:version`), read by Paper's `MavenLibraryResolver`.
   - `libraries`: full list of direct and pulled-in runtime jars with SHA-256 **checksums** (fingerprints that verify a download was not corrupted or tampered with), read by Velocity because Velocity has no built-in Maven resolver. Left empty (`[]`) for Paper-only plugins.
   - `main`: your Velocity plugin's real main class.
2. **Remapped loader class** (`generateLoaderClasses`):
   - Copies a precompiled Java 25 `PaperLoader` or `VelocityLoader` template into your plugin's package as `<MainSimpleName>Loader` (for example `mc.xalitoria.vote.paper.XaliVoteLoader`) using ASM `ClassRemapper` (a bytecode tool that rewrites package and class names inside a compiled `.class` file). Your plugin has no runtime dependency on `xali-gradle`.
   - Automatically wires it as `loader:` in `paper-plugin.yml` or `"main":` in `velocity-plugin.json`.

Libraries already shipped by Paper and Velocity are automatically excluded from `loader.json`: `net.kyori`, `com.google.code.gson`, `org.slf4j`, `com.google.inject`, `org.jetbrains:annotations`, `org.jetbrains.kotlin:kotlin-stdlib-jdk7`, and `org.jetbrains.kotlin:kotlin-stdlib-jdk8`.

### `loader { }` Options

**File:** `build.gradle.kts`
```kotlin
paper {
    loader {
        enabled = true              // false disables loader generation for this platform
        name = "CustomLoader"       // default: <MainSimpleName>Loader
        packageName = "demo.boot"   // default: package of `main`
        className = "demo.MyLoader" // Paper only: use your own PluginLoader and skip generation
        centralProxy = true         // uses Google's Maven Central mirror (recommended by Paper)
        exclude += "com.example"    // accepts `group`, `group:name`, or a trailing `*` prefix
    }
}
```

### Velocity Real Main Class Contract

Velocity only allows `PluginManager.addToClasspath` after a plugin starts up, so `VelocityLoader` acts as the `@Inject` entry point. On `ProxyInitializeEvent`, it downloads and SHA-256 checks every library in parallel (up to 4 threads) into `<dataDirectory>/libraries/`, adds them to the classpath, and creates your real `main` class using the first matching public constructor:

1. `(ProxyServer, Logger, Path, Object)` — the fourth parameter is the loader instance (pass it to `server.eventManager.register(plugin, listener)`).
2. `(ProxyServer, Logger, Path)`
3. `(ProxyServer, Logger)`

If your main class implements `Runnable`, `run()` runs right after construction. If it implements `AutoCloseable`, `close()` runs on `ProxyShutdownEvent`.

**File:** `kotlin/mc/xalitoria/example/velocity/XaliExample.kt`
```kotlin
package mc.xalitoria.example.velocity

import com.velocitypowered.api.proxy.ProxyServer
import org.slf4j.Logger
import java.nio.file.Path

class XaliExample(
    private val server: ProxyServer,
    private val logger: Logger,
    private val dataDirectory: Path,
    private val plugin: Any,
) : Runnable, AutoCloseable {
    override fun run() {
        server.eventManager.register(plugin, this)
    }

    override fun close() {
        // clean shutdown
    }
}
```

## Examples

### Paper-Only Plugin

**File:** `build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.Load
import mc.xalitoria.gradle.RelativeLoad
import mc.xalitoria.gradle.repo.mavenHelpChat
import mc.xalitoria.gradle.repo.mavenPaperMC

plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    id("mc.xalitoria.conventions")
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow)
}

group = "mc.xalitoria.example.paper"
version = "0.1.0"

repositories {
    mavenPaperMC()
    mavenHelpChat()
}

paper {
    name = "XaliExample"
    main = "mc.xalitoria.example.paper.XaliExample"
    apiVersion = "26.3"
    author = "Xalitoria"
    authors += "audizian"
    load = Load.POSTWORLD
    foliaSupported = true
    serverDependencies {
        register("PlaceholderAPI") { load = RelativeLoad.BEFORE; required = false }
    }
}

dependencies {
    // Downloaded on startup by PaperLoader
    api(kotlin("stdlib"))
    api(libs.kotlinx.coroutines)
    api(libs.kotlinx.serialization)
    api(libs.kaml)
    api(libs.xali.util.paper)

    // Provided by Paper/Folia and installed plugins
    compileOnly(libs.folia.api)
    compileOnly(libs.placeholderapi)
}

tasks {
    jar { enabled = false }
    test { useJUnitPlatform() }
    shadowJar { minimize() }
    build { dependsOn(shadowJar) }
}
```

### Velocity-Only Plugin

**File:** `build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.repo.mavenPaperMC

plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    id("mc.xalitoria.conventions")
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow)
}

group = "mc.xalitoria.example.velocity"
version = "0.1.0"

repositories {
    mavenPaperMC()
}

velocity {
    name = "XaliExample"
    id = "xaliexample"
    main = "mc.xalitoria.example.velocity.XaliExample"
    author = "Xalitoria"
    authors += "audizian"
    dependencies {
        register("luckperms") { required = false }
    }
}

dependencies {
    // Downloaded and SHA-256 verified by VelocityLoader on startup
    api(kotlin("stdlib"))
    api(libs.kotlinx.coroutines)
    api(libs.kotlinx.serialization)
    api(libs.kaml)
    api(libs.xali.util.velocity)

    // Provided by Velocity and installed plugins
    compileOnly(libs.velocity.api)
    compileOnly(libs.luckperms.api)

    testImplementation(libs.velocity.api)
}

tasks {
    jar { enabled = false }
    test { useJUnitPlatform() }
    shadowJar { minimize() }
    build { dependsOn(shadowJar) }
}
```

### Paper and Velocity Multi-Project Plugin

Put both platform blocks in the root build script. The `paper/` and `velocity/` subprojects inherit them automatically.

**File:** `build.gradle.kts` (root)
```kotlin
import mc.xalitoria.gradle.Load
import mc.xalitoria.gradle.RelativeLoad

plugins {
    kotlin("jvm")
    id("mc.xalitoria.conventions")
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow) apply false
}

subprojects {
    group = when (name) {
        "api" -> "net.xalitoria.example"
        "common" -> "com.xalitoria.example"
        "paper" -> "mc.xalitoria.example.paper"
        "velocity" -> "mc.xalitoria.example.velocity"
        else -> error("No group for $path")
    }
    version = "0.1.0"
}

paper {
    name = "XaliExample"
    main = "mc.xalitoria.example.paper.XaliExample"
    apiVersion = "26.3"
    author = "Xalitoria"
    authors += "audizian"
    website = "https://github.com/Xalitoria/xali-example"
    load = Load.POSTWORLD
    foliaSupported = true
    serverDependencies {
        register("PlaceholderAPI") { load = RelativeLoad.BEFORE; required = false }
        register("XaliMenu") { load = RelativeLoad.BEFORE; required = false }
    }
}

velocity {
    name = "XaliExample"
    id = "xaliexample"
    main = "mc.xalitoria.example.velocity.XaliExample"
    author = "Xalitoria"
    authors += "audizian"
    url = "https://github.com/Xalitoria/xali-example"
    dependencies {
        register("luckperms") { required = false }
    }
}
```

**File:** `paper/build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.repo.mavenHelpChat
import mc.xalitoria.gradle.repo.mavenPaperMC
import mc.xalitoria.gradle.sibling

plugins {
    kotlin("plugin.serialization")
    alias(libs.plugins.shadow)
}

repositories {
    mavenPaperMC()
    mavenHelpChat()
}

dependencies {
    implementation(sibling("common")) // Shaded into the Paper jar

    // Downloaded by PaperLoader at runtime (excluded from shadowJar)
    api(kotlin("stdlib"))
    api(libs.kotlinx.coroutines)
    api(libs.kotlinx.serialization)
    api(libs.kaml)
    api(libs.xali.util.paper)

    compileOnly(libs.folia.api)
    compileOnly(libs.placeholderapi)
    compileOnly(libs.xali.menu.api)
}

tasks {
    jar { enabled = false }
    test { useJUnitPlatform() }
    shadowJar { minimize() }
    build { dependsOn(shadowJar) }
}
```

**File:** `velocity/build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.repo.mavenPaperMC
import mc.xalitoria.gradle.sibling

plugins {
    kotlin("plugin.serialization")
    alias(libs.plugins.shadow)
}

repositories {
    mavenPaperMC()
}

dependencies {
    implementation(sibling("common")) // Shaded into the Velocity jar

    // Downloaded and SHA-256 verified by VelocityLoader at runtime
    api(kotlin("stdlib"))
    api(libs.kotlinx.coroutines)
    api(libs.kotlinx.serialization)
    api(libs.kaml)
    api(libs.xali.util.velocity)

    compileOnly(libs.velocity.api)
    compileOnly(libs.luckperms.api)

    testImplementation(libs.velocity.api)
}

tasks {
    jar { enabled = false }
    test { useJUnitPlatform() }
    shadowJar { minimize() }
    build { dependsOn(shadowJar) }
}
```

## See Also

- [Installation](Installation) — starter plugin files, `settings.gradle.kts`, and `publishToMavenLocal`.
- [Dev Servers and Publishing](Dev-Servers-and-Publishing) — running local test servers, hot-swap debugging, and publishing to Maven.
- [Version Catalog](Version-Catalog) — shared `libs.*` dependency aliases and version pin rules.
- [Troubleshooting](Troubleshooting) — fixes for repository, loader, and jar collision errors.
