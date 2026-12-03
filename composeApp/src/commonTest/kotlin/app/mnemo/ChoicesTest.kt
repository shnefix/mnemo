package app.mnemo

import app.mnemo.data.repo.DueCounts
import app.mnemo.data.seed.EnglishDeck
import app.mnemo.data.seed.GermanA0Content
import app.mnemo.data.seed.GermanA0Deck
import app.mnemo.domain.cards.Choices
import app.mnemo.domain.language.ArabicGloss
import app.mnemo.domain.model.Deck
import app.mnemo.domain.model.DeckSettings
import app.mnemo.ui.decks.DeckRow
import app.mnemo.ui.decks.searchDecks
import app.mnemo.ui.review.guessLanguage
import app.mnemo.ui.review.spokenText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChoicesTest {
    @Test
    fun takesSlashChoicesOutOfTheQuestion() {
        val c = Choices.extract("**He …… me he was tired.**\n\n*say / tell?*")!!
        assertEquals("**He …… me he was tired.**", c.question)
        assertEquals(listOf("say", "tell"), c.options)
        assertEquals("tell", Choices.correct(c.options, "He **told** me he was tired.\n\n*rule*", null))
    }

    @Test
    fun germanArticlesBecomeChoices() {
        val drill = Choices.extract("# 📕\n\n…… Buch\n\nder, die or das?")!!
        assertEquals(listOf("der", "die", "das"), drill.options)
        assertEquals("# 📕\n\n…… Buch", drill.question)
        assertEquals("das", Choices.correct(drill.options, "das", "das"))

        val noun = Choices.extract("# 📕\n\nWhat is this called in German? (with der / die / das)")!!
        assertEquals("# 📕\n\nWhat is this called in German?", noun.question)
        assertEquals("das", Choices.correct(noun.options, "**das Buch**\n\nbook", null))
    }

    @Test
    fun ordinaryQuestionsStayAsTheyAre() {
        assertNull(Choices.extract("You meet someone.\n\n*What do you say?*"))
        assertNull(Choices.extract("Tea or coffee?"))
        assertNull(Choices.extract("# 🏃\n\nWhat is this person doing? (in German)"))
        assertNull(Choices.extract("**fahren** — to drive\n\nich …… · du …… · er/sie ……"))
    }

    @Test
    fun picksTheRightOptionFromInflectedAnswers() {
        assertEquals("affect", Choices.correct(listOf("affect", "effect"), "The weather **affects** my mood.", null))
        assertEquals("steal", Choices.correct(listOf("rob", "steal"), "Someone **stole** my bike.", null))
        assertEquals("a little", Choices.correct(listOf("little", "a little"), "I speak **a little** French.", null))
        assertEquals("hard", Choices.correct(listOf("hard", "hardly"), "She works **hard**.", null))
        assertEquals("am used to", Choices.correct(listOf("used to", "am used to"), "I **am used to** it.", null))
    }

    @Test
    fun arabicOnlyForListedHardWords() {
        assertEquals("على الرغم من (+ اسم)", ArabicGloss.lookup("**Despite**"))
        assertEquals(ArabicGloss.lookup("tell"), ArabicGloss.lookup("told"))
        assertTrue(ArabicGloss.lookup("cope (with)") != null)
        assertNull(ArabicGloss.lookup("table"))
        assertEquals(2, ArabicGloss.find(listOf("say", "tell", "table")).size)
    }

    @Test
    fun voiceTextHasNoMarkdownOrEmoji() {
        assertEquals("das Buch", spokenText("**das Buch**"))
        assertEquals("What is this called in German?", spokenText("# 📕\n\nWhat is this called in German?"))
        assertEquals("de", guessLanguage("German (A0)"))
        assertNull(guessLanguage("AI & ML"))
    }

    @Test
    fun deckSearchMatchesWordsInAnyOrder() {
        fun row(
            id: Long,
            path: String,
        ) = DeckRow(
            Deck(id = id, parentId = null, name = path.substringAfterLast("::"), settings = DeckSettings(), createdAt = 0).also {
                it.path =
                    path
            },
            depth = path.count { it == ':' } / 2,
            due = DueCounts(0, 0, 0),
            cardCount = 0,
            mastery = 0.0,
        )
        val rows = listOf(row(1, "German (A0)"), row(2, "German (A0)::1. Name it::Things first"), row(3, "English (B1–B2)"))
        assertEquals(listOf(2L), searchDecks(rows, "things german").map { it.deck.id })
        assertEquals(listOf(1L, 2L), searchDecks(rows, "GERMAN a0").map { it.deck.id })
        assertTrue(searchDecks(rows, "  ").isEmpty())
    }

    @Test
    fun everyBuiltInChoiceCardKnowsItsAnswer() {
        val cards =
            EnglishDeck.pairCards() + GermanA0Deck.articleCards() + GermanA0Deck.nounCards(GermanA0Content.THINGS)
        val unknown =
            cards.mapNotNull { card ->
                val front = card.fields.getValue("Front")
                val c = Choices.extract(front) ?: return@mapNotNull "no choices: $front"
                val right = Choices.correct(c.options, card.fields.getValue("Back"), null)
                if (right == null) "${c.options} → ${card.fields.getValue("Back").lineSequence().first()}" else null
            }
        assertTrue(unknown.isEmpty(), unknown.joinToString("\n"))
    }
}
