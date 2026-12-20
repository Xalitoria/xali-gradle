package mc.xalitoria.gradle

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * The newest jar of every part, copied where it is easy to take: `build/dist` of the workspace holds each of them loose, and in the folder of
 * its part (`paper`, `velocity`, `api`, `common`) when it has one. A jar that is built again replaces the older version of itself in both.
 * Libraries, editors and the like have no part folder and are only loose.
 */
internal object Dist {
    /** The parts of a module, other than a platform, that have a folder of their own. */
    val PARTS = setOf("api", "common")

    /**
     * Puts [built] in [dist] and in [dist]`/`[part] (when there is one), and deletes the jars there that are an older version of it: the ones whose name
     * [older] matches.
     */
    fun keep(dist: File, part: String?, built: File, older: Regex) {
        for (folder in listOfNotNull(dist, part?.let { dist.resolve(it) })) {
            folder.mkdirs()
            folder.listFiles()?.forEach { existing ->
                if (existing.isFile && existing.name != built.name && older.matches(existing.name)) existing.delete()
            }
            val target = folder.resolve(built.name)
            val temp = File.createTempFile("${built.name}.", ".tmp", folder)
            try {
                built.copyTo(temp, overwrite = true)
                try {
                    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
            } catch (e: Throwable) {
                temp.delete()
                throw e
            }
        }
    }
}
