plugins {
    `java-gradle-plugin`
    `version-catalog`
    `maven-publish`
    alias(libs.plugins.kotlin.jvm)
}

group = "mc.xalitoria"
version = "0.5.0"

dependencies {
    // Renames the loader classes into the plugin's own package.
    implementation(libs.asm.commons)

    // Visible at runtime through the build's own plugin classpath, where the modules apply these.
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.shadow.gradle.plugin)

    // The loaders are plain Java compiled here and copied into plugins; they only need the platform APIs to compile.
    compileOnly(libs.paper.api)
    compileOnly(libs.velocity.api)

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

kotlin {
    jvmToolchain(25)
    sourceSets.main {
        kotlin.srcDirs("kotlin")
        resources.srcDirs("resources")
    }
    sourceSets.test {
        kotlin.srcDirs("test")
    }
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
    sourceSets.main {
        java.srcDirs("java")
    }
}

gradlePlugin {
    plugins {
        create("conventions") {
            id = "mc.xalitoria.conventions"
            implementationClass = "mc.xalitoria.gradle.Conventions"
        }
        create("minecraft") {
            id = "mc.xalitoria.minecraft"
            implementationClass = "mc.xalitoria.gradle.MinecraftPlugin"
        }
    }
}

// The version catalog every Xali repository reads, published next to the plugin: `libs` in the workspace is the file itself.
catalog {
    versionCatalog {
        from(files("gradle/libs.versions.toml"))
    }
}

tasks.jar {
    from("LICENSE") {
        into("META-INF")
    }
}

publishing {
    // `./gradlew publish` uploads the plugins, their markers and the catalog, so a clone of one repository builds with no setup.
    // Nothing runs it by itself. Check first that the version is not on the server yet: a release can be overwritten there, and
    // servers keep what they downloaded.
    repositories {
        maven("https://maven.xali.host/releases") {
            name = "xali"
            credentials {
                username = System.getenv("MAVEN_USER") ?: project.findProperty("maven.user") as? String
                password = System.getenv("MAVEN_TOKEN") ?: project.findProperty("maven.token") as? String
            }
        }
    }
    publications {
        create<MavenPublication>("catalog") {
            artifactId = "xali-catalog"
            from(components["versionCatalog"])
        }
        withType<MavenPublication>().configureEach {
            pom {
                licenses {
                    license {
                        name.set("Mozilla Public License Version 2.0")
                        url.set("https://mozilla.org/MPL/2.0/")
                        distribution.set("repo")
                    }
                }
                organization {
                    name.set("Xalitoria")
                    url.set("https://xalitoria.com")
                }
            }
        }
    }
}
