# Version Catalog

A Gradle **version catalog** stores every library name and version in one shared file. Instead of typing long `"group:artifact:version"` strings everywhere, build scripts just write `libs.folia.api`.

`xali-gradle` maintains [`gradle/libs.versions.toml`](https://github.com/Xalitoria/xali-gradle/blob/main/gradle/libs.versions.toml) and publishes it as **`mc.xalitoria:xali-catalog`**.

## Consuming the Catalog

Declare `xali-catalog` once in your settings file (see [Installation](Installation) for the full example):

**File:** `settings.gradle.kts`
```kotlin
dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from("mc.xalitoria:xali-catalog:0.6.0")
        }
    }
}
```

In Kotlin build scripts, Gradle automatically turns dashes (`-`) in `libs.versions.toml` into dots (`.`). For example:

- `folia-api` becomes `libs.folia.api`
- `xali-menu-api` becomes `libs.xali.menu.api`
- `kotlin-serialization` (under `[plugins]`) becomes `libs.plugins.kotlin.serialization`

Pair each catalog entry with the matching repository helper from `mc.xalitoria.gradle.repo` (for example, `mavenPaperMC()` for `libs.folia.api`):

**File:** `build.gradle.kts`
```kotlin
import mc.xalitoria.gradle.repo.mavenPaperMC

plugins {
    alias(libs.plugins.shadow)
    alias(libs.plugins.kotlin.serialization)
}

repositories {
    mavenPaperMC()
}

dependencies {
    api(libs.kotlinx.coroutines)
    api(libs.bundles.exposed)
    api(libs.xali.util.paper)
    compileOnly(libs.folia.api)
}
```

## Catalog Groups

### Plugins (`[plugins]`)

| Alias | Plugin ID | Current Version |
|---|---|---|
| `libs.plugins.shadow` | `com.gradleup.shadow` | `9.6.1` |
| `libs.plugins.kotlin.jvm` | `org.jetbrains.kotlin.jvm` | `2.5.0` |
| `libs.plugins.kotlin.serialization` | `org.jetbrains.kotlin.plugin.serialization` | `2.5.0` |
| `libs.plugins.kotlin.multiplatform` | `org.jetbrains.kotlin.multiplatform` | `2.5.0` |
| `libs.plugins.ksp` | `com.google.devtools.ksp` | `2.3.15` |
| `libs.plugins.minecraft` | `mc.xalitoria.minecraft` | `0.6.0` |

### Kotlin, Serialization, HTTP, and Utilities

- **Gradle build plugins and bytecode**: `kotlin-gradle-plugin` (`2.5.0`), `shadow-gradle-plugin` (`9.6.1`), `asm-commons` (`9.11.1`).
- **Kotlinx**: `kotlinx-coroutines` (`1.11.0`), `kotlinx-serialization` (JSON), `kotlinx-serialization-core`, `kotlinx-serialization-cbor`, `kotlinx-serialization-hocon` (`1.13.0`), `kotlinx-datetime` (`0.8.0-0.6.x-compat`).
- **Ktor server (`3.6.2`)**: `ktor-server-core`, `ktor-server-cio`, `ktor-server-content-negotiation`, `ktor-serialization-json`.
- **Jackson (`2.23.0`)**: `jackson-core`, `jackson-kotlin`, `jackson-yaml`.
- **Logging and utilities**: `slf4j-api` (`2.0.20`), `kaml` (`0.104.0`), `jedis` (`8.1.0`), `mixbox` (`2.0.0`), `zxcvbn` (`1.9.0`), `zxing` (`3.5.4`).

### Platforms (`Paper`, `Folia`, `Velocity`)

| Alias | Coordinates | Current Version |
|---|---|---|
| `libs.paper.api` | `io.papermc.paper:paper-api` | `26.3.build.277-stable` |
| `libs.folia.api` | `dev.folia:folia-api` | `26.3.build.31-stable` |
| `libs.velocity.api` | `com.velocitypowered:velocity-api` | `4.4.1` |

### Adventure (`5.2.0`)

- Libraries: `adventure-api`, `adventure-nbt`, `minimessage`, `minimessage-plain`, `minimessage-legacy`, `minimessage-gson` (`5.2.0`), plus `adventure-kotlin` (`adventure-extra-kotlin` `4.26.1`; no 5.x release exists).
- Bundle: **`libs.bundles.adventure`** includes all seven libraries.

### Database and Exposed

- **Exposed (`1.6.1`)**: `exposed-core`, `exposed-dao`, `exposed-jdbc`, `exposed-kotlin-datetime`, `exposed-migration-jdbc`.
  - Bundle: **`libs.bundles.exposed`** includes all five entries.
- **Connection pool and JDBC drivers**: `hikaricp` (`7.1.0`), `mariadb` (`4.0.0`), `mysql` (`26.10.0`), `postgresql` (`42.7.15`), `sqlite` (`3.55.0.0`).
  - Bundle: **`libs.bundles.database`** includes all five entries.

### Third-Party Minecraft Plugin APIs

Compile-time hooks for Minecraft plugins (add as `compileOnly(...)` alongside their repository helper from `mc.xalitoria.gradle.repo`):

- **Permissions, Economy, Placeholders, Analytics**: `luckperms-api` (`5.5`), `vault` (`1.7.1`), `vaultunlocked` (`2.21`), `placeholderapi` (`2.12.3`), `essentialsx` (`2.21.2`), `essentialsx-providers` (`2.21.2`), `cmi-api` (`9.8.6.4`), `plan` (`5.9.3945`).
- **Packets, Protocol, Bedrock, Regions**: `packetevents` (`2.15.1`), `protocollib` (`5.5.0-SNAPSHOT`), `viaversion-api` (`5.13.2`), `floodgate-api` (`2.2.5-SNAPSHOT`), `geyser-api` (`2.12.2-SNAPSHOT`), `worldguard-bukkit` (`7.0.21`).
- **Items, Cosmetics, Holograms**: `nbtapi` (`2.16.2`), `nexo` (`1.31.0`), `itemsadder` (`3.6.1`), `skinsrestorer` (`15.12.6`), `headdatabase` (`1.3.2`), `decentholograms` (`2.10.2`), `holographicdisplays-api` (`3.0.5`).
- **Vanish, Voting, Skyblock, Discord**: `vanish-api` (`6.2.18-3`, SuperVanish), `premiumvanish-api` (`2.9.18-2`), `nuvotifier-universal` (`2.7.1`), `nuvotifier-velocity` (`2.7.1`), `superiorskyblock-api` (`2026.3`), `discordsrv` (`3.0.0-SNAPSHOT` — built locally into `~/.m2` because DiscordSRV Ascension has no public Maven repo yet).

### Xali Libraries and Plugin APIs

Published to `https://maven.xali.host/releases` and pinned in `libs.versions.toml`:

- **XaliUtil libraries**: `xali-util-color` (`0.4.0`), `xali-util-strings` (`0.2.0`), `xali-util-common` (`0.14.0`), `xali-util-paper` (`0.14.0`), `xali-util-velocity` (`0.14.0`), `xali-util-link` (`0.2.0`), `xali-util-database` (`0.3.0`), `xali-util-redis` (`0.1.3`).
- **Xali plugin APIs**: `xali-anticheat-api` (`0.2.1`), `xali-auctions-api` (`0.3.2`), `xali-chat-api` (`1.9.1`), `xali-crates-api` (`0.10.2`), `xali-eco-api` (`0.5.2`), `xali-friends-api` (`0.8.1`), `xali-menu-api` (`0.15.1`), `xali-playtime-api` (`0.4.4`), `xali-redeem-api` (`0.7.3`), `xali-refer-api` (`0.7.4`), `xali-staff-api` (`0.3.4`), `xali-tags-api` (`0.2.5`).

## Exact Version Pin Rules

1. **No dynamic versions (`+` or `latest.release`)**: changing ranges break repeatable builds and slow down Gradle's configuration cache. Every catalog entry pins an exact version.
2. **Keep `kotlin` and `kotlin.version` in sync**: whenever `kotlin` changes in `libs.versions.toml`, update `kotlin.version` in `gradle.properties` to match. `mc.xalitoria.conventions` fails the build if they drift apart.
3. **Pin stable Paper builds**: `minecraft` tracks Paper's `26.x.build.<n>-stable` builds because snapshot builds can pull a mismatched Adventure version that compiles fine yet fails on a real server. Folia pins `folia` separately.
4. **Raise Xali pins only after publishing**: update `xali-util-*` or `xali-*-api` in `libs.versions.toml` only after the new jar is live on `https://maven.xali.host/releases`.
5. **No `~/.m2`-only third-party dependencies**: `com.discordsrv:discordsrv-api` is the only local-only exception. Everything else must resolve from a content-filtered public repository (see [Plugin DSL](Plugin-DSL#content-filtered-repositories)).

## Releasing a New Catalog Version

1. Set the new `version` in [`build.gradle.kts`](https://github.com/Xalitoria/xali-gradle/blob/main/build.gradle.kts) and update `minecraft = { id = "mc.xalitoria.minecraft", version = "<version>" }` in [`gradle/libs.versions.toml`](https://github.com/Xalitoria/xali-gradle/blob/main/gradle/libs.versions.toml) to match.

2. Check that the version is not already published (`xali-gradle` does not run `checkNotPublished` on itself):

   ```bash
   curl -I https://maven.xali.host/releases/mc/xalitoria/xali-catalog/<version>/xali-catalog-<version>.pom
   ```

   Make sure the server replies with `404 Not Found`.

3. Run tests and install locally:

   ```bash
   cd xali-gradle
   ./gradlew test publishToMavenLocal
   ```

4. Publish to `maven.xali.host/releases`:

   ```bash
   export MAVEN_USER="your-user"
   export MAVEN_TOKEN="your-token"
   ./gradlew publish
   ```

5. Update the version in every consuming project's settings file.

   **File:** `settings.gradle.kts`
   ```kotlin
   if (requested.id.id.startsWith("mc.xalitoria.")) useVersion("<version>")
   // and
   from("mc.xalitoria:xali-catalog:<version>")
   ```

## See Also

- [Installation](Installation) — declaring `xali-catalog` in `settings.gradle.kts`.
- [Plugin DSL](Plugin-DSL) — repository helpers matching each catalog entry.
- [Dev Servers and Publishing](Dev-Servers-and-Publishing) — Maven publishing and `checkNotPublished`.
- [Troubleshooting](Troubleshooting) — fixing `kotlin.version` mismatch and missing dependencies.
