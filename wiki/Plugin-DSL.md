# Plugin DSL

`xali-gradle` ships two complementary plugins:

1. **`mc.xalitoria.conventions`** — standardizes source directories, Kotlin/Java compiler flags, content-filtered repositories, jar naming, workspace integration, and Maven publishing.
2. **`mc.xalitoria.minecraft`** — provides the `paper { }` and `velocity { }` DSL blocks for plugin descriptors, runtime library loading, and dev servers.

---

## `mc.xalitoria.conventions`

Apply `mc.xalitoria.conventions` right after `kotlin("jvm")` (or `kotlin("multiplatform")`). It automatically configures the project and every child subproject beneath it.

### Source Layout

For Kotlin JVM projects, `mc.xalitoria.conventions` replaces Gradle's `src/main/...` tree with a flat layout directly inside each module or subproject directory:

| Purpose | Directory |
|---|---|
| Kotlin main sources | `kotlin/` |
| Java main sources | `java/` |
| Main resources | `resources/` |
| Kotlin test sources | `test/` |
| Test resources | `test-resources/` |

It also adds `testImplementation("org.jetbrains.kotlin:kotlin-test")`, forces UTF-8 encoding on `JavaCompile`, sets `DuplicatesStrategy.INCLUDE` on `processResources`, and enables reproducible archives (`isPreserveFileTimestamps = false`, `isReproducibleFileOrder = true`).

> [!NOTE]
> If `org.jetbrains.kotlin.multiplatform` is applied before `mc.xalitoria.conventions`, the conventions plugin leaves the multiplatform targets and source sets untouched.

### Compiler Options and Toolchains

By default, `mc.xalitoria.conventions` configures both the Java and Kotlin toolchains to **Java 25** (`JvmTarget.JVM_25`) and aligns `kotlin.coreLibrariesVersion` with the `kotlin` version in the catalog. Library modules that target an older JVM (for example Java 17 for `common` modules, Java 11 for `util`, or Java 8 for `util:color`) override the toolchain and `jvmTarget` after applying the plugin.

Every Kotlin JVM project receives these compiler flags automatically:

| Flag | Purpose |
|---|---|
| `-Xcollection-literals` | Enables collection literal syntax (`[a, b]`, `[]`). |
| `-Xname-based-destructuring=complete` | Enforces name-based destructuring: `val [a, b] = pair` for positional destructuring, `val (x, y) = point` by property name. |
| `-Xcontext-sensitive-resolution` | Omits qualifiers on enum entries and sealed subtypes when the expected type is known. |
| `-opt-in=kotlin.time.ExperimentalTime` | Opts into `kotlin.time` experimental APIs. |
| `-opt-in=kotlin.uuid.ExperimentalUuidApi` | Opts into `kotlin.uuid.Uuid`. |
| `-opt-in=kotlin.concurrent.atomics.ExperimentalAtomicApi` | Opts into Kotlin atomic APIs. |
| `-opt-in=kotlinx.serialization.ExperimentalSerializationApi` | Added automatically when `org.jetbrains.kotlin.plugin.serialization` or a `kotlinx-serialization*` dependency is present. |
| `-opt-in=kotlinx.serialization.InternalSerializationApi` | Added automatically under the same serialization condition. |

### Content-Filtered Repositories

Gradle queries repositories in declaration order and stops at the first match. To prevent slow 404 probes and dependency-confusion shadowing, `mc.xalitoria.conventions` configures strict `mavenContent` filters on every repository it adds:

| Order | Repository | URL | Serves / Filter |
|---|---|---|---|
| 1 | `mavenLocal` | Local `~/.m2` | `com.discordsrv` (workspace) or `com.xalitoria`, `net.xalitoria`, `mc.xalitoria`, `com.discordsrv` (standalone) |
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
| 14 | `xali-local-fallback` *(workspace only)* | Local `~/.m2` | `com.xalitoria.*`, `net.xalitoria.*`, `mc.xalitoria.*` (fallback after `maven.xali.host`) |

Additional helpers in `mc.xalitoria.gradle.repo` can be imported in module build scripts when needed:

- `mavenNexo()` — `https://repo.nexomc.com/releases` (`com.nexomc`, `team.unnamed`, releases only).
- `mavenSpigotMC()` — `https://hub.spigotmc.org/nexus/content/repositories/snapshots/` (`org.spigotmc`, `net.md-5`, snapshots only).
- `reposilite(project, url)` — authenticated Maven repository using `MAVEN_USER`/`MAVEN_TOKEN` (or `maven.user`/`maven.token`).
- `github(project, owner, repo)` — GitHub Packages repository using `GITHUB_USER`/`GITHUB_TOKEN` (or `github.user`/`github.token`).

