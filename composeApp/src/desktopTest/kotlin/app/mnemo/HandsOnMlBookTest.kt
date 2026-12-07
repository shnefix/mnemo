package app.mnemo

import app.mnemo.data.db.DriverFactory
import app.mnemo.data.seed.HandsOnMlBook
import app.mnemo.data.seed.HandsOnMlBookContent
import app.mnemo.di.AppGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HandsOnMlBookTest {
    private fun graph() = AppGraph.create(DriverFactory(), dbPath = null, fuzz = null).also { runBlocking { it.seed() } }

    @Test
    fun everyChapterHasWellFormedCards() {
        val chapters = HandsOnMlBookContent.chapters
        assertEquals(((1..16) + (18..19)).toList(), chapters.map { it.number })
        chapters.forEach { ch ->
            assertTrue(ch.cards.size >= 10, "chapter ${ch.number}: only ${ch.cards.size} cards")
            ch.cards.forEach { c ->
                assertTrue(c.title.isNotBlank() && c.question.isNotBlank() && c.answer.isNotBlank(), "chapter ${ch.number}: ${c.title}")
                assertTrue(c.difficulty in setOf("Easy", "Medium", "Hard"), "${c.title}: ${c.difficulty}")
                assertTrue("```mermaid" !in c.answer && "![](" !in c.answer, "${c.title}: unsupported markup")
            }
            // Cards are matched by their front within a deck, so fronts must be unique.
            val fronts = HandsOnMlBook.cards(ch).map { it.fields.getValue("Front") }
            assertEquals(fronts.size, fronts.toSet().size, "chapter ${ch.number}: duplicate front")
        }
    }

    @Test
    fun installsOneSubDeckPerChapterOnce() =
        runBlocking {
            val g = graph()
            val total = HandsOnMlBookContent.chapters.sumOf { it.cards.size }
            assertEquals(total, HandsOnMlBook.install(g))

            val decks = g.decks.all()
            val root = decks.single { it.name == HandsOnMlBook.ROOT && it.parentId == null }
            val chapters = decks.filter { it.parentId == root.id }
            assertEquals(HandsOnMlBookContent.chapters.map { HandsOnMlBook.deckName(it) }, chapters.map { it.name }.sorted())
            chapters.forEach { deck ->
                val notes = g.notes.byDeck(deck.id)
                assertTrue(notes.isNotEmpty(), deck.name)
                assertTrue(notes.all { "hands-on-ml" in it.tags }, deck.name)
            }

            // Running it again (same content) changes nothing.
            assertEquals(0, HandsOnMlBook.install(g, fresh = false))
        }
}
