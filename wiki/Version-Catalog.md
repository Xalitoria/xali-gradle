# Version Catalog

`xali-gradle` maintains [`libs.versions.toml`](https://github.com/Xalitoria/xali-gradle/blob/main/libs.versions.toml) as the single source of truth for every dependency, plugin, and bundle version across the Xali ecosystem. It is published alongside the Gradle plugins as **`mc.xalitoria:xali-catalog`**.

## Consuming the Catalog

- **Standalone repository**: declared in `settings.gradle.kts` under `dependencyResolutionManagement.versionCatalogs`:

  ```kotlin
  versionCatalogs {
      create("libs") {
          from("mc.xalitoria:xali-catalog:0.4.5")
      }
  }
  ```

- **Multi-repo workspace**: the root `settings.gradle.kts` reads the file directly with `from(files("xali-gradle/libs.versions.toml"))`, so catalog edits take effect immediately without publishing.

Use entries through the generated `libs` accessor in any `build.gradle.kts`:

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
| `libs.plugins.minecraft` | `mc.xalitoria.minecraft` | `0.4.5` |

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

- Individual libraries: `adventure-api`, `adventure-nbt`, `minimessage`, `minimessage-plain`, `minimessage-legacy`, `minimessage-gson` (`5.2.0`), plus `adventure-kotlin` (`adventure-extra-kotlin` `4.26.1`, as there is no 5.x release).
- Bundle: **`libs.bundles.adventure`** includes all seven entries.

### Database & Exposed

- **Exposed (`1.6.1`)**: `exposed-core`, `exposed-dao`, `exposed-jdbc`, `exposed-kotlin-datetime`, `exposed-migration-jdbc`.
  - Bundle: **`libs.bundles.exposed`** includes all five entries.
- **Connection pool & JDBC drivers**: `hikaricp` (`7.1.0`), `mariadb` (`4.0.0`), `mysql` (`26.10.0`), `sqlite` (`3.54.1.0`).
  - Bundle: **`libs.bundles.database`** includes all four entries.

### Third-Party Minecraft Plugin APIs

Soft and hard compile-time integrations pinned in the catalog:

- **Permissions, Economy, Placeholders**: `luckperms-api`, `vault`, `vaultunlocked`, `placeholderapi`, `essentialsx`, `essentialsx-providers`, `cmi-api`, `plan`.
- **Packets, Cosmetics, Items, Holograms**: `packetevents`, `protocollib`, `nbtapi`, `nexo`, `itemsadder`, `skinsrestorer`, `headdatabase`, `decentholograms`, `holographicdisplays-api`.
- **Vanish, Voting, Skyblock, Discord**: `vanish-api` (SuperVanish), `premiumvanish-api`, `nuvotifier-universal`, `nuvotifier-velocity`, `superiorskyblock-api`, `discordsrv` (`3.0.0-SNAPSHOT` — built locally into `~/.m2` since Ascension has no public Maven repo).

### Xali Libraries & Plugin APIs

All Xali artifacts are published to `https://maven.xali.host/releases` and pinned in `libs.versions.toml`:

- **Core libraries (`util`)**: `xalicraft-color`, `xalicraft-util-common`, `xalicraft-util-paper`, `xalicraft-util-velocity`, `xalicraft-link`, `xalicraft-database`, `xalicraft-redis`.
- **Plugin APIs**: `xali-chat-api`, `xali-crates-api`, `xali-friends-api`, `xali-menu-api`, `xali-playtime-api`, `xali-redeem-api`, `xali-refer-api`, `xali-staff-api`.

> [!NOTE]
> Inside the `xali` workspace (`xali.workspace=true`), `mc.xalitoria.conventions` automatically substitutes these coordinates with the checked-out sibling Gradle projects on compile and test runtime classpaths (`LIVE_MODULES`), so changes in `util` or plugin APIs are immediately visible without publishing.

## Exact Version Pin Rules

1. **Never use dynamic versions (`+` or `latest.release`)**: dynamic ranges make builds non-reproducible across machines and invalidate Gradle's configuration cache. Every catalog entry must carry an exact version.
2. **Keep `kotlin` and `kotlin.version` synchronized**: whenever `kotlin` changes in `libs.versions.toml`, update `kotlin.version` in every repository's `gradle.properties` to match. `mc.xalitoria.conventions` fails the build if they differ.
3. **Pin stable Paper builds**: `minecraft` tracks Paper's stable `26.x.build.<n>-stable` builds. Pre-release snapshots can pull a mismatched Adventure version that compiles cleanly yet fails at runtime. Folia tracks its own `folia` entry separately.
4. **Raise Xali library pins only after release**: never bump `xalicraft-*` or `xali-*-api` in `libs.versions.toml` until that version is published on `https://maven.xali.host/releases`, or standalone builds will fail to resolve it.
5. **No `~/.m2`-only third-party dependencies**: the only intentional local-only exception is `com.discordsrv:discordsrv-api`. Every other dependency must come from a content-filtered public repository configured in `mc.xalitoria.conventions` or the module's own build script.

## Releasing a New Catalog Version

Follow this sequence when releasing a new version of `xali-gradle` and `xali-catalog`:

1. **Bump versions**:
   - Raise `version` in [`build.gradle.kts`](https://github.com/Xalitoria/xali-gradle/blob/main/build.gradle.kts) (for plugin or catalog releases).
   - Update `minecraft = { id = "mc.xalitoria.minecraft", version = "<version>" }` in [`libs.versions.toml`](https://github.com/Xalitoria/xali-gradle/blob/main/libs.versions.toml) to match.
2. **Verify the version is not already published** (remember `xali-gradle` does not run `checkNotPublished` on itself):

   ```console
   user $ curl -I https://maven.xali.host/releases/mc/xalitoria/xali-catalog/<version>/xali-catalog-<version>.pom
   ```

   Confirm the server answers `404 Not Found`.
3. **Build, test, and install locally**:

   ```console
   user $ cd xali-gradle
   user $ ./gradlew test publishToMavenLocal
   ```

4. **Publish to `maven.xali.host/releases`** (when ready to release):

   ```console
   user $ export MAVEN_USER="your-user"
   user $ export MAVEN_TOKEN="your-token"
   user $ ./gradlew publish
   ```

5. **Update standalone consumers**: bump the `useVersion("<version>")` and `from("mc.xalitoria:xali-catalog:<version>")` lines in `settings.gradle.kts` across repositories (or update the shared workspace template and sync).
