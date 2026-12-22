package com.gray.player.browse

/** One step of the folder path shown under the Files header; [folderId] is null when no folder holds videos at that level. */
class Crumb(val label: String, val folderId: String?, val isRoot: Boolean = false)

/**
 * "Storage › Movies › 2024" for the path "Movies/2024/". [idAt] finds the folder whose path is the given
 * prefix ("Movies"), so only levels that really are folders can be jumped to.
 */
fun crumbsFor(path: String, idAt: (String) -> String?): List<Crumb> {
    val parts = path.trim('/').split('/').filter { it.isNotEmpty() }
    return listOf(Crumb("Storage", null, isRoot = true)) +
        parts.mapIndexed { i, part -> Crumb(part, idAt(parts.take(i + 1).joinToString("/"))) }
}
