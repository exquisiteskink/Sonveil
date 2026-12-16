package app.sonveil.music.data.remote

/**
 * Popularity and biography from the user's own server only.
 * No third-party lookups (Deezer / MusicBrainz / Wikipedia).
 */
class MetadataRepository(
    private val client: SubsonicClient,
) {
    suspend fun popularLibrarySongs(
        artistName: String,
        artistId: String? = null,
        librarySongs: List<Song> = emptyList(),
        count: Int = 20,
    ): List<Song> {
        val serverTop = suspendRunCatching { client.getTopSongs(artistName, count) }.getOrDefault(emptyList())
        if (serverTop.size >= 5) {
            return serverTop.take(count).distinctBy { it.id }
        }

        val candidates = if (librarySongs.isNotEmpty()) librarySongs else suspendRunCatching {
            client.search3(
                query = artistName,
                artistCount = 0,
                albumCount = 0,
                songCount = 80,
            ).song
        }.getOrDefault(emptyList())
        val searchHits = candidates.filter { song -> matchesArtist(song, artistId, artistName) }

        val merged = LinkedHashMap<String, Song>()
        serverTop.forEach { merged.putIfAbsent(it.id, it) }
        searchHits
            .sortedByDescending { it.playCount }
            .forEach { merged.putIfAbsent(it.id, it) }
        val result = merged.values.toList()
        return result.take(count)
    }

    suspend fun biography(artistName: String, serverBio: String?): String? {
        val cleaned = serverBio
            ?.replace(Regex("<[^>]+>"), " ")
            ?.let(::decodeHtmlEntities)
            ?.replace('\u00A0', ' ')
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
        return cleaned?.takeIf { it.isNotBlank() }
    }

    private fun matchesArtist(song: Song, artistId: String?, artistName: String): Boolean {
        val requestedId = artistId?.trim().orEmpty()
        val songId = song.artistId?.trim().orEmpty()
        if (requestedId.isNotEmpty() && songId.isNotEmpty()) {
            return requestedId == songId
        }
        val wanted = normalizeArtistName(artistName)
        val actual = normalizeArtistName(song.artist)
        return wanted.isNotEmpty() && wanted == actual
    }

    private fun normalizeArtistName(value: String?): String =
        FEATURING_SUFFIX.replace(value.orEmpty(), "")
            .trim()
            .replace(Regex("\\s+"), " ")
            .lowercase()

    private fun decodeHtmlEntities(value: String): String = HTML_ENTITY_REGEX.replace(value) { match ->
        val hex = match.groups[1]?.value
        val decimal = match.groups[2]?.value
        val name = match.groups[3]?.value?.lowercase()
        val codePoint = when {
            hex != null -> hex.toIntOrNull(16)
            decimal != null -> decimal.toIntOrNull()
            else -> null
        }
        when {
            codePoint != null && Character.isValidCodePoint(codePoint) ->
                String(Character.toChars(codePoint))
            name != null -> HTML_ENTITIES[name] ?: match.value
            else -> match.value
        }
    }

    private companion object {
        val FEATURING_SUFFIX = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
        val HTML_ENTITY_REGEX = Regex("""&#(?:x([0-9a-fA-F]+)|(\d+));|&([a-zA-Z][a-zA-Z0-9]+);""")
        val HTML_ENTITIES = mapOf(
            "amp" to "&",
            "lt" to "<",
            "gt" to ">",
            "quot" to "\"",
            "apos" to "'",
            "nbsp" to " ",
            "ndash" to "–",
            "mdash" to "—",
            "hellip" to "…",
            "lsquo" to "‘",
            "rsquo" to "’",
            "ldquo" to "“",
            "rdquo" to "”",
            "copy" to "©",
            "reg" to "®",
            "trade" to "™",
            "eacute" to "é",
            "egrave" to "è",
            "aacute" to "á",
            "iacute" to "í",
            "oacute" to "ó",
            "uacute" to "ú",
            "ntilde" to "ñ",
            "uuml" to "ü",
            "ouml" to "ö",
            "auml" to "ä",
            "szlig" to "ß",
            "ccedil" to "ç",
        )
    }
}