For any third-party repository not in the list above, always attach a `content` filter:

```kotlin
import mc.xalitoria.gradle.repo.mavenNexo

repositories {
    mavenNexo()
    maven("https://repo.example.com/releases") {
        content { includeGroupAndSubgroups("com.example") }
    }
}
```

### Jar Naming, Shadow, and `build/dist` Layout

Every jar is named `xali-<module>[-<part>]-<version>[-<classifier>].jar`:

| Project Type | Example Project | Output Jar (`jar` or `shadowJar`) |
|---|---|---|
| Standalone module | `:util` | `xali-util-0.1.0.jar` |
| Platform plugin subproject | `:chat:paper` | `xali-chat-0.7.1-paper.jar` |
| Non-platform or published subproject | `:chat:api`, `:chat:common`, `:util:paper` | `xali-chat-api-0.7.1.jar`, `xali-util-paper-0.12.0.jar` |
| Secondary jar task | `sourcesJar` | `xali-chat-api-0.7.1-sources.jar` |

Key rules enforced by `mc.xalitoria.conventions`:

- **Published libraries never get a platform classifier**: a project named `paper` or `velocity` that applies `maven-publish` (such as `:util:paper`) is treated as a standard Maven artifact with an empty classifier.
- **Container projects disable their own `Jar` tasks**: parent projects with child subprojects do not emit empty jars, and their `build`, `check`, and `test` tasks aggregate all child subprojects (mapping `test` to `allTests` for Kotlin Multiplatform children).
- **Collision guard**: before execution starts, the task graph fails with `Jar tasks write the same file` if two enabled `Jar` tasks resolve to the same output path.
- **Workspace `build/dist` layout**: when `xali.workspace=true`, jars write to `<root>/build/libs/<module>/`. Every non-metadata jar (excluding `sources`, `javadoc`, and `all-metadata` classifiers) is also copied to `<root>/build/dist/` loose and into `<root>/build/dist/{paper,velocity,api,common}/`, automatically deleting older versions of the same artifact.

---

## `mc.xalitoria.minecraft`

`mc.xalitoria.minecraft` registers two extension blocks: `paper { }` and `velocity { }`. A platform becomes active as soon as its `main` property is set.

### Project Layouts

- **Single JVM project**: declare `paper { }`, `velocity { }`, or both in the same `build.gradle.kts` to produce a single jar targeting one or both platforms.
- **Multi-project module (standard Xali layout)**: declare `paper { }` and `velocity { }` in the module's root `build.gradle.kts` alongside `paper/` and `velocity/` subprojects. Each platform subproject automatically inherits the matching block from its parent (a block defined directly inside the subproject overrides the parent's).
- **Kotlin Multiplatform project**: declare JVM targets named `jvm("paper")` and `jvm("velocity")`; each target receives its own descriptor, loader, and jar.

### `paper { }` Reference

Generates `paper-plugin.yml` via the `generatePaperPluginDescription` task.

