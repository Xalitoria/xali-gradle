package mc.xalitoria.gradle

import mc.xalitoria.gradle.repo.PAPERMC_GROUPS
import mc.xalitoria.gradle.repo.Serves
import mc.xalitoria.gradle.repo.XALI_GROUPS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RepositoriesTest {
    private val declared = linkedMapOf(
        "xalitoria-releases" to "https://maven.xali.host/releases",
        "xalitoria-snapshots" to "https://maven.xali.host/snapshots",
        "MavenRepo" to "https://maven-central.storage-download.googleapis.com/maven2/",
        "papermc-releases" to "https://repo.papermc.io/repository/maven-releases",
        "HelpChat-releases" to "https://repo.extendedclip.com/releases",
    )

    private val filters = mapOf(
        "xalitoria-releases" to Serves(XALI_GROUPS, snapshots = false),
        "xalitoria-snapshots" to Serves(XALI_GROUPS, releases = false),
        "MavenRepo" to Serves(excludeGroups = XALI_GROUPS),
        "papermc-releases" to Serves(PAPERMC_GROUPS, snapshots = false),
        "HelpChat-releases" to Serves(listOf("me.clip"), snapshots = false),
    )

    private fun selected(vararg coords: String): List<String> =
        filterRepositories(declared, coords.toList()) { repo, group, version ->
            filters[repo]?.accepts(group, version) ?: true
        }.keys.toList()

    @Test
    fun `loader keeps only repositories matching resolved coordinates`() {
        assertEquals(
            listOf("xalitoria-releases", "MavenRepo"),
            selected("com.xalitoria.util:paper:0.13.0", "org.jetbrains.exposed:exposed-core:1.6.1"),
        )
        assertEquals(
            listOf("MavenRepo"),
            selected("com.charleskorn.kaml:kaml-jvm:0.104.0"),
        )
        assertEquals(
            listOf("xalitoria-releases"),
            selected("com.xalitoria.util:link:0.1.2"),
        )
        assertEquals(
            listOf("xalitoria-snapshots"),
            selected("com.xalitoria.util:link:0.2.0-SNAPSHOT"),
        )
    }

    @Test
    fun `unfiltered custom repositories are preserved in declaration order`() {
        val withCustom = linkedMapOf(
            "xalitoria-releases" to "https://maven.xali.host/releases",
            "custom" to "https://repo.example.com/maven",
        )
        val result = filterRepositories(withCustom, listOf("com.example:lib:1.0:sha256")) { repo, group, version ->
            filters[repo]?.accepts(group, version) ?: true
        }
        assertEquals(listOf("custom"), result.keys.toList())
    }

    @Test
    fun `what a repository serves`() {
        val xali = Serves(listOf("com.xalitoria", "net.xalitoria"), snapshots = false)
        assertTrue(xali.accepts("com.xalitoria", "1.0"))
        assertTrue(xali.accepts("com.xalitoria.util", "1.0"))
        assertFalse(xali.accepts("com.xalitoriax", "1.0"))
        assertFalse(xali.accepts("com.xalitoria", "1.0-SNAPSHOT"))
        assertFalse(Serves(releases = false).accepts("any", "1.0"))
        assertTrue(Serves(releases = false).accepts("any", "1.0-SNAPSHOT"))
        val central = Serves(excludeGroups = XALI_GROUPS)
        assertFalse(central.accepts("com.xalitoria.util", "0.13.0"))
        assertTrue(central.accepts("org.jetbrains.kotlin", "2.4.21"))
        val jitpack = Serves(regex = """com\.github\.(?!NuVotifier\b).*""")
        assertTrue(jitpack.accepts("com.github.owner", "1"))
        assertFalse(jitpack.accepts("com.github.NuVotifier", "1"))
        assertTrue(Serves().accepts("anything", "1"))
    }
}
