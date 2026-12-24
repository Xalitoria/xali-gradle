package mc.xalitoria.gradle

import mc.xalitoria.gradle.repo.Serves
import mc.xalitoria.gradle.repo.XALI_GROUPS
import mc.xalitoria.gradle.repo.declare
import mc.xalitoria.gradle.repo.mavenXalitoria
import mc.xalitoria.gradle.repo.property
import org.gradle.api.GradleException
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.bundling.AbstractArchiveTask
import org.gradle.api.tasks.bundling.Jar
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.language.jvm.tasks.ProcessResources
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
import java.util.concurrent.Callable

/**
 * The build setup every Xali module shares. Applied to a module's build script, it applies itself to the module and every
 * project below it, so the same script works inside the workspace (where the modules are nested in one build) and in a
 * module's own repository:
 *
 * - repositories;
 * - Kotlin on Java 25 (modules that need less set their own toolchain afterwards), the opt-ins and language previews
 *   every module is written against, and the source layout `kotlin/`, `java/`, `resources/`, `test/` and `test-resources/`;
 * - the name of every jar, see [name], and a check that no two jars of one build get the same name.
 *
 * A Kotlin Multiplatform project (the plugin is applied before this one) keeps its own targets and source sets.
 *
 * With `xali.workspace=true` in `gradle.properties`, the modules are the top-level projects of one build, and their jars
 * go to the root's `build/libs/<module>`. Otherwise the root project is the module, and its jars go to its own `build/libs`.
 */
class Conventions : Plugin<Project> {
    override fun apply(project: Project) {
        project.allprojects.forEach(::configure)
        check(project.rootProject)
    }

    private fun configure(project: Project) {
        if (project.extensions.extraProperties.has(APPLIED)) return
        project.extensions.extraProperties[APPLIED] = true

        project.repositories.apply {
            // Standalone module builds resolve unpublished Xali artifacts from the local Maven repository first.
            if (!project.rootProject.isWorkspace()) mavenLocal {
                it.content { content -> XALI_GROUPS.forEach(content::includeGroupAndSubgroups) }
            }
            // Strictly content-filtered Xali repos come before Central, and Central excludes Xali groups so
            // Central rate-limits (429) or transient misses never probe public repos for Xali artifacts.
            mavenXalitoria()
            mavenCentral { it.declare(Serves(excludeGroups = XALI_GROUPS)) }
            // A Xali library one version ahead of what maven.xali.host has (not published yet) is found here, once it was put in the local
            // repository with publishToMavenLocal, so the plugins that use it can be built and tested before it is released. Last, so
            // that what is published is always preferred; a module built on its own already looks there first (above).
            if (project.rootProject.isWorkspace()) mavenLocal {
                it.name = "xali-local-fallback"
                it.content { content -> XALI_GROUPS.forEach(content::includeGroupAndSubgroups) }
            }
        }

        if (!project.pluginManager.hasPlugin("org.jetbrains.kotlin.multiplatform")) kotlin(project)
        if (project.rootProject.isWorkspace()) workspace(project)

        // The same sources give the same jar, so the build cache is hit across machines and a rebuilt release differs in nothing.
        project.tasks.withType(AbstractArchiveTask::class.java).configureEach {
            it.isPreserveFileTimestamps = false
            it.isReproducibleFileOrder = true
        }

        // A module that holds others (`chat` with `chat:paper`) has no sources, so wire its lifecycle tasks to its parts.
        if (project.childProjects.isNotEmpty()) {
            for (name in listOf("build", "check", "test")) {
                project.tasks.matching { it.name == name }.configureEach { task ->
                    // Returning task paths (rather than Task instances) avoids eager task realization and preserves Configure on Demand.
                    task.dependsOn(Callable {
                        project.childProjects.values.mapNotNull { child ->
                            val taskName = when {
                                name in child.tasks.names -> name
                                name == "test" && "allTests" in child.tasks.names -> "allTests"
                                else -> return@mapNotNull null
                            }
                            "${child.path}:$taskName"
                        }
                    })
                }
            }
            if ("publishToMavenLocal" !in project.tasks.names) {
                project.tasks.register("publishToMavenLocal") { task ->
                    task.group = "publishing"
                    task.description = "Publishes all publishable subprojects of ${project.path} to the local Maven repository."
                    task.dependsOn(Callable {
                        project.childProjects.values
                            .filter { "publishToMavenLocal" in it.tasks.names }
                            .map { "${it.path}:publishToMavenLocal" }
                    })
                }
            }
        }

        project.afterEvaluate {
            name(project)
            publish(project)
            val declared = project.findProperty("kotlin.version") as? String
            val catalog = project.extensions.findByType(VersionCatalogsExtension::class.java)?.find("libs")
                ?.flatMap { it.findVersion("kotlin") }?.map { it.requiredVersion }?.orElse(null)
            if (declared != null && catalog != null && declared != catalog) {
                throw GradleException("kotlin.version is $declared in gradle.properties but the catalog's kotlin is $catalog; make them equal.")
            }
        }
    }

