package mc.xalitoria.gradle

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DistTest {
    private val root: File = Files.createTempDirectory("dist").toFile()
    private val dist = root.resolve("dist")

    @AfterTest
    fun clean() {
        root.deleteRecursively()
    }

    private fun jar(name: String): File = root.resolve("libs").also { it.mkdirs() }.resolve(name).also { it.writeText(name) }

    /** What the conventions plugin matches the older versions of a jar with. */
    private fun older(prefix: String, suffix: String) = Regex("^" + Regex.escape(prefix) + """\d+\.\d+[^-]*""" + Regex.escape(suffix) + "$")

    private fun names(folder: File) = folder.list()!!.sorted()

    @Test
    fun `a jar is loose and in the folder of its part`() {
        Dist.keep(dist, "paper", jar("xali-chat-1.3.0-paper.jar"), older("xali-chat-", "-paper.jar"))
        assertEquals(listOf("xali-chat-1.3.0-paper.jar", "paper").sorted(), names(dist))
        assertEquals(listOf("xali-chat-1.3.0-paper.jar"), names(dist.resolve("paper")))
    }

    @Test
    fun `a jar of no part is only loose`() {
        Dist.keep(dist, null, jar("xali-util-0.8.0.jar"), older("xali-util-", ".jar"))
        assertEquals(listOf("xali-util-0.8.0.jar"), names(dist))
    }

    @Test
    fun `a newer version replaces the older one in both places and nothing else`() {
        Dist.keep(dist, "paper", jar("xali-chat-1.3.0-paper.jar"), older("xali-chat-", "-paper.jar"))
        Dist.keep(dist, "paper", jar("xali-menu-0.9.0-paper.jar"), older("xali-menu-", "-paper.jar"))
        Dist.keep(dist, "velocity", jar("xali-chat-1.3.0-velocity.jar"), older("xali-chat-", "-velocity.jar"))
        Dist.keep(dist, "paper", jar("xali-chat-1.4.0-paper.jar"), older("xali-chat-", "-paper.jar"))
        assertEquals(
            listOf("paper", "velocity", "xali-chat-1.3.0-velocity.jar", "xali-chat-1.4.0-paper.jar", "xali-menu-0.9.0-paper.jar"),
            names(dist),
        )
        assertEquals(listOf("xali-chat-1.4.0-paper.jar", "xali-menu-0.9.0-paper.jar"), names(dist.resolve("paper")))
        assertEquals(listOf("xali-chat-1.3.0-velocity.jar"), names(dist.resolve("velocity")))
    }

    @Test
    fun `a library is not taken for the older version of another jar of its module`() {
        Dist.keep(dist, null, jar("xali-util-0.8.0.jar"), older("xali-util-", ".jar"))
        Dist.keep(dist, null, jar("xali-util-color-0.3.0.jar"), older("xali-util-color-", ".jar"))
        assertEquals(listOf("xali-util-0.8.0.jar", "xali-util-color-0.3.0.jar"), names(dist))
        assertTrue(Dist.PARTS == setOf("api", "common"))
    }
}