| Property | Type | Default | Description |
|---|---|---|---|
| `main` | `String?` | `null` | **Required to activate Paper.** Fully qualified plugin main class. |
| `name` | `String?` | Project name (or parent module name) | Plugin name. |
| `version` | `String?` | `project.version` | Plugin version string. |
| `description` | `String?` | `project.description` | Short description. |
| `apiVersion` | `String?` | `null` | Target Paper API version (e.g. `"26.3"` or `"1.21"`). |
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
| `relocateSources` | `Boolean` | `false` | Adds `kotlin/`, `java/`, `resources/`, `test/`, `test-resources/` next to the build script (already configured when using `mc.xalitoria.conventions`). |
| `loader { }` | `LoaderOptions` | enabled | Configures runtime library loading (see [Runtime Library Loading](Plugin-DSL#runtime-library-loading)). |
| `server { }` | `ServerOptions` | Paper | Configures dev server tasks (see [Dev Servers and Publishing](Dev-Servers-and-Publishing)). |

### `velocity { }` Reference

Generates `velocity-plugin.json` via the `generateVelocityPluginDescription` task.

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

Import `mc.xalitoria.gradle.Load` and `mc.xalitoria.gradle.RelativeLoad` to configure plugin load ordering and dependencies:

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
| `required` | `true` | If `true`, the server refuses to start the plugin when the dependency is absent. |
| `load` *(Paper only)* | `RelativeLoad.OMIT` | `BEFORE` loads the dependency before this plugin; `AFTER` loads it after; `OMIT` imposes no ordering. |
| `joinClasspath` *(Paper only)* | `true` | Whether this plugin's classloader sees the dependency's classes. |

---

## Runtime Library Loading

`mc.xalitoria.minecraft` splits dependencies by Gradle configuration:

- **`api(...)`** — external Maven dependencies downloaded by the server when the plugin loads. Their entire transitive closure is **excluded from `shadowJar`**.
- **`implementation(...)`** — shaded into the jar by Shadow (used for sibling project modules such as `implementation(sibling("common"))` and any code you intentionally bundle).
- **`compileOnly(...)`** — APIs provided by the server or optional soft-dependency plugins at runtime.

> [!WARNING]
> Project dependencies (`project(":common")` or `sibling("common")`) and local file jars are never treated as runtime libraries because no remote repository hosts them. Always declare sibling projects with `implementation(...)`.

### How Generation Works

When **both** conditions hold — `com.gradleup.shadow` is applied AND at least one external `api(...)` dependency is declared — `mc.xalitoria.minecraft` generates two artifacts inside the jar:

1. **`loader.json`** (`generateLoaderManifest` task):
   - `repositories`: only the HTTP(S) repositories declared in the project hierarchy that actually serve at least one resolved library (determined by probing each module's `.pom` or `maven-metadata.xml` via HTTP `HEAD` in repository order, honoring `mavenContent` filters).
   - `dependencies`: resolved direct `api(...)` coordinates (`group:name:version`), consumed by Paper's `MavenLibraryResolver`.
   - `libraries`: full transitive runtime closure with SHA-256 checksums (`coordinates` + `sha256`), populated for Velocity because Velocity lacks a built-in Maven resolver.
   - `main`: the Velocity plugin's real entry-point class.
2. **A remapped loader class** (`generateLoaderClasses` task):
   - Uses ASM (`ClassRemapper`) to copy the precompiled Java 25 `PaperLoader` or `VelocityLoader` template into the plugin's own package as `<MainSimpleName>Loader` (for example `mc.xalitoria.vote.paper.XaliVoteLoader`), so the plugin has zero runtime dependency on `xali-gradle`.
   - Automatically wired as `loader:` in `paper-plugin.yml` and `"main":` in `velocity-plugin.json`.

Platform-provided artifacts are excluded automatically from `loader.json`: `net.kyori`, `com.google.code.gson`, `org.slf4j`, `com.google.inject`, `org.jetbrains:annotations`, `org.jetbrains.kotlin:kotlin-stdlib-jdk7`, and `org.jetbrains.kotlin:kotlin-stdlib-jdk8`.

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

Because Velocity only permits `PluginManager.addToClasspath` after a plugin instance is created, `VelocityLoader` acts as the `@Inject` entry point. On `ProxyInitializeEvent`, it verifies and downloads all `libraries` in parallel (up to 4 threads) into `<dataDirectory>/libraries/`, extends the classpath, and instantiates your real `main` class using the first matching public constructor:

1. `(ProxyServer, Logger, Path, Object)` — where the fourth argument is the loader instance (pass it to `server.eventManager.register(plugin, listener)`).
2. `(ProxyServer, Logger, Path)`
3. `(ProxyServer, Logger)`

If your class implements `Runnable`, `run()` is called immediately after construction. If it implements `AutoCloseable`, `close()` is called on `ProxyShutdownEvent`.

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

## Full Multi-Platform Example

### Root Module (`build.gradle.kts`)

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
        register("xalistaff") { required = false }
    }
}
```

### Paper Subproject (`paper/build.gradle.kts`)

```kotlin
import mc.xalitoria.gradle.sibling

plugins {
    kotlin("plugin.serialization")
    alias(libs.plugins.shadow)
}

dependencies {
    implementation(sibling("common"))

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

### Velocity Subproject (`velocity/build.gradle.kts`)

```kotlin
import mc.xalitoria.gradle.sibling

plugins {
    kotlin("plugin.serialization")
    alias(libs.plugins.shadow)
}

dependencies {
    implementation(sibling("common"))

    // Downloaded and SHA-256 verified by VelocityLoader at runtime
    api(kotlin("stdlib"))
    api(libs.kotlinx.coroutines)
    api(libs.kotlinx.serialization)
    api(libs.kaml)
    api(libs.xalicraft.util.velocity)

    compileOnly(libs.velocity.api)
    compileOnly(libs.xali.staff.api)

    testImplementation(libs.velocity.api)
}

tasks {
    jar { enabled = false }
    test { useJUnitPlatform() }
    shadowJar { minimize() }
    build { dependsOn(shadowJar) }
}
```
