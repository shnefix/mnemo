package app.mnemo.domain.cards

/**
 * Choices written into a question ("*say / tell?*", "der, die or das?", "(with der / die / das)")
 * become buttons: [extract] takes them out of the question text, [correct] works out which one
 * the answer is.
 */
object Choices {
    data class Extracted(
        val question: String,
        val options: List<String>,
    )

    private const val OPTION = """[\p{L}'’]+(?: [\p{L}'’]+){0,2}"""

    /** A whole paragraph "say / tell?" or "see / watch / look?" (emphasis allowed around it). */
    private val slashLine = Regex("""^$OPTION(?: / $OPTION){1,3}\??$""")

    /** A whole paragraph "der, die or das?" (needs a comma, so "Tea or coffee?" stays a question). */
    private val orLine = Regex("""^$OPTION(?:, $OPTION)+,? or $OPTION\??$""")

    /** "(with der / die / das)" at the end of a line. */
    private val slashParen = Regex("""\s*\((?:with |choose |pick )?($OPTION(?: / $OPTION){1,3})\)\s*$""")

    fun extract(question: String): Extracted? {
        val paragraphs = question.split(Regex("""\n\s*\n""")).toMutableList()
        for (i in paragraphs.indices.reversed()) {
            val raw = paragraphs[i].trim()
            val bare = raw.trim('*', '_', ' ').trim()
            val options =
                when {
                    slashLine.matches(bare) -> bare.removeSuffix("?").split(" / ")
                    orLine.matches(bare) ->
                        bare
                            .removeSuffix("?")
                            .split(Regex(""",? or |, """))
                    else -> null
                }
            if (options != null) {
                paragraphs.removeAt(i)
                return Extracted(paragraphs.joinToString("\n\n").trim(), options.map { it.trim() })
            }
            val lines = raw.lines()
            val last = lines.last()
            val m = slashParen.find(last)
            if (m != null) {
                val kept = last.removeRange(m.range).trimEnd()
                paragraphs[i] = (lines.dropLast(1) + kept).joinToString("\n")
                return Extracted(paragraphs.joinToString("\n\n").trim(), m.groupValues[1].split(" / ").map { it.trim() })
            }
        }
        return null
    }

    /**
     * The option the answer is, or null when it can't be told (none or several fit). The answer
     * is the typed-answer [expected] text, else the first bold text of [answer], else its first line.
     */
    fun correct(
        options: List<String>,
        answer: String,
        expected: String?,
    ): String? {
        val target =
            normal(
                expected ?: bold.find(answer)?.groupValues?.get(1) ?: answer
                    .trim()
                    .lineSequence()
                    .firstOrNull()
                    .orEmpty(),
            )
        if (target.isEmpty()) return null
        val fits = options.filter { o -> fits(normal(o), target) }
        return fits.singleOrNull()
    }

    private val bold = Regex("""\*\*(.+?)\*\*""")

    private fun normal(s: String): String =
        s
            .replace(Regex("""[*_`#>]"""), "")
            .replace('’', '\'')
            .trim()
            .trimEnd('.', '!', '?', ',')
            .lowercase()

    private fun fits(
        option: String,
        target: String,
    ): Boolean =
        target == option ||
            target.startsWith("$option ") ||
            target in inflections(option)

    private fun inflections(word: String): Set<String> {
        val forms = mutableSetOf(word + "s", word + "es", word + "ed", word + "d", word + "ing")
        if (word.endsWith("e")) forms += word.dropLast(1) + "ing"
        if (word.endsWith("y")) forms += listOf(word.dropLast(1) + "ies", word.dropLast(1) + "ied")
        irregular[word]?.let { forms += it }
        return forms
    }

    private val irregular =
        mapOf(
            "say" to listOf("said"),
            "tell" to listOf("told"),
            "steal" to listOf("stole", "stolen"),
            "lose" to listOf("lost"),
            "bring" to listOf("brought"),
            "take" to listOf("took", "taken"),
            "make" to listOf("made"),
            "do" to listOf("did", "done", "does"),
            "see" to listOf("saw", "seen"),
            "hear" to listOf("heard"),
            "rise" to listOf("rose", "risen"),
            "lie" to listOf("lay", "lain", "lying"),
            "lay" to listOf("laid"),
            "lend" to listOf("lent"),
            "know" to listOf("knew", "known"),
            "meet" to listOf("met"),
            "win" to listOf("won"),
            "beat" to listOf("beaten"),
            "teach" to listOf("taught"),
            "learn" to listOf("learnt"),
            "speak" to listOf("spoke", "spoken"),
            "fit" to listOf("fitted"),
        )
}
