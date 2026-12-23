# xali-gradle

**xali-gradle** is a Gradle build plugin and shared version catalog (`gradle/libs.versions.toml`) for Paper, Folia, and Velocity Kotlin projects. It generates plugin descriptors, configures runtime library downloading, sets up Kotlin/Java toolchains and Maven publishing, and launches local Paper, Folia, and Velocity dev servers.

**AI assistance:** We use AI to help write code, tests, and docs. A human carefully reviews and tests everything before release.

> [!WARNING]
> **0.x.x — Early Development:** `xali-gradle` is on `0.5.0` and in active development. DSL options, Gradle tasks, and version catalog entries can change between minor updates without compatibility shims. Pin an exact version in standalone repos and check the release notes or commit log before updating.

## Documentation

Read the full guides on the **[Xalitoria Wiki](https://wiki.xalitoria.com/xali-gradle/)**, or browse the Markdown sources in [`wiki/`](wiki/):

- [Home](wiki/Home.md) — overview and quick start
- [Installation](wiki/Installation.md) — applying `mc.xalitoria.minecraft`, `mc.xalitoria.conventions`, and the catalog
- [Plugin DSL](wiki/Plugin-DSL.md) — `paper { }`, `velocity { }`, dependencies, and runtime library loaders
- [Dev Servers and Publishing](wiki/Dev-Servers-and-Publishing.md) — `runServer`, `runFolia`, `runVelocity`, hot swap, and Maven publishing
- [Version Catalog](wiki/Version-Catalog.md) — shared dependency pins in `gradle/libs.versions.toml`
- [Troubleshooting](wiki/Troubleshooting.md) — common Gradle, toolchain, and version-mismatch fixes

## What It Provides

- **`mc.xalitoria.minecraft`:** generates `paper-plugin.yml` and `velocity-plugin.json`, builds runtime library loaders (`api(...)` dependencies), and registers local dev-server tasks.
- **`mc.xalitoria.conventions`:** configures Kotlin `2.5.0`, Java toolchains, JUnit 5, Maven repositories, sources jars, and safe overwrite-protected publishing.
- **Version catalog (`gradle/libs.versions.toml`):** centralizes pinned versions for Paper/Folia, Velocity, `util`, Kotlin, Exposed, Jedis, and testing tools.

## Requirements

- **Gradle:** `9.9.4` (via wrapper)
- **Java:** `25` (Gradle daemon JVM)
- **Kotlin:** `2.5.0`

## Testing

From the workspace root:

```console
user $ ./gradlew -p xali-gradle check
```

## License

Copyright (C) 2026 Xalitoria. Licensed under the **Mozilla Public License Version 2.0** (`MPL-2.0`), see [`LICENSE`](LICENSE).
