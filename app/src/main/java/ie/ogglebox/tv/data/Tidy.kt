package ie.ogglebox.tv.data

/** Rules for keeping a huge IPTV channel list tidy. */
object Tidy {
    private val irish = Regex("""(^|[^A-Z])(IE|IRL|IRELAND|IRISH|EIRE)([^A-Z]|$)""")
    private val uk = Regex("""(^|[^A-Z])(UK|GB|BRITISH|BRITAIN|ENGLAND|SCOTLAND|WALES)([^A-Z]|$)""")
    private val adult = Regex("""(ADULT|XXX|18\+|PORN)""")

    /** 0 = Irish, 1 = UK, 2 = everything else. */
    fun rank(name: String): Int {
        val n = name.uppercase()
        return when {
            irish.containsMatchIn(n) -> 0
            uk.containsMatchIn(n) -> 1
            else -> 2
        }
    }

    fun sort(categories: List<Category>, homeFirst: Boolean): List<Category> =
        if (!homeFirst) categories else categories.withIndex().sortedWith(compareBy({ rank(it.value.name) }, { it.index })).map { it.value }

    /** First-run suggestion: keep Irish and UK groups plus the big general ones; hide adult groups. */
    fun suggestedHidden(categories: List<Category>): Set<String> =
        categories.filter { adult.containsMatchIn(it.name.uppercase()) }.map { it.id }.toSet()

    const val DEAD_AFTER = 3
}
