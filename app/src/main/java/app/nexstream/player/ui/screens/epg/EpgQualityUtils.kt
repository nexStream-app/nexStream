package app.nexstream.player.ui.screens.epg

val EPG_QUALITY_RANK = mapOf(
    "4K" to 6, "UHD" to 6, "2160P" to 6,
    "FHD" to 5, "1080P" to 5,
    "HD" to 4, "720P" to 4,
    "576P" to 3, "480P" to 2, "SD" to 1
)

val EPG_SUFFIX_RE = Regex(
    """[\s._\-(\[](4K|UHD|2160[Pp]?|FHD|1080[Pp]?|HD|720[Pp]?|576[Pp]?|480[Pp]?|SD)[\s.)_\]\-]*$""",
    setOf(RegexOption.IGNORE_CASE)
)

fun epgQualityTag(name: String): String? {
    val pipe = name.split("|").map { it.trim() }.filter { it.isNotEmpty() }
    if (pipe.size >= 2 && pipe.last().uppercase() in EPG_QUALITY_RANK) return pipe.last().uppercase()
    return EPG_SUFFIX_RE.find(name)?.groupValues?.getOrNull(1)?.uppercase()
}

fun epgQualityBaseName(name: String): String {
    val pipe = name.split("|").map { it.trim() }.filter { it.isNotEmpty() }
    if (pipe.size >= 2 && pipe.last().uppercase() in EPG_QUALITY_RANK) return pipe.first()
    return EPG_SUFFIX_RE.replace(name, "").trim()
}

fun epgQualityRank(name: String) = EPG_QUALITY_RANK[epgQualityTag(name)] ?: 0
