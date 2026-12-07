package ie.ogglebox.tv.data

/** Turns IPTV list names like "INT - Irish", "UK ~ Entertainment" or "DS-AfricaMagic FHD" into clean ones. */
object Names {
    private val acronyms = setOf(
        "UK", "US", "USA", "IE", "EU", "TV", "HD", "UHD", "4K", "BBC", "ITV", "RTÉ", "TG4", "CNN", "ESPN", "BT", "TNT", "MTV", "AMC",
        "HBO", "NBC", "ABC", "CBS", "GAA", "NFL", "NBA", "NHL", "MLB", "UFC", "WWE", "F1", "EPL", "PPV", "VOD", "RT", "DAZN",
        "LFC", "MUTV", "EWTN", "GB", "NI", "PBS", "CBBC", "S4C", "STV", "UTV", "E4", "W", "QVC", "NHK", "CGTN", "DW", "VH1", "BET",
    )
    private val groupNoise = setOf("INT", "VIP", "DS", "HQ", "FHD", "SD", "HEVC", "H265", "RAW", "BACKUP")
    private val channelPrefix = Regex(
        """^\s*(UK|IE|IRL|US|USA|DS|INT|VIP|EU|CA|AU|NZ|FR|DE|ES|IT|NL|PT|AF|AR|IN|PK|TR|PL)\s*[:|\-~•]+\s*""",
        RegexOption.IGNORE_CASE,
    )
    private val bracketTag = Regex("""\s*[\[(](FHD|HD|SD|HEVC|H265|RAW|50FPS|60FPS|MULTI|BACKUP|VIP)[\])]""", RegexOption.IGNORE_CASE)
    private val qualitySuffix = Regex("""\s+(FHD|HD|SD|HEVC|H265|RAW|50FPS|60FPS)$""", RegexOption.IGNORE_CASE)
    private val separators = Regex("""[~|•►▶»«*#=_]+|\s[-–—:]+\s|^\s*[-–—:]+|[-–—:]+\s*$""")

    private fun word(w: String): String {
        val up = w.uppercase()
        if (up == "RTE") return "RTÉ"
        if (up in acronyms) return up
        return if (w.length >= 3 && w == up && w.any { it.isLetter() }) w.lowercase().replaceFirstChar { it.titlecase() } else w
    }

    private fun tidyWords(s: String) = s.split(Regex("\\s+")).filter { it.isNotBlank() }
        .joinToString(" ") { w -> w.split('-').joinToString("-") { word(it) } }

    fun group(raw: String): String {
        val cleaned = raw.replace(separators, " ")
            .split(Regex("\\s+")).filter { it.isNotBlank() && it.uppercase() !in groupNoise && it.any(Char::isLetterOrDigit) }
            .joinToString(" ")
        return tidyWords(cleaned).ifBlank { raw.trim() }
    }

    fun channel(raw: String): String {
        var s = raw.trim()
        val noPrefix = s.replace(channelPrefix, "")
        if (noPrefix.length >= 2 && noPrefix.any { it.isLetter() }) s = noPrefix
        s = s.replace(bracketTag, "")
        repeat(2) { s = s.replace(qualitySuffix, "") }
        s = s.replace(Regex("[~|]+"), " ").trim()
        return tidyWords(s).ifBlank { raw.trim() }
    }
}
