package com.gray.player.browse

import com.gray.player.data.Folder

/** One step of the folder path shown under the Files header; [folderId] is null for the storage root. */
class Crumb(val label: String, val folderId: String?)

/** Folders without videos of their own are not in the media index, so their path is their id. */
private const val PATH = "path:"

private val Folder.cleanPath get() = path.trim('/')

/** The folders directly inside [path]. One without videos of its own stands for every video further down. */
fun foldersIn(path: String, folders: List<Folder>): List<Folder> {
    val prefix = path.trim('/').let { if (it.isEmpty()) "" else "$it/" }
    return folders.filter { it.cleanPath.length > prefix.length && it.cleanPath.startsWith(prefix) }
        .groupBy { prefix + it.cleanPath.removePrefix(prefix).substringBefore('/') }
        .flatMap { (at, below) ->
            // The phone and an SD card can both have a folder at this path.
            below.filter { it.cleanPath == at }.ifEmpty { listOf(Folder(PATH + at, at.substringAfterLast('/'), "$at/", below.flatMap { it.videos })) }
        }
}

/** The folder with this [id], or null once it is gone; one that only holds folders comes back without videos. */
fun folderAt(id: String, folders: List<Folder>): Folder? {
    folders.firstOrNull { it.id == id }?.let { return it }
    if (!id.startsWith(PATH)) return null
    val path = id.removePrefix(PATH)
    return folders.firstOrNull { it.cleanPath == path }
        ?: Folder(id, path.substringAfterLast('/'), "$path/", emptyList()).takeIf { foldersIn(path, folders).isNotEmpty() }
}

/** "Storage › Movies › 2024" for the path "Movies/2024/"; every level can be opened. */
fun crumbsFor(path: String, folders: List<Folder>): List<Crumb> {
    val parts = path.trim('/').split('/').filter { it.isNotEmpty() }
    return listOf(Crumb("Storage", null)) + parts.mapIndexed { i, part ->
        val at = parts.take(i + 1).joinToString("/")
        Crumb(part, folders.firstOrNull { it.cleanPath == at }?.id ?: (PATH + at))
    }
}