    /**
     * Workspace-only setup (moved here from root `build.gradle.kts` `subprojects {}` so Configure on Demand works):
     * live dependency substitution against checked-out sibling modules and the shared Folia/Velocity dev servers.
     */
    private fun workspace(project: Project) {
        val root = project.rootProject
        val topModule = project.path.split(":").getOrNull(1)
        if (topModule in SHARED_SERVER_MODULES) {
            project.pluginManager.withPlugin("mc.xalitoria.minecraft") {
                project.extensions.configure(PaperExtension::class.java) { ext ->
                    ext.server {
                        software = Software.FOLIA
                        directory = root.rootDir.resolve("run/folia")
                    }
                }
                project.extensions.configure(VelocityExtension::class.java) { ext ->
                    ext.server { directory = root.rootDir.resolve("run/velocity") }
                }
            }
        }
        project.configurations.matching {
            it.name.endsWith("compileClasspath", ignoreCase = true) || it.name == "testRuntimeClasspath"
        }.configureEach { cfg ->
            cfg.resolutionStrategy.dependencySubstitution { subs ->
                LIVE_MODULES.forEach { (module, path) ->
                    if (root.findProject(path) != null) subs.substitute(subs.module(module)).using(subs.project(path))
                }
            }
        }
        klotGuardrails(project)
    }

    /**
     * Attaches the local `../kotllm` (`klot`) K2 guardrail compiler plugin inside workspace builds only (so standalone
     * repository builds without a sibling `kotllm` checkout stay unaffected). Disable with `-Pxali.klot=false`; opt
     * into strict `!!` rejection with `-Pxali.klot.strict=true`.
     */
    private fun klotGuardrails(project: Project) {
        if ((project.findProperty("xali.klot") as? String)?.equals("false", ignoreCase = true) == true) return
        if (!project.pluginManager.hasPlugin("org.jetbrains.kotlin.jvm")) return
        val hasSources = project.projectDir.resolve("kotlin").isDirectory || project.projectDir.resolve("test").isDirectory
        if (!hasSources) return
        val libsDir = project.rootProject.rootDir.parentFile?.resolve("kotllm/compiler-plugin/build/libs") ?: return
        val pluginJar = libsDir.listFiles()
            ?.filter { file ->
                file.isFile &&
                    file.name.startsWith("compiler-plugin-") &&
                    file.name.endsWith(".jar") &&
                    !file.name.endsWith("-sources.jar") &&
                    !file.name.endsWith("-javadoc.jar")
            }
            ?.maxByOrNull { it.lastModified() }
            ?: return
        val strictNotNull = (project.findProperty("xali.klot.strict") as? String)?.equals("true", ignoreCase = true) == true
        project.dependencies.add("kotlinCompilerPluginClasspath", project.files(pluginJar))
        project.extensions.configure(KotlinJvmProjectExtension::class.java) { ext ->
            ext.compilerOptions.freeCompilerArgs.addAll(
                "-P", "plugin:com.xalitoria.klot.guardrails:enabled=true",
                "-P", "plugin:com.xalitoria.klot.guardrails:forbidJvmApis=false",
                "-P", "plugin:com.xalitoria.klot.guardrails:forbidGlobalScope=true",
                "-P", "plugin:com.xalitoria.klot.guardrails:requireCancellationRethrow=true",
                "-P", "plugin:com.xalitoria.klot.guardrails:forbidNotNullAssertion=$strictNotNull",
                "-P", "plugin:com.xalitoria.klot.guardrails:warnWildcardImports=true",
                "-P", "plugin:com.xalitoria.klot.guardrails:warnUnsortedImports=true",
                "-P", "plugin:com.xalitoria.klot.guardrails:allowMixboxNonCommercial=false",
                "-P", "plugin:com.xalitoria.klot.guardrails:testRoots=${project.projectDir.resolve("test").absolutePath}",
            )
        }
    }

