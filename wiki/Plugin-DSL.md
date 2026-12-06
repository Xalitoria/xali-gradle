# Plugin DSL & Examples

Usage examples for `mc.xalitoria.conventions` and `mc.xalitoria.minecraft`.

## Multi-platform plugin module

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
    load = Load.POSTWORLD
    foliaSupported = true
    relocateSources = true
    serverDependencies {
        register("PlaceholderAPI") { load = RelativeLoad.BEFORE; required = false }
    }
}

velocity {
    name = "XaliExample"
    id = "xaliexample"
    main = "mc.xalitoria.example.velocity.XaliExample"
    relocateSources = true
}
```

## Runtime libraries vs shaded code

In a platform subproject (`paper/build.gradle.kts` or `velocity/build.gradle.kts`), declare libraries the server should download with `api(...)` and project modules to shade with `implementation(...)`:

```kotlin
import mc.xalitoria.gradle.sibling

plugins {
    kotlin("plugin.serialization")
    alias(libs.plugins.shadow)
}

dependencies {
    implementation(sibling("common"))
    api(libs.xalicraft.util.paper)
    compileOnly(libs.folia.api)
}
```

## Adding a content-filtered repository

```kotlin
import mc.xalitoria.gradle.repo.mavenNexo

repositories {
    mavenNexo()
    maven("https://repo.example.com/releases") {
        content { includeGroupAndSubgroups("com.example") }
    }
}
```
