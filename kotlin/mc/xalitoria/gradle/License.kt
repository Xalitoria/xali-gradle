package mc.xalitoria.gradle

import java.io.File

internal data class LicenseInfo(
    val spdx: String,
    val name: String,
    val url: String,
)

/** Locates a project's `LICENSE` file (subproject first, then module root) and recognizes GNU GPL/LGPL v3 and MPL 2.0 headers. */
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

    val MPL_2 = LicenseInfo(
        spdx = "MPL-2.0",
        name = "Mozilla Public License Version 2.0",
        url = "https://mozilla.org/MPL/2.0/",
    )

    fun find(projectDir: File, moduleDir: File): File? =
        projectDir.resolve("LICENSE").takeIf(File::isFile)
            ?: moduleDir.resolve("LICENSE").takeIf(File::isFile)

    /** Locates the companion GPL v3 text required alongside an LGPL v3 distribution, if present. */
    fun findCompanionGpl(projectDir: File, moduleDir: File): File? =
        sequenceOf(
            projectDir.resolve("COPYING"),
            projectDir.resolve("LICENSE.GPL"),
            moduleDir.resolve("COPYING"),
            moduleDir.resolve("LICENSE.GPL"),
            moduleDir.resolve("LICENSE"),
        ).distinct().firstOrNull { it.isFile && describe(it) == GPL_3 }

    fun describe(file: File): LicenseInfo? {
        if (!file.isFile) return null
        val head = file.useLines { lines -> lines.take(10).joinToString("\n") }
        return when {
            "GNU LESSER GENERAL PUBLIC LICENSE" in head -> LGPL_3
            "GNU GENERAL PUBLIC LICENSE" in head -> GPL_3
            "Mozilla Public License Version 2.0" in head -> MPL_2
            else -> null
        }
    }
}