    private fun kotlin(project: Project) {
        project.pluginManager.apply("org.jetbrains.kotlin.jvm")
        project.dependencies.add("testImplementation", "org.jetbrains.kotlin:kotlin-test")

        project.extensions.configure(JavaPluginExtension::class.java) { java ->
            java.toolchain.languageVersion.set(JavaLanguageVersion.of(25))
            java.sourceCompatibility = JavaVersion.VERSION_25
            java.targetCompatibility = JavaVersion.VERSION_25
            project.extensions.getByType(SourceSetContainer::class.java).getByName("main").java.srcDirs("java")
        }

        project.extensions.configure(KotlinJvmProjectExtension::class.java) { ext ->
            ext.jvmToolchain(25)
            ext.compilerOptions.jvmTarget.set(JvmTarget.JVM_25)
            ext.compilerOptions.freeCompilerArgs.addAll(
                "-opt-in=kotlin.time.ExperimentalTime",
                "-opt-in=kotlin.uuid.ExperimentalUuidApi",
                "-opt-in=kotlin.concurrent.atomics.ExperimentalAtomicApi",
                // Language previews that every module is written against. They change how ordinary Kotlin reads:
                //  - collection literals: `[a, b]` is a List and `[]` an empty one;
                //  - name-based destructuring: `val [a, b] = pair` for positions (Pair, Triple), `val (x, y) = point` by property name;
                //  - context-sensitive resolution: an enum entry or sealed member needs no qualifier where the expected type is known.
                "-Xcollection-literals",
                "-Xname-based-destructuring=complete",
                "-Xcontext-sensitive-resolution",
            )
            // Opt into kotlinx.serialization experimental APIs only for projects that actually use kotlinx.serialization,
            // and align coreLibrariesVersion with the catalog once settings-level plugins have resolved.
            project.afterEvaluate {
                val usesSerialization = project.pluginManager.hasPlugin("org.jetbrains.kotlin.plugin.serialization") ||
                    project.configurations.any { cfg ->
                        cfg.dependencies.any { it.group == "org.jetbrains.kotlinx" && it.name.startsWith("kotlinx-serialization") }
                    }
                if (usesSerialization) ext.compilerOptions.freeCompilerArgs.addAll(
                    "-opt-in=kotlinx.serialization.ExperimentalSerializationApi",
                    "-opt-in=kotlinx.serialization.InternalSerializationApi",
                )
                project.extensions.findByType(VersionCatalogsExtension::class.java)?.find("libs")
                    ?.flatMap { it.findVersion("kotlin") }
                    ?.ifPresent { ext.coreLibrariesVersion = it.requiredVersion }
            }
            ext.sourceSets.getByName("main").let { set ->
                set.kotlin.srcDirs("kotlin")
                set.resources.srcDirs("resources")
            }
            ext.sourceSets.getByName("test").let { set ->
                set.kotlin.srcDirs("test")
                set.resources.srcDirs("test-resources")
            }
        }

        project.tasks.withType(JavaCompile::class.java).configureEach { it.options.encoding = "UTF-8" }
        project.tasks.named("processResources") { (it as ProcessResources).duplicatesStrategy = DuplicatesStrategy.INCLUDE }
    }

