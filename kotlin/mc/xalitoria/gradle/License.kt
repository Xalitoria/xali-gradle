package mc.xalitoria.gradle

import java.io.File

internal data class LicenseInfo(
    val spdx: String,
    val name: String,
    val url: String,
)

/** Locates a project's `LICENSE` file (subproject first, then module root) and recognizes GNU GPL/LGPL v3 headers. */
internal object License {
    val GPL_3 = LicenseInfo(
        spdx = "GPL-3.0-or-later",
        name = "GNU General Public License v3.0 or later",
        url = "https://www.gnu.org/licenses/gpl-3.0.txt",
    )

    val LGPL_3 = LicenseInfo(
        spdx = "LGPL-3.0-or-later",
        name = "GNU Lesser General Public License v3.0 or later",
        url = "https://www.gnu.org/licenses/lgpl-3.0.txt",
    )

    fun find(projectDir: File, moduleDir: File): File? =
        projectDir.resolve("LICENSE").takeIf(File::isFile)
            ?: moduleDir.resolve("LICENSE").takeIf(File::isFile)

    fun describe(file: File): LicenseInfo? {
        if (!file.isFile) return null
        val head = file.useLines { lines -> lines.take(10).joinToString("\n") }
        return when {
            "GNU LESSER GENERAL PUBLIC LICENSE" in head -> LGPL_3
            "GNU GENERAL PUBLIC LICENSE" in head -> GPL_3
            else -> null
        }
    }
}
