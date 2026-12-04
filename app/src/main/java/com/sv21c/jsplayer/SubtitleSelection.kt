package com.sv21c.jsplayer

/** Picks external subtitle formats consistently across local and DLNA browsing paths. */
internal fun subtitleExtensionFrom(value: String?): String? {
    if (value.isNullOrBlank()) return null
    val path = value.substringBefore('#').substringBefore('?').substringAfterLast('/')
    val extension = path.substringAfterLast('.', "").lowercase()
    return extension.takeIf { it in supportedSubtitleExtensions }
}

internal fun subtitleFormatPriority(extension: String?): Int = when (extension?.lowercase()?.removePrefix(".")) {
    "ass", "ssa" -> 0
    "smi" -> 1
    "srt" -> 2
    "vtt" -> 3
    "sub", "idx" -> 4
    else -> Int.MAX_VALUE
}

internal fun <T> preferredSubtitleCandidate(
    candidates: Iterable<T>,
    extensionOf: (T) -> String?
): T? {
    val candidateList = candidates.toList()
    return candidateList.withIndex()
        .filter { subtitleFormatPriority(extensionOf(it.value)) != Int.MAX_VALUE }
        .minWithOrNull(compareBy<IndexedValue<T>> { subtitleFormatPriority(extensionOf(it.value)) }.thenBy { it.index })
        ?.value
        ?: candidateList.firstOrNull()
}

/** Builds a sidecar URL while retaining authentication/query parameters on the media URL. */
internal fun sidecarSubtitleUrl(mediaUrl: String, extension: String): String? {
    val fragmentlessUrl = mediaUrl.substringBefore('#')
    val queryIndex = fragmentlessUrl.indexOf('?')
    val path = if (queryIndex >= 0) fragmentlessUrl.substring(0, queryIndex) else fragmentlessUrl
    val query = if (queryIndex >= 0) fragmentlessUrl.substring(queryIndex) else ""
    val dotIndex = path.lastIndexOf('.')
    if (dotIndex <= path.lastIndexOf('/')) return null
    return path.substring(0, dotIndex) + "." + extension + query
}

private val supportedSubtitleExtensions = setOf("ass", "ssa", "smi", "srt", "vtt", "sub", "idx", "txt")