    /**
     * Names every jar `xali-<module>[-<part>]-<version>[-<classifier>].jar` in `build/libs` (of the root, per module, in the
     * workspace). The classifier says which platform a plugin's jar is for and is otherwise left empty, so a library
     * publishes as an ordinary Maven artifact:
     *
     * | Project | `jar` or `shadowJar` |
     * |---|---|
     * | the module itself (`util`) | `xali-util-0.1.0.jar` |
     * | a platform of a plugin (`chat:paper`) | `xali-chat-0.7.1-paper.jar` |
     * | any other part (`chat:api`, `chat:common`) | `xali-chat-api-0.7.1.jar` |
     *
     * Any other jar task names its own kind: `sourcesJar` is `-sources`, a multiplatform target's `paperJar` is `-paper`.
     */
    private fun name(project: Project) {
        val workspace = project.rootProject.isWorkspace()
        val module = if (!workspace) project.rootProject else if (project.parent == project.rootProject) project else project.parent!!
        val holdsOthers = project.childProjects.isNotEmpty()
        // Published libraries named `paper` or `velocity` (e.g. `:util:paper`, `:util:velocity`) are ordinary Maven
        // artifacts and must not get a jar classifier; only Minecraft plugin subprojects do.
        val platform = project.name in PLATFORMS && !project.pluginManager.hasPlugin("maven-publish")
        val libs = if (workspace) project.rootProject.layout.buildDirectory.dir("libs/${module.name}") else module.layout.buildDirectory.dir("libs")
        // The newest jar of every part is also kept in the workspace's build/dist, loose and in the folder of its part (see [Dist]).
        val distDirProvider = if (workspace) project.rootProject.layout.buildDirectory.dir("dist") else null
        val distPart = when {
            platform -> project.name
            project.name == "api" -> "api"
            project.name == "common" && !project.pluginManager.hasPlugin("maven-publish") -> "common"
            else -> null
        }
        val part = if (project == module || platform) module.name else "${module.name}-${project.name}"
        val licenseFile = License.find(project.projectDir, module.projectDir)
        val companionGplFile = if (licenseFile != null && License.describe(licenseFile) == License.LGPL_3) {
            License.findCompanionGpl(project.projectDir, module.projectDir)
        } else {
            null
        }

        project.tasks.withType(Jar::class.java).configureEach { jar ->
            jar.enabled = jar.enabled && !holdsOthers
            jar.destinationDirectory.set(libs)
            jar.archiveBaseName.set(PREFIX)
            jar.archiveAppendix.set(part)
            jar.archiveVersion.set(project.provider { project.version.toString() })
            if (licenseFile != null && (jar.name == "jar" || jar.name == "shadowJar" || jar.name == "sourcesJar")) {
                jar.from(licenseFile) { spec ->
                    spec.into("META-INF")
                    spec.rename { "LICENSE" }
                    spec.duplicatesStrategy = DuplicatesStrategy.EXCLUDE
                }
                if (companionGplFile != null) {
                    jar.from(companionGplFile) { spec ->
                        spec.into("META-INF")
                        spec.rename { "LICENSE.GPL" }
                        spec.duplicatesStrategy = DuplicatesStrategy.EXCLUDE
                    }
                }
            }
            val classifier = when {
                jar.name == "jar" || jar.name == "shadowJar" -> if (platform) project.name else ""
                else -> jar.name.removeSuffix("Jar").replace(CAMEL_BOUNDARY, "$1-$2").lowercase()
            }
            jar.archiveClassifier.set(classifier)
            if (distDirProvider != null && classifier !in NON_DIST_CLASSIFIERS) {
                val prefix = "$PREFIX-$part-"
                val suffix = if (classifier.isEmpty()) ".jar" else "-$classifier.jar"
                val versionPattern = Regex("^" + Regex.escape(prefix) + """\d+\.\d+[^-]*(?:-SNAPSHOT)?""" + Regex.escape(suffix) + "$")
                val archiveFile = jar.archiveFile
                jar.doLast {
                    val built = archiveFile.get().asFile
                    if (built.isFile) Dist.keep(distDirProvider.get().asFile, distPart, built, versionPattern)
                }
            }
        }
    }

    /**
     * A library that applies the Maven publish plugin publishes its main jar, with no classifier and with its sources, unless
     * it set up its own, to the `xali` repository: `maven.xali.host/releases`, or `/snapshots` for a `-SNAPSHOT` version.
     * Credentials come from `MAVEN_USER` and `MAVEN_TOKEN`, or the Gradle properties `maven.user` and `maven.token`.
     *
     * The release repository accepts rewrites, and servers keep what they downloaded, so publishing a version that is
     * already there is refused (`checkNotPublished`) unless `-Pxali.overwrite=true` says it is meant.
     */
    private fun publish(project: Project) {
        if (!project.pluginManager.hasPlugin("maven-publish")) return
        val workspace = project.rootProject.isWorkspace()
        val module = if (!workspace) project.rootProject else if (project.parent == project.rootProject) project else project.parent!!
        val licenseInfo = License.find(project.projectDir, module.projectDir)?.let(License::describe)
        project.extensions.configure(PublishingExtension::class.java) { publishing ->
            if (publishing.publications.isEmpty()) {
                if (project.extensions.findByType(JavaPluginExtension::class.java) != null) {
                    project.extensions.configure(JavaPluginExtension::class.java) { it.withSourcesJar() }
                }
                publishing.publications.create("mavenJava", MavenPublication::class.java) { it.from(project.components.getByName("java")) }
            }
            publishing.publications.withType(MavenPublication::class.java).configureEach { publication ->
                publication.pom { pom ->
                    if (licenseInfo != null) pom.licenses { licenses ->
                        licenses.license { license ->
                            license.name.set(licenseInfo.name)
                            license.url.set(licenseInfo.url)
                            license.distribution.set("repo")
                        }
                    }
                    pom.organization { org ->
                        org.name.set("Xalitoria")
                        org.url.set("https://xalitoria.com")
                    }
                }
            }
            if (publishing.repositories.findByName(REPOSITORY) != null) return@configure
            val snapshot = project.version.toString().endsWith("-SNAPSHOT")
            val root = "https://maven.xali.host/" + if (snapshot) "snapshots" else "releases"
            publishing.repositories.maven { repository ->
                repository.name = REPOSITORY
                repository.setUrl(root)
                repository.credentials { credentials ->
                    credentials.username = project.property("MAVEN_USER", "maven.user")
                    credentials.password = project.property("MAVEN_TOKEN", "maven.token")
                }
            }
            if (snapshot) return@configure
            val check = project.tasks.register("checkNotPublished", CheckNotPublished::class.java) { task ->
                task.group = "publishing"
                task.description = "Fails when this version is already on $root."
                task.repository.set(root)
                task.coordinates.set(project.provider { "${project.group}:${project.name}:${project.version}" })
                task.overwrite.set(project.providers.gradleProperty("xali.overwrite").map { it.toBoolean() }.orElse(false))
            }
            project.tasks.withType(PublishToMavenRepository::class.java).configureEach { task ->
                if (task.repository.name == REPOSITORY) task.dependsOn(check)
            }
        }
    }

