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
    fun `recognizes MPL 2_0 subproject overriding GPL module license`() {
        val module = root.resolve("chat-mpl").also(File::mkdirs)
        val api = module.resolve("api").also(File::mkdirs)
        module.resolve("LICENSE").writeText("                    GNU GENERAL PUBLIC LICENSE\n                       Version 3, 29 June 2007\n")
        api.resolve("LICENSE").writeText("Mozilla Public License Version 2.0\n==================================\n")

        assertEquals(License.MPL_2, License.describe(License.find(api, module)!!))
        assertEquals(License.GPL_3, License.describe(License.find(module, module)!!))
    }

    @Test
    fun `finds companion GPL v3 file for LGPL v3 subproject or standalone repo`() {
        val module = root.resolve("legacy").also(File::mkdirs)
        val api = module.resolve("api").also(File::mkdirs)
        val gpl = module.resolve("LICENSE").also {
            it.writeText("                    GNU GENERAL PUBLIC LICENSE\n                       Version 3, 29 June 2007\n")
        }
        api.resolve("LICENSE").writeText("                   GNU LESSER GENERAL PUBLIC LICENSE\n                       Version 3, 29 June 2007\n")
        assertEquals(gpl, License.findCompanionGpl(api, module))

        val standalone = root.resolve("standalone").also(File::mkdirs)
        standalone.resolve("LICENSE").writeText("                   GNU LESSER GENERAL PUBLIC LICENSE\n                       Version 3, 29 June 2007\n")
        assertNull(License.findCompanionGpl(standalone, standalone))
        val copying = standalone.resolve("COPYING").also {
            it.writeText("                    GNU GENERAL PUBLIC LICENSE\n                       Version 3, 29 June 2007\n")
        }
        assertEquals(copying, License.findCompanionGpl(standalone, standalone))
    }

    @Test
    fun `returns null when license is missing or unrecognized`() {
        val empty = root.resolve("empty").also(File::mkdirs)
        assertNull(License.find(empty, empty))

        val other = empty.resolve("LICENSE").also { it.writeText("Custom License\n") }
        assertNull(License.describe(other))
    }
}
