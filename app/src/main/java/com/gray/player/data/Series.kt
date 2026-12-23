package com.gray.player.data

/** Which episode of which show a file is, read from its name. */
data class Episode(val show: String, val season: Int, val number: Int)

/** What lists show: the number comes first for an episode, because the end of a long name is cut off. */
val Video.title: String get() = episode?.let { "S${it.season} E${it.number} · ${it.show}" } ?: name.substringBeforeLast('.')

internal const val SERIES = "series:"

// S01E02, s1.e2, or 1x02; not the 20x10 inside 1920x1080.
private val pattern = Regex("""(?i)(?<![a-z0-9])(?:s(\d{1,2})[ ._-]*e(\d{1,3})|(\d{1,2})x(\d{2,3}))(?!\d)""")
private val seasonFolder = Regex("""(?i)^(season|series|s)[ ._-]*\d{1,2}$""")

/** "The.Office.S02E05.720p.mkv" is episode 5 of season 2 of "The Office"; a bare "S02E05.mkv" takes its show from the folder. */
fun parseEpisode(fileName: String, folderPath: String): Episode? {
    val m = pattern.find(fileName.substringBeforeLast('.')) ?: return null
    val g = m.groupValues
    val named = fileName.take(m.range.first).replace('.', ' ').replace('_', ' ').trim(' ', '-', '[', '(')
    val show = named.ifEmpty { folderPath.trim('/').split('/').lastOrNull { it.isNotBlank() && !seasonFolder.matches(it) } ?: return null }
    return Episode(show.replace(Regex(" +"), " "), (g[1] + g[3]).toInt(), (g[2] + g[4]).toInt())
}

val Video.episode: Episode? get() = parseEpisode(name, folderPath)

/** One entry per show, its videos in the order they are watched. */
fun List<Video>.toSeries(): List<Folder> =
    mapNotNull { v -> v.episode?.let { it to v } }.groupBy { it.first.show.lowercase() }.map { (id, list) ->
        Folder(SERIES + id, list.first().first.show, "", list.sortedWith(compareBy({ it.first.season }, { it.first.number }, { it.second.name })).map { it.second })
    }

/** What plays after [video]: the rest of its show, else the rest of its folder by name, then from the start again. */
fun Library.upNext(video: Video): List<Video> {
    val list = series.firstOrNull { s -> s.videos.size > 1 && video in s.videos }?.videos
        ?: folders.firstOrNull { it.id == video.folderId }?.videos.orEmpty().sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    val i = list.indexOf(video)
    return list.drop(i + 1) + list.take(i.coerceAtLeast(0))
}
