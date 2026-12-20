@file:Suppress("unused")

package mc.xalitoria.gradle.repo

import org.gradle.api.Project
import org.gradle.api.artifacts.dsl.RepositoryHandler
import org.gradle.api.artifacts.repositories.MavenArtifactRepository
import org.gradle.api.plugins.ExtensionAware
import java.net.URI

/** `maven("https://...") { name = "..." }`, as the Kotlin DSL writes it. */
private fun RepositoryHandler.maven(url: String, configure: MavenArtifactRepository.() -> Unit = {}): MavenArtifactRepository =
    maven { repository -> repository.setUrl(url); repository.configure() }

/** Reads a credential or setting from the [environment] variable first, falling back to the Gradle [property]. */
internal fun Project.property(environment: String, property: String): String? =
    System.getenv(environment) ?: findProperty(property) as? String

/** The groups of the Xali libraries, plugins and catalog: what the Xali and local Maven repositories are asked for. */
internal val XALI_GROUPS = listOf("com.xalitoria", "net.xalitoria", "mc.xalitoria")

/** Built from source and installed in the local Maven repository: no public repository has it, see the catalog. */
internal val LOCAL_GROUPS = listOf("com.discordsrv")

/** Groups served by PaperMC's releases and public repositories (Paper, Folia, Velocity, Mojang, BungeeCord, Spigot). */
internal val PAPERMC_GROUPS = listOf(
    "io.papermc",
    "dev.folia",
    "com.velocitypowered",
    "com.mojang",
    "net.md-5",
    "org.spigotmc",
    "com.destroystokyo",
)

/** A Reposilite (or any Maven) repository that takes `MAVEN_USER` and `MAVEN_TOKEN`, or `maven.user` and `maven.token`. */
fun RepositoryHandler.reposilite(project: Project, url: String) =
    maven(url) {
        credentials { credentials ->
            credentials.username = project.property("MAVEN_USER", "maven.user")
            credentials.password = project.property("MAVEN_TOKEN", "maven.token")
        }
    }

/**
 * What a repository is asked for. Gradle applies it (`mavenContent`) but a build cannot read it back, so each repository of
 * this file records it too, and the loader's list of repositories (see `filterRepositories`) leaves out a repository for a
 * library that Gradle would not have asked it for. [groups] and [excludeGroups] include their subgroups, [regex] has to
 * match the whole group, and a repository that names neither [groups] nor [regex] serves every non-excluded group.
 */
internal class Serves(
    val groups: List<String> = emptyList(),
    val excludeGroups: List<String> = emptyList(),
    val regex: String? = null,
    val releases: Boolean = true,
    val snapshots: Boolean = true,
) {
    private val compiledRegex: Regex? = regex?.let(::Regex)

    /** Returns whether this repository's content filter allows [group] at [version]. */
    fun accepts(group: String, version: String): Boolean {
        if (if (version.endsWith("-SNAPSHOT")) !snapshots else !releases) return false
        if (excludeGroups.any { group == it || group.startsWith("$it.") }) return false
        if (groups.isEmpty() && compiledRegex == null) return true
        return groups.any { group == it || group.startsWith("$it.") } || (compiledRegex != null && compiledRegex.matches(group))
    }
}

private const val SERVES = "xali.serves"

/** The [Serves] that [declare]d this repository, or `null` for one that is not from this file and serves everything. */
internal fun MavenArtifactRepository.serves(): Serves? =
    (this as? ExtensionAware)?.extensions?.extraProperties?.takeIf { it.has(SERVES) }?.get(SERVES) as? Serves

/** Restricts the repository to [content], for Gradle and for the loader's list. */
internal fun MavenArtifactRepository.declare(content: Serves) {
    (this as ExtensionAware).extensions.extraProperties.set(SERVES, content)
    mavenContent { descriptor ->
        if (!content.releases) descriptor.snapshotsOnly()
        if (!content.snapshots) descriptor.releasesOnly()
        content.groups.forEach(descriptor::includeGroupAndSubgroups)
        content.excludeGroups.forEach(descriptor::excludeGroupAndSubgroups)
        content.regex?.let(descriptor::includeGroupByRegex)
    }
}

// Every repository below is asked only for what it serves (`mavenContent`). Gradle asks the repositories in order for each
// module and stops at the first that has it, so a repository without a filter is asked for every library of every module
// that comes after it, and answers for a name it should never be trusted with (a dependency-confusion door). Central and
// PaperMC (which proxies Central and holds the Mojang libraries) are the two that serve anything.

/** Xalitoria releases and snapshots repositories, restricted to Xali library/API groups. */
fun RepositoryHandler.mavenXalitoria() {
    maven("https://maven.xali.host/releases") {
        name = "xalitoria-releases"
        declare(Serves(XALI_GROUPS, snapshots = false))
    }
    maven("https://maven.xali.host/snapshots") {
        name = "xalitoria-snapshots"
        declare(Serves(XALI_GROUPS, releases = false))
    }
}

/** Sonatype OSS snapshots repository, restricted to snapshot versions. */
fun RepositoryHandler.mavenSonatype() =
    maven("https://oss.sonatype.org/content/repositories/snapshots") {
        name = "sonatype"
        declare(Serves(releases = false))
    }

/** SpigotMC snapshots repository, restricted to Spigot and BungeeCord groups. */
fun RepositoryHandler.mavenSpigotMC() =
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/") {
        name = "spigotmc"
        declare(Serves(listOf("org.spigotmc", "net.md-5"), releases = false))
    }

