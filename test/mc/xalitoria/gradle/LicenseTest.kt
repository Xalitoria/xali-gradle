package mc.xalitoria.gradle

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LicenseTest {
    private val root: File = Files.createTempDirectory("license").toFile()

    @AfterTest
    fun clean() {
        root.deleteRecursively()
    }

    @Test
    fun `subproject license overrides module license`() {
        val module = root.resolve("chat").also(File::mkdirs)
        val api = module.resolve("api").also(File::mkdirs)
        val paper = module.resolve("paper").also(File::mkdirs)
        module.resolve("LICENSE").writeText("                    GNU GENERAL PUBLIC LICENSE\n                       Version 3, 29 June 2007\n")
        api.resolve("LICENSE").writeText("                   GNU LESSER GENERAL PUBLIC LICENSE\n                       Version 3, 29 June 2007\n")

        assertEquals(License.LGPL_3, License.describe(License.find(api, module)!!))
        assertEquals(License.GPL_3, License.describe(License.find(paper, module)!!))
    }

    @Test
    fun `returns null when license is missing or unrecognized`() {
        val empty = root.resolve("empty").also(File::mkdirs)
        assertNull(License.find(empty, empty))

        val other = empty.resolve("LICENSE").also { it.writeText("Custom License\n") }
        assertNull(License.describe(other))
    }
}
