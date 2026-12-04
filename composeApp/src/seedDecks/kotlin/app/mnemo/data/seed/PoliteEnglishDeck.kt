package app.mnemo.data.seed

import app.mnemo.data.seed.SeedInstaller.Card
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.NoteKind

/**
 * The "Polite English" catalog deck: what to say in a real situation, and why. Each card shows a
 * situation; the back gives the natural, polite answer, the version to avoid (too direct or
 * robotic), a more formal or professional version where it helps, and a short tip on when to use it.
 */
object PoliteEnglishDeck {
    const val ROOT = "Polite English"

    /** Bump when the content changes; installed cards the user has not edited are updated. */
    const val VERSION = 1

    /** A sub-deck: [avoid] labels the "don't say" line (too direct, robotic…). */
    class Section(
        val name: String,
        val tag: String,
        val avoid: String,
        val content: String,
    )

    val sections =
        listOf(
            Section("1. Polite Expressions", "polite-expressions", "Too direct", PoliteEnglishContent.POLITE),
            Section("2. Making Requests", "requests", "Too direct", PoliteEnglishContent.REQUESTS),
            Section("3. Everyday Conversations", "conversation", "Sounds awkward", PoliteEnglishContent.CONVERSATION),
            Section("4. Expressing Opinions", "opinions", "Too blunt", PoliteEnglishContent.OPINIONS),
            Section("5. Professional English", "professional", "Too direct", PoliteEnglishContent.PROFESSIONAL),
            Section("6. Asking Questions", "questions", "Too blunt", PoliteEnglishContent.QUESTIONS),
            Section("7. Apologizing & Responding", "apologies", "Sounds cold", PoliteEnglishContent.APOLOGIES),
            Section("8. Natural English", "natural", "Sounds robotic", PoliteEnglishContent.NATURAL),
        )

    suspend fun install(
        graph: AppGraph,
        fresh: Boolean = true,
    ): Int {
        val seed = SeedInstaller(graph, ROOT, fresh)
        seed.deck("", newPerDay = 10)
        sections.forEach { s ->
            seed.packs(s.name, 2, "Set", cards(s), NoteKind.Basic, listOf("english", "polite", s.tag))
        }
        return seed.commit()
    }

    /** situation | natural & polite | avoid (or -) | formal / professional (or -) | tip */
    internal fun cards(s: Section): List<Card> =
        EnglishDeck.rows(s.content).map { (situation, polite, avoid, formal, tip) ->
            val lines =
                buildList {
                    add("**$polite**")
                    if (avoid != "-") add("✗ ${s.avoid}: $avoid")
                    if (formal != "-") add("💼 More formal: $formal")
                    add("*$tip*")
                }
            Card(mapOf("Front" to "$situation\n\n*What do you say?*", "Back" to lines.joinToString("\n\n")))
        }
}