    /** Two jars of one build with the same file name would overwrite each other; fail before either is written. */
    private fun check(root: Project) {
        if (root.gradle.extensions.extraProperties.has(CHECKED)) return
        root.gradle.extensions.extraProperties[CHECKED] = true
        root.gradle.taskGraph.whenReady { graph ->
            val clashes = graph.allTasks.filterIsInstance<Jar>().filter { it.enabled }
                .groupBy { it.archiveFile.get().asFile }.filterValues { it.size > 1 }
            if (clashes.isNotEmpty()) throw GradleException(
                "Jar tasks write the same file:\n" + clashes.entries.joinToString("\n") { (file, tasks) ->
                    "  ${file.name}: ${tasks.joinToString { it.path }}"
                }
            )
        }
    }

    private companion object {
        const val APPLIED = "xali.conventions.applied"
        const val CHECKED = "xali.conventions.checked"
        const val PREFIX = "xali"
        const val REPOSITORY = "xali"
        val PLATFORMS = Kind.entries.map { it.dir }.toSet()
        val CAMEL_BOUNDARY = Regex("([a-z])([A-Z])")
        val NON_DIST_CLASSIFIERS = setOf("sources", "javadoc", "all-metadata")
        val SHARED_SERVER_MODULES = setOf(
            "anticheat", "auctions", "chat", "crates", "eco", "friends", "menu",
            "playtime", "redeem", "refer", "staff", "tags",
        )
        val LIVE_MODULES = mapOf(
            "com.xalitoria.util:common" to ":util:common",
            "com.xalitoria.util:paper" to ":util:paper",
            "com.xalitoria.util:velocity" to ":util:velocity",
            "com.xalitoria.util:link" to ":util:link",
            "com.xalitoria.util:database" to ":util:database",
            "com.xalitoria.util:redis" to ":util:redis",
            "com.xalitoria.util:color" to ":util:color",
            "com.xalitoria.util:strings" to ":util:strings",
            "net.xalitoria.anticheat:api" to ":anticheat:api",
            "net.xalitoria.auctions:api" to ":auctions:api",
            "net.xalitoria.chat:api" to ":chat:api",
            "net.xalitoria.crates:api" to ":crates:api",
            "net.xalitoria.eco:api" to ":eco:api",
            "net.xalitoria.friends:api" to ":friends:api",
            "net.xalitoria.menu:api" to ":menu:api",
            "net.xalitoria.playtime:api" to ":playtime:api",
            "net.xalitoria.redeem:api" to ":redeem:api",
            "net.xalitoria.refer:api" to ":refer:api",
            "net.xalitoria.staff:api" to ":staff:api",
            "net.xalitoria.tags:api" to ":tags:api",
        )
    }
}

/** Whether the modules are nested in one build (`xali.workspace=true` in the root's `gradle.properties`). */
internal fun Project.isWorkspace(): Boolean = (findProperty("xali.workspace") as? String)?.toBoolean() == true

/**
 * Dependency on the project next to this one with the given [name], `sibling("common")` in `chat:paper` resolving to
 * `:chat:common` in the workspace and `:common` in the chat repository on its own.
 */
fun Project.sibling(name: String): ProjectDependency {
    val parentPath = parent!!.path
    val path = if (parentPath == ":") ":$name" else "$parentPath:$name"
    return dependencies.project(path)
}
