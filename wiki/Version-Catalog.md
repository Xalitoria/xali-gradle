# Version Catalog

A Gradle version catalog centralizes dependency coordinates and versions in one file so build scripts reference `libs.folia.api` instead of raw `"group:artifact:version"` strings.

`xali-gradle` maintains [`libs.versions.toml`](https://github.com/Xalitoria/xali-gradle/blob/main/libs.versions.toml) and publishes it as **`mc.xalitoria:xali-catalog`**.

## Consuming the Catalog

Declare `xali-catalog` in **`settings.gradle.kts`** (see [Installation](Installation) for the full file):

```kotlin
dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from("mc.xalitoria:xali-catalog:0.4.6")
        }
    }
}
```

Reference entries and bundles through `libs` in **`build.gradle.kts`**:

```kotlin
plugins {
    alias(libs.plugins.shadow)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(libs.kotlinx.coroutines)
    api(libs.bundles.exposed)
    api(libs.xalicraft.util.paper)
    compileOnly(libs.folia.api)
}
```

## Catalog Groups

### Plugins (`[plugins]`)

| Alias | Plugin ID | Current Version |
|---|---|---|
| `libs.plugins.shadow` | `com.gradleup.shadow` | `9.6.1` |
| `libs.plugins.kotlin.jvm` | `org.jetbrains.kotlin.jvm` | `2.4.21` |
| `libs.plugins.kotlin.serialization` | `org.jetbrains.kotlin.plugin.serialization` | `2.4.21` |
| `libs.plugins.kotlin.multiplatform` | `org.jetbrains.kotlin.multiplatform` | `2.4.21` |
| `libs.plugins.ksp` | `com.google.devtools.ksp` | `2.3.13` |
| `libs.plugins.minecraft` | `mc.xalitoria.minecraft` | `0.4.6` |

### Kotlin, Serialization, HTTP, and Config

- **Kotlinx**: `kotlinx-coroutines` (`1.11.0`), `kotlinx-serialization` (JSON), `kotlinx-serialization-core`, `kotlinx-serialization-cbor`, `kotlinx-serialization-hocon` (`1.13.0`), `kotlinx-datetime` (`0.8.0-0.6.x-compat`).
- **Ktor server (`3.6.1`)**: `ktor-server-core`, `ktor-server-cio`, `ktor-server-content-negotiation`, `ktor-serialization-json`.
- **Jackson (`2.22.4`)**: `jackson-core`, `jackson-kotlin`, `jackson-yaml`.
- **Utilities**: `kaml` (`0.104.0`), `jedis` (`8.0.2`), `mixbox` (`2.0.0`), `zxcvbn` (`1.9.0`), `zxing` (`3.5.3`), `asm-commons` (`9.11.1`).

### Platforms (`Paper`, `Folia`, `Velocity`)

| Alias | Coordinates | Current Version |
|---|---|---|
| `libs.paper.api` | `io.papermc.paper:paper-api` | `26.3.build.273-stable` |
| `libs.folia.api` | `dev.folia:folia-api` | `26.3.build.6-alpha` |
| `libs.velocity.api` | `com.velocitypowered:velocity-api` | `4.3.1` |

### Adventure (`5.2.0`)

- Libraries: `adventure-api`, `adventure-nbt`, `minimessage`, `minimessage-plain`, `minimessage-legacy`, `minimessage-gson` (`5.2.0`), plus `adventure-kotlin` (`adventure-extra-kotlin` `4.26.1`; no 5.x release exists).
- Bundle: **`libs.bundles.adventure`** includes all seven entries.

### Database and Exposed

- **Exposed (`1.6.1`)**: `exposed-core`, `exposed-dao`, `exposed-jdbc`, `exposed-kotlin-datetime`, `exposed-migration-jdbc`.
  - Bundle: **`libs.bundles.exposed`** includes all five entries.
- **Connection pool and JDBC drivers**: `hikaricp` (`7.1.0`), `mariadb` (`4.0.0`), `mysql` (`26.10.0`), `sqlite` (`3.54.1.0`).
  - Bundle: **`libs.bundles.database`** includes all four entries.

### Third-Party Minecraft Plugin APIs

Compile-time hooks for Minecraft plugins:

- **Permissions, Economy, Placeholders**: `luckperms-api`, `vault`, `vaultunlocked`, `placeholderapi`, `essentialsx`, `essentialsx-providers`, `cmi-api`, `plan`.
- **Packets, Cosmetics, Items, Holograms**: `packetevents`, `protocollib`, `nbtapi`, `nexo`, `itemsadder`, `skinsrestorer`, `headdatabase`, `decentholograms`, `holographicdisplays-api`.
- **Vanish, Voting, Skyblock, Discord**: `vanish-api` (SuperVanish), `premiumvanish-api`, `nuvotifier-universal`, `nuvotifier-velocity`, `superiorskyblock-api`, `discordsrv` (`3.0.0-SNAPSHOT` — built locally into `~/.m2` because Ascension has no public Maven repository).

### Xali Libraries and Plugin APIs

Published to `https://maven.xali.host/releases` and pinned in `libs.versions.toml`:

- **Core libraries**: `xalicraft-color`, `xalicraft-util-common`, `xalicraft-util-paper`, `xalicraft-util-velocity`, `xalicraft-link`, `xalicraft-database`, `xalicraft-redis`.
- **Plugin APIs**: `xali-chat-api`, `xali-crates-api`, `xali-friends-api`, `xali-menu-api`, `xali-playtime-api`, `xali-redeem-api`, `xali-refer-api`.

## Exact Version Pin Rules

1. **No dynamic versions (`+` or `latest.release`)**: dynamic ranges make builds non-reproducible and invalidate Gradle's configuration cache. Every catalog entry specifies an exact version.
2. **Synchronize `kotlin` and `kotlin.version`**: when `kotlin` changes in `libs.versions.toml`, update `kotlin.version` in `gradle.properties` to match; `mc.xalitoria.conventions` fails the build otherwise.
3. **Pin stable Paper builds**: `minecraft` tracks Paper's `26.x.build.<n>-stable` builds because pre-release snapshots can pull a mismatched Adventure version that compiles cleanly yet fails at runtime. Folia tracks `folia` separately.
4. **Raise Xali pins only after publishing**: update `xalicraft-*` or `xali-*-api` in `libs.versions.toml` only after the release is live on `https://maven.xali.host/releases`.
5. **No `~/.m2`-only third-party dependencies**: the sole local-only exception is `com.discordsrv:discordsrv-api`. All other dependencies must resolve from a content-filtered public repository (see [Plugin DSL](Plugin-DSL#content-filtered-repositories)).

## Releasing a New Catalog Version

1. Update `version` in [`build.gradle.kts`](https://github.com/Xalitoria/xali-gradle/blob/main/build.gradle.kts) and `minecraft = { id = "mc.xalitoria.minecraft", version = "<version>" }` in [`libs.versions.toml`](https://github.com/Xalitoria/xali-gradle/blob/main/libs.versions.toml) to match.
2. Confirm the version is not yet published (`xali-gradle` does not run `checkNotPublished` on itself):

```console
user $ curl -I https://maven.xali.host/releases/mc/xalitoria/xali-catalog/<version>/xali-catalog-<version>.pom
```

Verify the response is `404 Not Found`.

3. Test and install locally:

```console
user $ cd xali-gradle
user $ ./gradlew test publishToMavenLocal
```

4. Publish to `maven.xali.host/releases`:

```console
user $ export MAVEN_USER="your-user"
user $ export MAVEN_TOKEN="your-token"
user $ ./gradlew publish
```

5. Bump the version in each consuming repository's **`settings.gradle.kts`**:

```kotlin
if (requested.id.id.startsWith("mc.xalitoria.")) useVersion("<version>")
// and
from("mc.xalitoria:xali-catalog:<version>")
```
