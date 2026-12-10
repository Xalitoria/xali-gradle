# Plugin DSL

`xali-gradle` provides two plugins:

1. **`mc.xalitoria.conventions`** — configures source directories, Java 25 and Kotlin compiler flags, content-filtered repositories, jar naming, and Maven publishing.
2. **`mc.xalitoria.minecraft`** — adds `paper { }` and `velocity { }` blocks for plugin descriptors, runtime library loaders, and dev servers.

---

## `mc.xalitoria.conventions`

Apply `mc.xalitoria.conventions` immediately after `kotlin("jvm")` (or `kotlin("multiplatform")`). It configures the project and every child subproject beneath it.

### Source Layout

For Kotlin JVM projects, `mc.xalitoria.conventions` replaces Gradle's `src/main/...` tree with flat directories directly inside each module or subproject:

| Purpose | Directory |
|---|---|
| Kotlin main sources | `kotlin/` |
| Java main sources | `java/` |
| Main resources | `resources/` |
| Kotlin test sources | `test/` |
| Test resources | `test-resources/` |

It also adds `testImplementation("org.jetbrains.kotlin:kotlin-test")`, sets UTF-8 encoding on `JavaCompile`, sets `DuplicatesStrategy.INCLUDE` on `processResources`, and enables reproducible archives (`isPreserveFileTimestamps = false`, `isReproducibleFileOrder = true`).

> [!NOTE]
> When `org.jetbrains.kotlin.multiplatform` is applied before `mc.xalitoria.conventions`, multiplatform targets and source sets are left unchanged.

### Compiler Options and Toolchains

Java and Kotlin toolchains default to **Java 25** (`JvmTarget.JVM_25`), and `kotlin.coreLibrariesVersion` matches `kotlin` in the version catalog. Library modules targeting an older JVM (for example Java 17 for `common`, Java 11 for `util`, or Java 8 for `color`) override the toolchain and `jvmTarget` after applying the plugin.

Every Kotlin JVM project receives these compiler flags:

| Flag | Purpose |
|---|---|
| `-Xcollection-literals` | Enables collection literal syntax (`[a, b]`, `[]`). |
| `-Xname-based-destructuring=complete` | Enforces name-based destructuring: `val [a, b] = pair` for positional destructuring, `val (x, y) = point` by property name. |
| `-Xcontext-sensitive-resolution` | Omits type qualifiers on enum entries and sealed subtypes when the expected type is known. |
| `-opt-in=kotlin.time.ExperimentalTime` | Opts into `kotlin.time` experimental APIs. |
| `-opt-in=kotlin.uuid.ExperimentalUuidApi` | Opts into `kotlin.uuid.Uuid`. |
| `-opt-in=kotlin.concurrent.atomics.ExperimentalAtomicApi` | Opts into Kotlin atomic APIs. |
| `-opt-in=kotlinx.serialization.ExperimentalSerializationApi` | Added automatically when `org.jetbrains.kotlin.plugin.serialization` or a `kotlinx-serialization*` dependency is present. |
| `-opt-in=kotlinx.serialization.InternalSerializationApi` | Added automatically under the same serialization condition. |

### Content-Filtered Repositories

Gradle checks repositories in declaration order and stops at the first match. Content filters tell Gradle which repository owns each artifact group, avoiding slow 404 lookups and dependency shadowing.

`mc.xalitoria.conventions` registers these filtered repositories:

