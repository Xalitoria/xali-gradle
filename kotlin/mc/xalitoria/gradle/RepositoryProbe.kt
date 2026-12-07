package mc.xalitoria.gradle

import org.gradle.api.logging.Logging
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore

private val logger = Logging.getLogger("mc.xalitoria.gradle.loader")

/**
 * The repositories of [declared] that a loader needs to get [coordinates] (`group:name:version`, and what follows is
 * ignored), in their order.
 *
 * Gradle uses the first repository that has a module, and so does a loader, so each module is asked of the repositories
 * in turn and the first that has it is the one needed. A repository that [serves] a library is the only kind Gradle asks
 * for it (its content filter), so the others are not asked here either: they could answer for a name that Gradle never
 * took from them. [status] is the HTTP status of a URL, or `null` when it could not be asked. Only a 404 or a 410 says a
 * repository does not have a module; any other answer (a 429, a 503, a refused login) or none leaves it unknown, and an
 * unknown repository that comes before the one that has the module is kept with it, as is every one when no repository
 * has it: a list that is too long loads the same libraries, one that is too short fails at run time.
 */
internal fun usedRepositories(
    declared: Map<String, String>,
    coordinates: List<String>,
    status: (String) -> Int? = ::headStatus,
    serves: (repository: String, group: String, version: String) -> Boolean = { _, _, _ -> true },
    offline: Boolean = false,
): Map<String, String> {
    if (declared.isEmpty() || coordinates.isEmpty()) return emptyMap()
    val modules = coordinates.map { it.split(":").take(3) }.filter { it.size == 3 }.distinct()
    if (offline) {
        val needed = modules.flatMap { (group, _, version) ->
            declared.keys.filter { serves(it, group, version) }
        }.toSet()
        return declared.filterKeys { it in needed }
    }
    if (modules.size == 1) {
        val needed = repositoriesFor(declared, modules[0], status, serves)
        return declared.filterKeys { it in needed }
    }
    val futures = modules.map { module ->
        CompletableFuture.supplyAsync({
            probePermits.acquire()
            try {
                repositoriesFor(declared, module, status, serves)
            } finally {
                probePermits.release()
            }
        }, probeExecutor)
    }
    val needed = futures.flatMap { it.join() }.toSet()
    return declared.filterKeys { it in needed }
}

/** The names of the repositories that serve [module] (`group`, `name`, `version`): the one that has it, and those that were not asked or did not say. */
private fun repositoriesFor(
    declared: Map<String, String>,
    module: List<String>,
    status: (String) -> Int?,
    serves: (String, String, String) -> Boolean,
): Set<String> {
    val (group, name, version) = module
    val directory = "${group.replace('.', '/')}/$name/$version"
    // A snapshot's files are named by time, but the directory lists them.
    val file = if (version.endsWith("-SNAPSHOT")) "maven-metadata.xml" else "$name-$version.pom"
    val unknown = linkedSetOf<String>()
    var found: String? = null
    for ((repository, url) in declared) {
        if (!serves(repository, group, version)) continue
        when (status("${url.trimEnd('/')}/$directory/$file")) {
            200 -> { found = repository; break }
            404, 410 -> {}
            else -> unknown += repository
        }
    }
    if (unknown.isNotEmpty()) logger.warn("Could not ask ${unknown.joinToString()} for $group:$name:$version; keeping them in loader.json.")
    return if (found == null) unknown else unknown + found
}

private val probePermits = Semaphore(16)
private val probeExecutor = Executors.newVirtualThreadPerTaskExecutor()

private val client: HttpClient by lazy {
    HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(8)).build()
}

private data class CachedStatus(val code: Int, val expiresAt: Long)

private const val HIT_TTL_MS = 30 * 60_000L
private val statusCache = ConcurrentHashMap<String, CachedStatus>()
private val inFlight = ConcurrentHashMap<String, CompletableFuture<Int?>>()

/** The HTTP status of a `HEAD` of [url] (a `GET` where the server does not answer `HEAD`), or `null` when it could not be asked. */
internal fun headStatus(url: String, useCache: Boolean = true): Int? {
    if (useCache) {
        val now = System.currentTimeMillis()
        statusCache[url]?.let { cached ->
            if (now < cached.expiresAt) return cached.code
            statusCache.remove(url, cached)
        }
    }
    val ours = if (useCache) CompletableFuture<Int?>() else null
    if (ours != null) {
        val existing = inFlight.putIfAbsent(url, ours)
        if (existing != null) return existing.join()
    }
    val code = try {
        val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(8)).method("HEAD", HttpRequest.BodyPublishers.noBody())
        var response = client.send(request.build(), HttpResponse.BodyHandlers.discarding())
        // Some servers do not answer HEAD.
        if (response.statusCode() in listOf(405, 501)) {
            response = client.send(HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(8)).GET().build(), HttpResponse.BodyHandlers.discarding())
        }
        response.statusCode()
    } catch (_: java.io.IOException) {
        null
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        null
    } finally {
        if (ours != null) inFlight.remove(url, ours)
    }
    // Never negatively cache 404/410 across Gradle daemon builds: a publish task in the same daemon turns 404 into 200.
    if (useCache && code == 200 && !url.endsWith("maven-metadata.xml")) {
        statusCache[url] = CachedStatus(code, System.currentTimeMillis() + HIT_TTL_MS)
    }
    ours?.complete(code)
    return code
}