/** PaperMC releases and public group repositories (Paper, Folia, Velocity, and Mojang libraries). */
fun RepositoryHandler.mavenPaperMC() {
    maven("https://repo.papermc.io/repository/maven-releases") {
        name = "papermc-releases"
        declare(Serves(PAPERMC_GROUPS, snapshots = false))
    }
    maven("https://repo.papermc.io/repository/maven-public") {
        name = "papermc-public"
        declare(Serves(PAPERMC_GROUPS))
    }
}

/** BG-Software's API repository: SuperiorSkyblock's API (`com.bgsoftware:SuperiorSkyblockAPI`), which its own plugin and its addons compile against. */
fun RepositoryHandler.mavenBgSoftware() =
    maven("https://repo.bg-software.com/repository/api/") {
        name = "BG-Software-api"
        declare(Serves(listOf("com.bgsoftware")))
    }

/** EssentialsX releases (`net.essentialsx:EssentialsX`). */
fun RepositoryHandler.mavenEssentialsX() =
    maven("https://repo.essentialsx.net/releases") {
        name = "EssentialsX-releases"
        declare(Serves(listOf("net.essentialsx"), snapshots = false))
    }

/** JitPack builds GitHub repositories as `com.github.<owner>`; NuVotifier's builds all fail there, see [githubNuVotifier]. */
fun RepositoryHandler.mavenJitpack() =
    maven("https://jitpack.io") {
        name = "Jitpack"
        declare(Serves(regex = """com\.github\.(?!NuVotifier\b).*"""))
    }

/** CodeMC public repository for NBT-API, SkinsRestorer, PacketEvents, and HolographicDisplays. */
fun RepositoryHandler.mavenCodeMCPublic() =
    maven("https://repo.codemc.io/repository/maven-public/") {
        name = "CodeMC-public"
        declare(Serves(listOf("de.tr7zw", "net.skinsrestorer", "com.github.retrooper", "me.filoghost.holographicdisplays")))
    }

/** CodeMC CreatorFromHell repository for VaultUnlocked API artifacts. */
fun RepositoryHandler.mavenCodeMC() =
    maven("https://repo.codemc.io/repository/creatorfromhell/") {
        name = "CodeMC-creatorfromhell"
        declare(Serves(listOf("net.milkbowl.vault")))
    }

/**
 * NuVotifier is not on any Maven repository (its Jitpack builds all fail), only attached to its GitHub releases as one
 * jar that holds every platform. This serves that jar for any of its modules, by version.
 */
fun RepositoryHandler.githubNuVotifier() =
    ivy { repository ->
        repository.name = "NuVotifier-releases"
        repository.url = URI("https://github.com/NuVotifier/NuVotifier/releases/download")
        repository.patternLayout { it.artifact("v[revision]/nuvotifier-[revision].jar") }
        repository.metadataSources { it.artifact() }
        repository.content { it.includeGroup("com.github.NuVotifier.NuVotifier") }
    }

/** ProtocolLib's releases and its development builds (`5.5.0-SNAPSHOT`). */
fun RepositoryHandler.mavenDmulloy2() =
    maven("https://repo.dmulloy2.net/repository/public/") {
        name = "dmulloy2"
        declare(Serves(listOf("net.dmulloy2", "com.comphenix.protocol")))
    }

/** HelpChat (ExtendedClip) releases and snapshots repositories for PlaceholderAPI. */
fun RepositoryHandler.mavenHelpChat() {
    maven("https://repo.extendedclip.com/snapshots") {
        name = "HelpChat-snapshots"
        declare(Serves(listOf("me.clip"), releases = false))
    }
    maven("https://repo.extendedclip.com/releases") {
        name = "HelpChat-releases"
        declare(Serves(listOf("me.clip"), snapshots = false))
    }
}

/** Nexo releases repository for Nexo and `team.unnamed` creative artifacts. */
fun RepositoryHandler.mavenNexo() =
    maven("https://repo.nexomc.com/releases") {
        name = "nexo-releases"
        declare(Serves(listOf("com.nexomc", "team.unnamed"), snapshots = false))
    }

/** OpenCollab repository for Geyser, Floodgate, and CloudburstMC artifacts. */
fun RepositoryHandler.mavenOpenCollab() =
    maven("https://repo.opencollab.dev/main/") {
        name = "OpenCollab"
        declare(Serves(listOf("org.geysermc", "org.cloudburstmc")))
    }

/** EngineHub repository for WorldEdit and WorldGuard artifacts. */
fun RepositoryHandler.mavenEngineHub() =
    maven("https://maven.enginehub.org/repo/") {
        name = "EngineHub"
        declare(Serves(listOf("com.sk89q", "org.enginehub")))
    }

/** ViaVersion repository for ViaVersion API artifacts. */
fun RepositoryHandler.mavenViaVersion() =
    maven("https://repo.viaversion.com/") {
        name = "ViaVersion"
        declare(Serves(listOf("com.viaversion")))
    }

/** Local Maven repository filtered to DiscordSRV Ascension (`com.discordsrv`), which has no public Maven repository yet. */
fun RepositoryHandler.mavenDiscordSrv() =
    mavenLocal {
        it.name = "discordsrv-local"
        it.content { content -> LOCAL_GROUPS.forEach(content::includeGroupAndSubgroups) }
    }

/** GitHub Packages repository for [owner]/[repo], authenticated via `GITHUB_USER` and `GITHUB_TOKEN`. */
fun RepositoryHandler.github(project: Project, owner: String, repo: String) =
    maven("https://maven.pkg.github.com/$owner/$repo") {
        name = "GithubPackages"
        credentials { credentials ->
            credentials.username = project.property("GITHUB_USER", "github.user")
            credentials.password = project.property("GITHUB_TOKEN", "github.token")
        }
    }