| Order | Repository | URL | Serves / Filter |
|---|---|---|---|
| 1 | `mavenLocal` | Local `~/.m2` | `com.xalitoria`, `net.xalitoria`, `mc.xalitoria`, `com.discordsrv` |
| 2 | `xalitoria-releases` / `xalitoria-snapshots` | `https://maven.xali.host/{releases,snapshots}` | `com.xalitoria.*`, `net.xalitoria.*`, `mc.xalitoria.*` (releases vs. snapshots only) |
| 3 | `mavenCentral` | Maven Central | Everything except Xali groups |
| 4 | `sonatype` | `https://oss.sonatype.org/content/repositories/snapshots` | Snapshots only |
| 5 | `CodeMC-creatorfromhell` | `https://repo.codemc.io/repository/creatorfromhell/` | `net.milkbowl.vault` |
| 6 | `CodeMC-public` | `https://repo.codemc.io/repository/maven-public/` | `de.tr7zw`, `net.skinsrestorer`, `com.github.retrooper`, `me.filoghost.holographicdisplays` |
| 7 | `BG-Software-api` | `https://repo.bg-software.com/repository/api/` | `com.bgsoftware` |
| 8 | `EssentialsX-releases` | `https://repo.essentialsx.net/releases` | `net.essentialsx` (releases only) |
| 9 | `Jitpack` | `https://jitpack.io` | Regex `com\.github\.(?!NuVotifier\b).*` |
| 10 | `NuVotifier-releases` (Ivy) | `https://github.com/NuVotifier/NuVotifier/releases/download` | `com.github.NuVotifier.NuVotifier` (`v[revision]/nuvotifier-[revision].jar`) |
| 11 | `HelpChat-snapshots` / `HelpChat-releases` | `https://repo.extendedclip.com/{snapshots,releases}` | `me.clip` (snapshots vs. releases only) |
| 12 | `dmulloy2` | `https://repo.dmulloy2.net/repository/public/` | `net.dmulloy2`, `com.comphenix.protocol` |
| 13 | `papermc-releases` / `papermc-public` | `https://repo.papermc.io/repository/maven-{releases,public}` | Everything except Xali groups |

Optional helpers in `mc.xalitoria.gradle.repo`:

- `mavenNexo()` — `https://repo.nexomc.com/releases` (`com.nexomc`, `team.unnamed`, releases only).
- `mavenSpigotMC()` — `https://hub.spigotmc.org/nexus/content/repositories/snapshots/` (`org.spigotmc`, `net.md-5`, snapshots only).
- `reposilite(project, url)` — authenticated Maven repository using `MAVEN_USER`/`MAVEN_TOKEN` (or `maven.user`/`maven.token`).
- `github(project, owner, repo)` — GitHub Packages repository using `GITHUB_USER`/`GITHUB_TOKEN` (or `github.user`/`github.token`).

Attach a `content` filter to any additional repository in **`build.gradle.kts`**:

```kotlin
import mc.xalitoria.gradle.repo.mavenNexo

repositories {
    mavenNexo()
    maven("https://repo.example.com/releases") {
        content { includeGroupAndSubgroups("com.example") }
    }
}
```

### Jar Naming and Shadow

Jars follow the pattern `xali-<module>[-<part>]-<version>[-<classifier>].jar`:

| Project Type | Example Project | Output Jar (`jar` or `shadowJar`) |
|---|---|---|
| Single-project module | `xali-util` | `xali-util-0.1.0.jar` |
| Platform plugin subproject | `:paper` (in `xali-chat`) | `xali-chat-1.8.0-paper.jar` |
| Non-platform or published subproject | `:api`, `:common`, `:paper` (published) | `xali-chat-api-1.8.0.jar`, `xali-util-paper-0.12.0.jar` |
| Secondary jar task | `sourcesJar` | `xali-chat-api-1.8.0-sources.jar` |

Rules enforced by `mc.xalitoria.conventions`:

- **Published libraries have no platform classifier**: a `paper` or `velocity` project applying `maven-publish` emits a standard Maven artifact with an empty classifier.
- **Container projects disable their own `Jar` tasks**: parent projects with child subprojects emit no empty jar and aggregate `build`, `check`, and `test` across children (mapping `test` to `allTests` for Kotlin Multiplatform children).
- **Collision guard**: if two enabled `Jar` tasks resolve to the same output file, the build fails before execution with `Jar tasks write the same file`.

---

## `mc.xalitoria.minecraft`

`mc.xalitoria.minecraft` registers `paper { }` and `velocity { }`. A platform activates once its `main` property is set.

### Project Layouts

