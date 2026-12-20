package mc.xalitoria.gradle

import mc.xalitoria.gradle.repo.Serves
import mc.xalitoria.gradle.repo.serves
import org.gradle.api.Project
import org.gradle.api.artifacts.ExternalModuleDependency
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.repositories.MavenArtifactRepository
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.attributes.Attribute
import org.gradle.api.provider.Provider
import java.io.File
import java.security.MessageDigest
import java.util.HexFormat

/** Libraries the platforms already have, so a plugin never loads a second copy. */
private val provided = listOf(
    "net.kyori", "com.google.code.gson", "org.slf4j", "com.google.inject", "org.jetbrains:annotations",
    "org.jetbrains.kotlin:kotlin-stdlib-jdk7", "org.jetbrains.kotlin:kotlin-stdlib-jdk8",
)

private const val CENTRAL_PROXY = "https://maven-central.storage-download.googleapis.com/maven2/"
private val central = listOf(
    "https://repo.maven.apache.org/maven2/",
    "https://repo1.maven.org/maven2/",
    "https://repo.maven.apache.org/maven2",
    "https://repo1.maven.org/maven2",
)

/**
 * What a bundle loads at run time: everything declared with `api(...)` that comes from a repository (project
 * dependencies and files are shaded like `implementation`), resolved on its own so the versions are the ones the jar
 * will really get. All of it is lazy, so nothing resolves until a task needs it.
 */
internal class Libraries(
    /** `name` to URL, for the repositories the project, its parents and its modules use that serve a library of the loader. */
    val repositories: Provider<Map<String, String>>,
    /** The `group:name:version` of each library declared, as Paper's resolver wants them (it adds their dependencies). */
    val direct: Provider<List<String>>,
    /** The `group:name:version:sha256` of those and everything they need, as Velocity's loader wants them. */
    val resolved: Provider<List<String>>,
    /** The `group:name` of all of those, including what the platform provides: none of it goes in a shaded jar. */
    val closure: Provider<Set<String>>,
)

/** [pattern] is `group`, `group:name`, or either ending in `*`. */
private fun matches(pattern: String, group: String, name: String): Boolean = when {
    pattern.endsWith("*") -> "$group:$name".startsWith(pattern.dropLast(1))
    else -> pattern == group || pattern == "$group:$name"
}

/** Resolves the external `api` dependencies of [bundle] into runtime [Libraries] for the generated plugin loader. */
internal fun libraries(bundle: Bundle): Libraries? {
    val project = bundle.project
    val declared = bundle.layout.apiConfigurations().flatMap { it.dependencies }.filterIsInstance<ExternalModuleDependency>()
    if (declared.isEmpty()) return null

    val exclude = provided + bundle.kinds.values.flatMap { it.extension.loader.exclude }
    val centralProxy = bundle.kinds.values.all { it.extension.loader.centralProxy }

    // Resolved by itself, with the attributes of the jar's run-time classpath, so it picks the same variants.
    val runtime = bundle.layout.runtimeClasspath()
    val configuration = project.configurations.detachedConfiguration(*declared.map { it.copy() }.toTypedArray())
    runtime.attributes.keySet().forEach { key ->
        @Suppress("UNCHECKED_CAST")
        configuration.attributes.attribute(key as Attribute<Any>, runtime.attributes.getAttribute(key)!!)
    }

    val artifacts = configuration.incoming.artifacts.resolvedArtifacts
    val declaredRepositories = repositories(project, centralProxy)
    val needsResolvedHashes = Kind.VELOCITY in bundle.kinds
    val coordinates = artifacts.map { set ->
        set.mapNotNull { artifact ->
            (artifact.id.componentIdentifier as? ModuleComponentIdentifier)
                ?.takeIf { module -> exclude.none { matches(it, module.group, module.module) } }
                ?.let { "${it.group}:${it.module}:${it.version}" }
        }.distinct().sorted()
    }
    val resolved = if (needsResolvedHashes) {
        artifacts.map { set ->
            set.mapNotNull { artifact ->
                (artifact.id.componentIdentifier as? ModuleComponentIdentifier)
                    ?.takeIf { module -> exclude.none { matches(it, module.group, module.module) } }
                    ?.let { "${it.group}:${it.module}:${it.version}:${sha256(artifact.file)}" }
            }.distinct().sorted()
        }
    } else {
        project.provider { emptyList() }
    }
    return Libraries(
        repositories = coordinates.map { coords ->
            filterRepositories(declaredRepositories.urls, coords) { repository, group, version ->
                declaredRepositories.serves[repository]?.accepts(group, version) ?: true
            }
        },
        direct = configuration.incoming.resolutionResult.rootComponent.map { root ->
            root.dependencies.asSequence().filterIsInstance<ResolvedDependencyResult>()
                .mapNotNull { it.selected.moduleVersion }
                .filter { module -> exclude.none { matches(it, module.group, module.name) } }
                .map { "${it.group}:${it.name}:${it.version}" }
                .distinct().sorted().toList()
        },
        resolved = resolved,
        closure = artifacts.map { set ->
            set.mapNotNull { (it.id.componentIdentifier as? ModuleComponentIdentifier)?.let { module -> "${module.group}:${module.module}" } }.toSet()
        },
    )
}

/**
 * Selects the repositories of [declared] whose content filter ([serves]) accepts at least one module of [coordinates]
 * (`group:name:version`, with any trailing suffix ignored), preserving declaration order.
 */
internal fun filterRepositories(
    declared: Map<String, String>,
    coordinates: List<String>,
    serves: (repository: String, group: String, version: String) -> Boolean = { _, _, _ -> true },
): Map<String, String> {
    if (declared.isEmpty() || coordinates.isEmpty()) return emptyMap()
    val modules = coordinates.map { it.split(":").take(3) }.filter { it.size == 3 }.distinct()
    val needed = modules.flatMap { (group, _, version) ->
        declared.keys.filter { serves(it, group, version) }
    }.toSet()
    return declared.filterKeys { it in needed }
}

/**
 * Every Maven repository with a web address that [project], its parents and the projects below it declare, in that
 * order and without repeats. Local ones are no use to a server, and Central is swapped for a mirror if asked. Only the
 * ones whose content filter matches a library of the loader are written, see [filterRepositories].
 */
private fun repositories(project: Project, centralProxy: Boolean): DeclaredRepositories {
    val owners = generateSequence(project) { it.parent }.toList() + project.allprojects
    val result = linkedMapOf<String, String>()
    val seenUrls = hashSetOf<String>()
    val serves = linkedMapOf<String, Serves>()
    owners.flatMap { it.repositories.filterIsInstance<MavenArtifactRepository>() }.forEach { repository ->
        var url = repository.url.toString()
        if (!url.startsWith("http")) return@forEach
        if (centralProxy && url in central) url = CENTRAL_PROXY
        if (seenUrls.add(url.trimEnd('/'))) {
            var name = repository.name
            while (name in result) name += "_"
            result[name] = url
            repository.serves()?.let { serves[name] = it }
        }
    }
    return DeclaredRepositories(result, serves)
}

/** The web addresses of the repositories by name, and for those that restrict what they serve, what that is. */
private class DeclaredRepositories(val urls: Map<String, String>, val serves: Map<String, Serves>)

internal fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(32_768)
    file.inputStream().use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return HexFormat.of().formatHex(digest.digest())
}
