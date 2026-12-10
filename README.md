# xali-gradle

**xali-gradle** is the build logic of the Xali repositories: two Gradle plugins and the version catalog they share.

- **`mc.xalitoria.minecraft`** describes a Paper or Velocity plugin and gets its libraries to the server. It covers what
  plugin-yml did for the descriptors, adds a loader for the libraries on both platforms and adds tasks to run the plugin on
  a dev server. Only Paper and Velocity are supported, and its DSL is plain Kotlin.
- **`mc.xalitoria.conventions`** is the build setup every module shares: repositories, Kotlin and Java, the source layout,
  and the names of the jars, see [The conventions plugin](#the-conventions-plugin).
- **The version catalog**, `libs.versions.toml`, names every dependency and plugin version once. It is published as
  `mc.xalitoria:xali-catalog`, and the workspace reads the file itself.

## Contents

- [Installation](#installation)
- [Configuration](#configuration): [The conventions plugin](#the-conventions-plugin), [The blocks](#the-blocks),
  [Loading libraries](#loading-libraries)
- [Usage](#usage): [The dev server](#the-dev-server)
- [Troubleshooting](#troubleshooting)
- [Development](#development)
- [See also](#see-also)

## Installation

### Requirements

Gradle 9 (the wrapper of the workspace) and Java 25: the plugin and the loaders it copies into plugins are compiled for
Java 25, as Paper 26 and Velocity 4 run on it. The plugin applies to Kotlin JVM projects, optionally with the shadow plugin.

### Building

This is a separate Gradle build. The workspace includes it through `pluginManagement { includeBuild("xali-gradle") }` in
its `settings.gradle.kts`, so it is built before any module uses it. A module repository on its own reads it from the
local Maven repository instead:

```console
user $ ./gradlew publishToMavenLocal
```

This publishes the plugins (`mc.xalitoria.minecraft` and `mc.xalitoria.conventions`, with their markers) and
`mc.xalitoria:xali-catalog` to the local Maven repository (`~/.m2`, or the `localRepository` of `~/.m2/settings.xml`).
Nothing is published to a remote repository.

In the workspace, declare the plugins once in the root build script, so every module shares one copy:

**File** `build.gradle.kts`

```kotlin
plugins {
    id("mc.xalitoria.minecraft") apply false
    id("mc.xalitoria.conventions") apply false
}
```

Apply it in the module that builds a plugin:

**File** `chat/build.gradle.kts`

```kotlin
plugins {
    id("mc.xalitoria.minecraft")
    alias(libs.plugins.shadow)      // optional: needed for the loader, see below
}
```

## Configuration

### The conventions plugin

A module applies `mc.xalitoria.conventions` in its build script, as the first plugin after Kotlin. It applies itself to the
module and every project below it, so the same script works in the workspace and in the module's own repository.

**File** `util/build.gradle.kts`

```kotlin
plugins {
    kotlin("jvm")                          // kotlin("multiplatform") for a multiplatform module, before the conventions
    id("mc.xalitoria.conventions")
}
```

It sets up:

- the [repositories](#repositories): Maven Central and the Xali, Paper, CodeMC, JitPack, HelpChat and dmulloy2 ones, each asked only
  for the groups it serves;
- Kotlin on Java 25 (a module that needs less sets its own toolchain after this), the opt-ins, and the language previews
  every module is written against (collection literals, name-based destructuring and context-sensitive resolution, see the
  [root README](../README.md#compiler-options));
- the source layout: `kotlin/`, `java/`, `resources/`, `test/` and `test-resources/`, in place of `src/main/...`;
- the [jar names](#jar-names), and a check that no two jars of one build get the same file name;
- reproducible archives (no timestamps, a fixed file order), so the same sources give the same jar and the build cache is hit
  across machines;
- `build`, `check` and `test` of a module that holds parts (`chat`) that run the parts' tasks, so `./gradlew :chat:build` builds all of chat
  (a Kotlin Multiplatform part is tested through `allTests`, and a part without the task is skipped);
- [publishing](#publishing) for a project that applies `maven-publish`, with POM `<licenses>` and `<organization>` metadata and `META-INF/LICENSE` packaged into jars;
- a check that `kotlin.version` in `gradle.properties` equals `kotlin` in the catalog.

A Kotlin Multiplatform project keeps its own targets and source sets: apply the multiplatform plugin before the conventions.
With `xali.workspace=true` in the root's `gradle.properties` the modules are the top-level projects of one build and their
jars go to the root's `build/libs/<module>/`, and the newest of each is also copied to the root's `build/dist`: loose, and in the folder of its part (`paper`, `velocity`, `api` or `common`), replacing the older version of itself (`Dist`). Without it, the root project is the module and the jars go to its own `build/libs`.

Build scripts that refer to another part of the same module use `sibling("common")` (from `mc.xalitoria.gradle`), which is
`:chat:common` in the workspace and `:common` in the chat repository on its own, instead of an absolute project path.

#### Repositories

Gradle asks the repositories in order for each module and uses the first that has it. A repository with no filter is asked for every
library of every module and answers for any name, which costs time and lets whoever runs it shadow a library. So each repository
declares what it serves (`mavenContent`): the Xali ones their groups, JitPack `com.github.*` except NuVotifier, HelpChat `me.clip`,
dmulloy2 ProtocolLib, CodeMC four groups (NBT-API, SkinsRestorer, PacketEvents, HolographicDisplays), BG-Software `com.bgsoftware` (SuperiorSkyblock's API), EssentialsX `net.essentialsx`. Central and PaperMC serve anything. Sonatype's and HelpChat's snapshot repositories only
serve snapshots.

The local Maven repository is on one machine only, so it serves just `com.discordsrv`, which no public repository has (see the
catalog), and, for a module built on its own, the Xali groups. In the workspace the Xali groups are looked up there last (the
repository `xali-local-fallback`), after `maven.xali.host`: a library that is a version ahead of what is published, put in the
local repository with `publishToMavenLocal`, can be used by the plugins before its release, and what is published is always
preferred. A library from a repository that is not in the list is added in
the module's build script with a filter of its own:

```kotlin
repositories {
    maven("https://repo.example.com/releases") { content { includeGroup("com.example") } }
}
```

A dependency declared with `+` is whatever is newest the day it is built, so the build changes without a commit and breaks
Gradle's configuration cache. Declare exact versions from the catalog. See [wiki/Plugin-DSL.md](wiki/Plugin-DSL.md) for
complete DSL and repository examples.

#### Publishing

A project that applies `maven-publish` publishes its main jar and its sources (`xali-util-0.5.0-sources.jar`) as `mavenJava` unless it
defines a publication of its own, to the repository `xali`: `https://maven.xali.host/releases`, or `/snapshots` for a `-SNAPSHOT`
version. The credentials are `MAVEN_USER` and `MAVEN_TOKEN`, or the Gradle properties `maven.user` and `maven.token`. A module's
build script needs only `` `maven-publish` ``.

The releases repository accepts overwrites and servers keep what they downloaded, so `checkNotPublished` runs before every upload
and fails when the version's pom is already there. `-Pxali.overwrite=true` says that replacing it is meant.

#### Jar names

Every jar is named `xali-<module>[-<part>]-<version>[-<classifier>].jar`. The classifier says which platform a plugin's jar
is for. It is empty otherwise, so a library is an ordinary Maven artifact: a classifier on the main jar would make Maven
consumers look for a file that does not exist.

| Project | `jar` or `shadowJar` |
|---|---|
| The module itself (`util`) | `xali-util-0.1.0.jar` |
| A platform of a plugin (`chat:paper`) | `xali-chat-0.7.1-paper.jar` |
| Any other part (`chat:api`, `chat:common`) | `xali-chat-api-0.7.1.jar` |

Any other jar task is named for what it is: `sourcesJar` gets `-sources`, and a multiplatform target's `paperJar` gets `-paper`.
A part that is published (`chat:api`) has the Maven coordinates `net.xalitoria.chat:api:<version>` and no classifier. The build
fails before writing any jar if two jar tasks of one build would write the same file.

### The blocks

`paper { }` and `velocity { }` describe the plugin. A platform is in use once its block has a `main`. The blocks go into
the build script of the module, or of a submodule:

- A plain project with a block is the plugin. Both blocks in one project make one jar for both platforms.
- A module whose submodule is named after the platform (`chat` with `chat/paper` and `chat/velocity`) only describes it.
  The submodule is the plugin and takes the module's block. A block in the submodule's own script wins.
- A Kotlin Multiplatform project uses a JVM target named after each platform (`jvm("paper")`, `jvm("velocity")`), which
  builds one jar each. None of the Xali modules is laid out this way now: `vote` was, and is `vote/common`, `vote/paper`
  and `vote/velocity` because two `jvm()` targets print a build warning that cannot be suppressed.

**File** `vote/build.gradle.kts` (the blocks of a module whose submodules are named after the platforms)

```kotlin
import mc.xalitoria.gradle.Load
import mc.xalitoria.gradle.RelativeLoad

paper {
    name = "XaliVote"                       // default: the project's name (the module's, for a submodule)
    main = "mc.xalitoria.vote.paper.XaliVote"
    version = "1.0"                         // default: the project's version
    description = "..."                     // default: the project's description
    apiVersion = "1.21"
    author = "audizian"                     // or authors += "..."
    website = "https://xalitoria.com"
    prefix = "XaliVote"
    load = Load.POSTWORLD                   // STARTUP | POSTWORLD
    foliaSupported = true
    contributors += "..."; provides += "..."; bootstrapper = "..."; hasOpenClassloader = false
    serverDependencies {                    // and bootstrapDependencies { }
        register("NuVotifier") { load = RelativeLoad.BEFORE; required = true; joinClasspath = true }
    }
}

velocity {
    name = "XaliVote"
    id = "xalivote"                         // default: the name, lowercased
    main = "mc.xalitoria.vote.velocity.XaliVote"
    url = "https://xalitoria.com"
    author = "audizian"
    dependencies { register("nuvotifier") { required = true } }
}
```

Each platform gets its descriptor written into the jar's resources: `paper-plugin.yml` and `velocity-plugin.json` (tasks
`generatePaperPluginDescription` and `generateVelocityPluginDescription`).

`RelativeLoad.BEFORE` makes the dependency load before the plugin, `AFTER` makes it load after the plugin and `OMIT`
(the default) leaves the ordering out. A dependency is required and on the plugin's classpath unless `required` or `joinClasspath` say
otherwise.

Both blocks also take:

| Setting | Meaning |
|---|---|
| `relocateSources` | Also read sources from `kotlin`, `java`, `resources`, `test` and `test-resources` next to the build script (`paper/kotlin` and so on in a multiplatform project, one folder per target). **Off by default**, so a project keeps the standard `src/main/...` layout unless it asks. |
| `loader { }` | Options for the loader, see below. |
| `server { }` | The dev server, see [The dev server](#the-dev-server). |

### Loading libraries

Everything declared with **`api(...)`** is a library: the server downloads it when the plugin loads, and it stays out of
a shaded jar. `implementation(...)` is shaded as usual; the shadow plugin is not otherwise touched. Project dependencies
and files in `api` are not libraries, since there is nowhere to download them from.

```kotlin
dependencies {
    api(libs.kaml)                          // downloaded when the plugin loads
    implementation(project(":common"))      // shaded
}
```

When the **shadow plugin is applied** and `api(...)` declares at least one library, the plugin writes into the jar:

- `loader.json`, listing what to load, and
- a **loader class**, named in the descriptor (`loader:` in `paper-plugin.yml`, `main` in `velocity-plugin.json`).

Without the shadow plugin, or with no libraries, nothing is generated and the plugin loads as written. The libraries'
whole dependency tree is kept out of `shadowJar`. What the platform itself provides (Adventure, Gson, slf4j) is never
downloaded either.

#### loader.json

**File** `loader.json`

```json
{
  "main": "mc.xalitoria.vote.velocity.XaliVote",
  "repositories": { "MavenRepo": "https://maven-central.storage-download.googleapis.com/maven2/" },
  "dependencies": [ "com.charleskorn.kaml:kaml-jvm:0.104.0" ],
  "libraries": [ { "coordinates": "com.charleskorn.kaml:kaml-jvm:0.104.0", "sha256": "..." } ]
}
```

- `repositories`: the Maven repositories with a web address, declared by the project, its parents or the projects below
  it, that serve a library of the loader. Each library is asked of the repositories in their order (an HTTP `HEAD` for its
  `.pom`), as Gradle and the loaders do, and the first that has it is the one listed, so a plugin that only uses Maven
  Central lists only that. A library no repository answers for (one that is only in the local Maven repository) adds
  nothing; if a repository cannot be reached the build says so and keeps it. Maven Central is swapped for a mirror
  (`loader { centralProxy = false }` keeps it).
- `dependencies`: the `api(...)` libraries as resolved. Paper's own resolver reads this, downloads them with their
  dependencies, and shares them between plugins.
- `libraries`: those and everything they need, with checksums. Velocity cannot resolve anything itself, so its loader
  reads this. It is filled in only for a Velocity plugin.
- `main`: the Velocity plugin's real main class.

#### The loader class

By default the loader sits in the same package as the platform's `main` and is named after it with `Loader` added
(`mc.xalitoria.vote.velocity.XaliVote` gets `mc.xalitoria.vote.velocity.XaliVoteLoader`). The class is not generated source. It is a
precompiled Java class in this plugin (`xali-gradle/java`) whose name, and every reference to it, is rewritten into the
plugin's own. The jar therefore has its own copy and nothing depends on this plugin at run time.

```kotlin
paper {
    loader {
        enabled = true                      // false: no loader for this platform
        name = "Boot"                       // default: <Main>Loader
        packageName = "demo.boot"           // default: the main class's package
        className = "demo.MyLoader"         // Paper only: use a loader you wrote and generate none
        centralProxy = true
        exclude += "com.example"            // never list: group, group:name, either with a trailing *
    }
}
```

- **Paper**: the loader is a `PluginLoader` that reads `loader.json` and adds `dependencies` to the plugin's classpath.
  The plugin class is unchanged.
- **Velocity**: the loader is the plugin Velocity sees. Once the proxy initializes, it downloads each of `libraries` into
  the plugin's `libraries` folder (each is checked against its SHA-256 and fetched again if it does not match), adds
  them to the classpath with `PluginManager.addToClasspath` and then creates the real plugin. It has to wait for the
  event, because Velocity accepts classpath changes only for a plugin that has been created. The real plugin is a plain
  class:

  ```kotlin
  class XaliVote(
      server: ProxyServer, logger: Logger, dataDirectory: Path,
      plugin: Any,                          // the loader; register event listeners with it (optional parameter)
  ) : Runnable, AutoCloseable {             // run() once the proxy initialized, close() on shutdown (both optional)
      override fun run() { server.eventManager.register(plugin, this) }
      override fun close() {}
  }
  ```

  Since the plugin is created only after the libraries are in, the Kotlin standard library can be one of them.

The loaders target Java 25, as Paper 26 and Velocity 4 do.

## Usage

### The dev server

Every platform in use also gets the tasks to test the plugin on a server. The jar the project builds (`shadowJar` if the
shadow plugin is applied, else `jar`) is installed into the server's `plugins`, and the server is started.

| Task | Effect |
|---|---|
| `downloadServer` | Fetches the pinned server build into the server's folder. Skipped when it is already there; verified by its SHA-256. |
| `downloadServerPlugins` | Fetches the plugins listed in `server { }` into `plugins`. |
| `installPlugin` | Copies the jar into `plugins`, replacing earlier builds of the same plugin. The jar is written under a temporary name and moved into place, so a server that is still running keeps reading the old file. |
| `runServer` / `runProxy` | Runs all of the above, then starts a Paper or Folia server (`runServer`) or a Velocity proxy (`runProxy`) from that folder. |

A project that hosts several plugins (both blocks in one project, or a multiplatform project) has the platform in the
names: `installPaperPlugin`, `runVelocityProxy`.

**File** `build.gradle.kts`

```kotlin
paper {
    server {
        directory = "run"                   // default: `run` in the project that builds the plugin; anything file(...) accepts
        software = Software.FOLIA           // PAPER (default), FOLIA; Velocity's block is always VELOCITY
        memory = "2G"                       // default 2G, 512M for Velocity
        hotSwap = true                      // JetBrains Runtime with enhanced class redefinition + a debug port; never for Velocity
        debugPort = 5005
        javaVersion = 25
        arguments = listOf("--nogui")
        acceptEula = true                   // writes eula.txt
        plugin("PlaceholderAPI.jar", "https://...")   // fetched into plugins by downloadServerPlugins
    }
}
```

The server build is pinned by checksum in the `Software` enum. To run another one, give all of `version`, `build` and
`sha256` (the download is `fill-data.papermc.io/v1/objects/<sha256>/<software>-<version>-<build>.jar`). Projects that
point `directory` at the same folder share the server: each installs its own jar there, and whatever was installed
before stays. Plugins that cannot be downloaded without an account are put in `plugins` by hand.

> [!NOTE]
> The root build points `chat`, `friends`, `menu`, `redeem` and `refer` at one shared server, see the
> [root README](../README.md#dev-servers).

## Troubleshooting

### `kotlin.version is ... in gradle.properties but the catalog's kotlin is ...`

`kotlin.version` feeds the plugin versions in `settings.gradle.kts`, which cannot read the catalog, so the repository's
`gradle.properties` and the catalog's `kotlin` have to be equal. Change both.

### `Jar tasks write the same file`

Two jar tasks would produce one file name, and the second would overwrite the first. The message names the tasks. Give one
of them a classifier or a different project part, see [Jar names](#jar-names).

### A module cannot find the plugin or the catalog on its own

A module outside the workspace reads both from `maven.xali.host` once they are published there, and from the local Maven repository
until then. Run `./gradlew publishToMavenLocal` in `xali-gradle` first.

### `Could not find ...` for a library that another repository serves

The repositories answer only for their groups, see [Repositories](#repositories). Add the group to the repository's filter (or the
repository, with a filter, to the module's build script).

### The Velocity plugin fails with "Can't create plugin"

Velocity needs an `@Inject` constructor or a loader. A plugin without any `api(...)` library gets no loader, and a plain
class without `@Inject` cannot be created. Declare at least one library with `api(...)` (the Kotlin standard library
will do) with the shadow plugin applied, so the loader is generated.

### A library is missing at run time

It was declared with `implementation(...)` in a project that does not shade it, or it is a project dependency declared
with `api(...)`, which is never a library. Declare external libraries with `api(...)` and project dependencies with
`implementation(...)`.

### Two projects collide as `net.xalitoria:api`

Gradle identifies projects by `group:name`, so two submodules named `api` need different groups or one stands in for the
other on a classpath. The `subprojects { group = ... }` block of each plugin names the group for the package of the part (`net.xalitoria.chat` for `api`,
`com.xalitoria.chat` for `common`, `mc.xalitoria.chat.paper` for `paper`, `mc.xalitoria.chat.velocity` for `velocity`); a new module should do the same.

## Development

The plugin is Kotlin in `kotlin/mc/xalitoria/gradle` and two Java loaders in `java/mc/xalitoria/gradle/loader`. Its tests are in
`test/` (`./gradlew -p xali-gradle test` from the workspace root); they only cover the pure rules. Check the rest of a change by
building a module that uses it (`./gradlew :chat:paper:shadowJar`, then unzip the jar and read `paper-plugin.yml` and
`loader.json`) and with a dev server (`runServer`).

| Test | What it pins |
|---|---|
| `RepositoryProbeTest` | Which repositories `loader.json` lists: the first that has a module, none that Gradle's content filter would not ask, one that did not answer 404 or 410 kept, and what each repository helper serves. |

| File | Role |
|---|---|
| `libs.versions.toml` | The version catalog: every dependency and plugin version. Published as `xali-catalog`. |
| `Conventions.kt` | The conventions plugin, the jar names and the `sibling` helper. |
| `Repositories.kt` | The repository helpers (`mavenXalitoria()`, `reposilite(project, url)` and the rest) that build scripts import from `mc.xalitoria.gradle.repo`, each with the groups it serves (`Serves`, which the loader's repository list reads back). |
| `xali-gradle/kotlin/.../MinecraftPlugin.kt` | The plugin: registers the blocks and wires the tasks. |
| `Extensions.kt` | The DSL: `paper { }`, `velocity { }`, dependencies and loader options. |
| `Bundles.kt` | Which projects form a plugin and where their sources, resources and `api` dependencies are (a plain JVM project, or a multiplatform one). |
| `Descriptors.kt` | The text of `paper-plugin.yml` and `velocity-plugin.json`. |
| `Libraries.kt` | Resolving the `api(...)` libraries, with checksums and exclusions. |
| `RepositoryProbe.kt` | Which repositories serve a library: an HTTP `HEAD` of each module's pom, the first repository in order that Gradle would have asked wins, and one that did not answer with a 404 is kept. Fills `repositories` of `loader.json`. |
| `Tasks.kt` | Writing files into the jar, renaming the loader classes into the plugin's package (ASM), and `checkNotPublished`. |
| `Server.kt` | The dev server tasks and the pinned server builds. |
| `xali-gradle/java/.../loader` | The precompiled `PaperLoader` and `VelocityLoader`. |

```console
user $ ./gradlew build
user $ ./gradlew publishToMavenLocal
```

The plugin is compiled before the main build starts, so a change to it takes effect on the next Gradle invocation. Its
own build reads its Kotlin and shadow versions from `libs.versions.toml`, like every other module.

**Releasing a version**

1. Raise `version` in `build.gradle.kts` only when the plugin's own package changed, and the `minecraft` plugin version in
   `libs.versions.toml`, and the `useVersion` and `xali-catalog` lines of every repository's `settings.gradle.kts`, to match.
2. Run `./gradlew publishToMavenLocal`. `./gradlew publish` uploads the plugins and the catalog to `maven.xali.host/releases` (credentials
   as for the libraries, see [Publishing](#publishing)); nothing runs it by itself, and it has no check for a version that is already
   there, so look first (`curl -I https://maven.xali.host/releases/mc/xalitoria/xali-catalog/<version>/xali-catalog-<version>.pom`). Until it is
   done a module built on its own reads them from the local Maven repository; after it, a clone of one repository builds with no setup.
3. The catalog holds the pins of the published Xali libraries (`xalicraft-util`, `xalicraft-color`, `xali-chat-api`,
   `xali-menu-api`). Raise one only after that library is on `maven.xali.host`, see the
   [root README](../README.md#releasing).

**Changing the Kotlin or Paper version**

Change `kotlin` in `libs.versions.toml` and `kotlin.version` in every repository's `gradle.properties` together; the build
fails when they differ. `minecraft` is `26.x.build.+`, the stable Paper API line: a pre-release resolves a different
Adventure and compiles fine, then fails at run time. Folia has its own entry (`folia`), pinned to the newest build it
publishes. Run one build without `--offline` to fetch a new version.

## See also

- [Root README](../README.md) — modules, source layout and dev servers

## External resources

- [Gradle: Writing custom plugins](https://docs.gradle.org/current/userguide/custom_plugins.html)
- [Paper plugin.yml](https://docs.papermc.io/paper/dev/getting-started/paper-plugins/) — the descriptor format
- [Velocity plugin.json](https://docs.papermc.io/velocity/dev/creating-your-first-plugin) — the proxy's descriptor

## License

Copyright (C) 2026 Xalitoria. Licensed under the **GNU Lesser General Public License v3.0 or later** (`LGPL-3.0-or-later`), see [`LICENSE`](LICENSE).