- **Single JVM project**: declare `paper { }`, `velocity { }`, or both in one `build.gradle.kts` to produce one jar.
- **Multi-project module**: declare `paper { }` and `velocity { }` in the root `build.gradle.kts` alongside `paper/` and `velocity/` subprojects. Each subproject inherits its matching block from the parent unless overridden locally.
- **Kotlin Multiplatform**: declare `jvm("paper")` and `jvm("velocity")` targets; each target gets its own descriptor, loader, and jar.

### `paper { }` Reference

Generates `paper-plugin.yml` via `generatePaperPluginDescription`.

| Property | Type | Default | Description |
|---|---|---|---|
| `main` | `String?` | `null` | **Required to activate Paper.** Fully qualified plugin main class. |
| `name` | `String?` | Project name (or parent module name) | Plugin name. |
| `version` | `String?` | `project.version` | Plugin version string. |
| `description` | `String?` | `project.description` | Short description. |
| `apiVersion` | `String?` | `null` | Target Paper API version (for example `"26.3"` or `"1.21"`). |
| `author` / `authors` | `String?` / `MutableList<String>` | `[]` | Single author shorthand or list of authors. |
| `contributors` | `MutableList<String>` | `[]` | Additional contributors. |
| `website` | `String?` | `null` | Plugin homepage or repository URL. |
| `prefix` | `String?` | `null` | Custom logger prefix. |
| `load` | `Load?` | `null` | Load phase: `Load.STARTUP` or `Load.POSTWORLD`. |
| `foliaSupported` | `Boolean?` | `null` | Writes `folia-supported: true/false`. |
| `hasOpenClassloader` | `Boolean?` | `null` | Writes `has-open-classloader`. |
| `bootstrapper` | `String?` | `null` | Fully qualified `PluginBootstrap` class name. |
| `provides` | `MutableList<String>` | `[]` | Virtual plugin names this plugin provides. |
| `serverDependencies { }` | `Dependencies` | empty | Server-phase plugin dependencies (`dependencies.server` in `paper-plugin.yml`). |
| `bootstrapDependencies { }` | `Dependencies` | empty | Bootstrap-phase plugin dependencies (`dependencies.bootstrap`). |
| `relocateSources` | `Boolean` | `false` | Adds `kotlin/`, `java/`, `resources/`, `test/`, `test-resources/` next to the build script (already set by `mc.xalitoria.conventions`). |
| `loader { }` | `LoaderOptions` | enabled | Configures runtime library loading (see [Runtime Library Loading](Plugin-DSL#runtime-library-loading)). |
| `server { }` | `ServerOptions` | Paper | Configures dev server tasks (see [Dev Servers and Publishing](Dev-Servers-and-Publishing#dev-servers)). |

### `velocity { }` Reference

Generates `velocity-plugin.json` via `generateVelocityPluginDescription`.

| Property | Type | Default | Description |
|---|---|---|---|
| `main` | `String?` | `null` | **Required to activate Velocity.** Fully qualified plugin main class. |
| `name` | `String?` | Project name (or parent module name) | Human-readable plugin name. |
| `id` | `String?` | Lowercased `name` (`[^a-z0-9_-]` stripped) | Velocity plugin ID. |
| `version` | `String?` | `project.version` | Plugin version string. |
| `description` | `String?` | `project.description` | Short description. |
| `url` | `String?` | `null` | Plugin homepage or repository URL. |
| `author` / `authors` | `String?` / `MutableList<String>` | `[]` | Single author shorthand or list of authors. |
| `dependencies { }` | `Dependencies` | empty | Plugin dependencies (`"optional": !required` in `velocity-plugin.json`). |
| `relocateSources` | `Boolean` | `false` | Adds flat source directories next to the build script. |
| `loader { }` | `LoaderOptions` | enabled | Configures runtime library loading. |
| `server { }` | `ServerOptions` | Velocity | Configures dev proxy tasks. |

### Plugin Dependencies (`Load` and `RelativeLoad`)

Import `mc.xalitoria.gradle.Load` and `mc.xalitoria.gradle.RelativeLoad` to set load order and plugin dependencies in **`build.gradle.kts`**:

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

| Option | Default | Meaning |
|---|---|---|
| `required` | `true` | When `true`, the server refuses to load the plugin if the dependency is missing. |
| `load` *(Paper only)* | `RelativeLoad.OMIT` | `BEFORE` loads the dependency first; `AFTER` loads it afterward; `OMIT` sets no order. |
| `joinClasspath` *(Paper only)* | `true` | Controls whether the plugin's classloader sees the dependency's classes. |

---

## Runtime Library Loading

Rather than shading Kotlin, coroutines, serialization, and database drivers into every plugin jar, `mc.xalitoria.minecraft` can let the server download external Maven libraries when the plugin loads.

### `api` vs. `implementation` vs. `compileOnly`

| Configuration | Shaded in jar | Downloaded at startup | Use for |
|---|---|---|---|
| **`api(...)`** | No (excluded from `shadowJar`) | **Yes** (via `loader.json`) | External Maven libraries needed at runtime (Kotlin stdlib, coroutines, Kaml, Exposed, Xali utilities). |
| **`implementation(...)`** | **Yes** (bundled by Shadow) | No | Sibling subprojects (`sibling("common")`) or libraries intentionally packaged inside the jar. |
| **`compileOnly(...)`** | No | No | APIs already provided by the server or another plugin (Paper/Folia/Velocity API, PlaceholderAPI, LuckPerms). |

Example in **`build.gradle.kts`**:

```kotlin
dependencies {
    // Shaded into the plugin jar (local subproject, not on Maven)
    implementation(sibling("common"))

    // Downloaded by the server at startup (excluded from shadowJar)
    api(kotlin("stdlib"))
    api(libs.kotlinx.coroutines)
    api(libs.kaml)

    // Provided at runtime by the server or another plugin
    compileOnly(libs.folia.api)
    compileOnly(libs.placeholderapi)
}
```

> [!WARNING]
> Never declare project dependencies (`project(":common")` or `sibling("common")`) or local file jars with `api(...)`. No remote repository hosts them, so they are omitted from `loader.json` and fail at runtime with `NoClassDefFoundError`. Always declare sibling projects with `implementation(...)`.

### How Generation Works

When **both** `com.gradleup.shadow` is applied **and** at least one external `api(...)` dependency exists, `mc.xalitoria.minecraft` adds two generated items to the jar:

1. **`loader.json`** (`generateLoaderManifest`):
   - `repositories`: only the HTTP(S) repositories that host at least one resolved library (determined by probing each module's `.pom` or `maven-metadata.xml` with HTTP `HEAD` in repository order, honoring `mavenContent` filters).
   - `dependencies`: resolved direct `api(...)` coordinates (`group:name:version`), read by Paper's `MavenLibraryResolver`.
   - `libraries`: full transitive runtime closure with SHA-256 checksums (`coordinates` + `sha256`), read by Velocity because Velocity has no built-in Maven resolver.
   - `main`: the Velocity plugin's real entry-point class.
2. **Remapped loader class** (`generateLoaderClasses`):
   - Copies the precompiled Java 25 `PaperLoader` or `VelocityLoader` template into the plugin's own package as `<MainSimpleName>Loader` (for example `mc.xalitoria.vote.paper.XaliVoteLoader`) using ASM `ClassRemapper`. The plugin has no runtime dependency on `xali-gradle`.
   - Automatically wired as `loader:` in `paper-plugin.yml` or `"main":` in `velocity-plugin.json`.

Platform-provided artifacts are excluded from `loader.json` automatically: `net.kyori`, `com.google.code.gson`, `org.slf4j`, `com.google.inject`, `org.jetbrains:annotations`, `org.jetbrains.kotlin:kotlin-stdlib-jdk7`, and `org.jetbrains.kotlin:kotlin-stdlib-jdk8`.

### `loader { }` Options

```kotlin
paper {
    loader {
        enabled = true              // false disables loader generation for this platform
        name = "CustomLoader"       // default: <MainSimpleName>Loader
        packageName = "demo.boot"   // default: package of `main`
        className = "demo.MyLoader" // Paper only: use a hand-written PluginLoader and skip generation
        centralProxy = true         // rewrites Maven Central to Google's mirror (recommended by Paper)
        exclude += "com.example"    // accepts `group`, `group:name`, or trailing `*` prefix
    }
}
```

### Velocity Real Main Class Contract

Velocity only permits `PluginManager.addToClasspath` after plugin instantiation, so `VelocityLoader` serves as the `@Inject` entry point. On `ProxyInitializeEvent`, it downloads and SHA-256 verifies all `libraries` in parallel (up to 4 threads) into `<dataDirectory>/libraries/`, extends the classpath, and instantiates the real `main` class using the first matching public constructor:

1. `(ProxyServer, Logger, Path, Object)` — the fourth argument is the loader instance (pass it to `server.eventManager.register(plugin, listener)`).
2. `(ProxyServer, Logger, Path)`
3. `(ProxyServer, Logger)`

If the class implements `Runnable`, `run()` runs immediately after construction. If it implements `AutoCloseable`, `close()` runs on `ProxyShutdownEvent`.

```kotlin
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

---

## Examples

### Paper-Only Plugin

**File:** `build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.Load
import mc.xalitoria.gradle.RelativeLoad

plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    id("mc.xalitoria.conventions")
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow)
}

group = "mc.xalitoria.example.paper"
version = "0.1.0"

paper {
    name = "XaliExample"
    main = "mc.xalitoria.example.paper.XaliExample"
    apiVersion = "26.3"
    author = "audizian"
    load = Load.POSTWORLD
    foliaSupported = true
    serverDependencies {
        register("PlaceholderAPI") { load = RelativeLoad.BEFORE; required = false }
    }
}

dependencies {
    // Downloaded at startup by PaperLoader
    api(kotlin("stdlib"))
    api(libs.kotlinx.coroutines)
    api(libs.kotlinx.serialization)
    api(libs.kaml)
    api(libs.xalicraft.util.paper)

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
plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    id("mc.xalitoria.conventions")
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow)
}

group = "mc.xalitoria.example.velocity"
version = "0.1.0"

velocity {
    name = "XaliExample"
    id = "xaliexample"
    main = "mc.xalitoria.example.velocity.XaliExample"
    author = "audizian"
    dependencies {
        register("luckperms") { required = false }
    }
}

dependencies {
    // Downloaded and SHA-256 verified by VelocityLoader at startup
    api(kotlin("stdlib"))
    api(libs.kotlinx.coroutines)
    api(libs.kotlinx.serialization)
    api(libs.kaml)
    api(libs.xalicraft.util.velocity)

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

Declare both platform blocks in the root build script; `paper/` and `velocity/` inherit them automatically.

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
    author = "audizian"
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
    author = "audizian"
    url = "https://github.com/Xalitoria/xali-example"
    dependencies {
        register("luckperms") { required = false }
    }
}
```

**File:** `paper/build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.sibling

plugins {
    kotlin("plugin.serialization")
    alias(libs.plugins.shadow)
}

dependencies {
    implementation(sibling("common")) // Shaded into the Paper jar

    // Downloaded by PaperLoader at runtime (excluded from shadowJar)
    api(kotlin("stdlib"))
    api(libs.kotlinx.coroutines)
    api(libs.kotlinx.serialization)
    api(libs.kaml)
    api(libs.xalicraft.util.paper)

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
import mc.xalitoria.gradle.sibling

plugins {
    kotlin("plugin.serialization")
    alias(libs.plugins.shadow)
}

dependencies {
    implementation(sibling("common")) // Shaded into the Velocity jar

    // Downloaded and SHA-256 verified by VelocityLoader at runtime
    api(kotlin("stdlib"))
    api(libs.kotlinx.coroutines)
    api(libs.kotlinx.serialization)
    api(libs.kaml)
    api(libs.xalicraft.util.velocity)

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
