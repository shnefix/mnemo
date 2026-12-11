package app.mnemo

import app.mnemo.data.catalog.DeckCatalog
import app.mnemo.data.catalog.DeckPack
import app.mnemo.data.catalog.PackDeck
import app.mnemo.data.catalog.PackNote
import app.mnemo.data.db.DriverFactory
import app.mnemo.data.io.JsonBackup
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.DeckSettings
import app.mnemo.domain.scheduler.FsrsParameters
import app.mnemo.platform.Clock
import app.mnemo.platform.deleteAppFile
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What used to stay on one phone: scheduler weights (audit N6) and catalog decks that came by sync (N7). */
class SyncSettingsTest {
    private class TestClock(
        var time: Long,
    ) : Clock {
        override fun now(): Long = time
    }

    private fun graph(clock: Clock): AppGraph =
        AppGraph.create(DriverFactory(), dbPath = null, clock = clock, fuzz = null).also { runBlocking { it.seed() } }

    @Test
    fun fittedWeightsReachTheOtherPhoneAndTheNewerChoiceWins() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(clock)
            val b = graph(clock)
            try {
                val fitted =
                    FsrsParameters(
                        FsrsParameters.DEFAULT.w
                            .copyOf()
                            .also { it[0] = 0.5 },
                    )
                clock.time += 1000
                a.setParameters(fitted)
                JsonBackup.merge(b, JsonBackup.export(a))
                assertTrue(b.usesCustomParameters, "B schedules with A's fitted weights")
                assertEquals(0.5, b.fsrs.parameters.w[0])

                clock.time += 1000
                b.setParameters(null) // reset to the defaults on B, later
                JsonBackup.merge(a, JsonBackup.export(b))
                assertFalse(a.usesCustomParameters, "the later reset wins on A")

                // An older snapshot does not bring old weights back.
                JsonBackup.merge(
                    a,
                    JsonBackup.export(a).replace("\"fsrsWeightsChangedAt\":${a.fsrsChangedAt}", "\"fsrsWeightsChangedAt\":1"),
                )
                assertFalse(a.usesCustomParameters)
            } finally {
                // The weights also live in the shared test prefs: leave the defaults for other tests.
                a.setParameters(null, 0)
            }
        }

    @Test
    fun aCatalogUpdateOnAPhoneThatGotTheDeckBySyncKeepsDeletionsDeleted() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(clock)
            val b = graph(clock)
            val id = "sync-test-${System.nanoTime()}"

            fun note(front: String) = PackNote(deck = "", fields = mapOf("Front" to front, "Back" to "b"))
            val v1 = DeckPack(id, 1, "Catalog $id", listOf(PackDeck("", DeckSettings())), listOf(note("one"), note("two"), note("three")))
            DeckCatalog.install(a, v1)
            JsonBackup.merge(b, JsonBackup.export(a))
            // B never installed it itself: no saved copy of the pack there.
            deleteAppFile("catalog/$id.json")
            val two =
                b.db.noteQueries
                    .selectAll()
                    .executeAsList()
                    .first { "\"two\"" in it.fields_json }
            clock.time += 1000
            b.notes.delete(two.id)

            DeckCatalog.install(b, v1.copy(version = 2))
            val fronts =
                b.db.noteQueries
                    .selectAll()
                    .executeAsList()
                    .map { it.fields_json }
            assertFalse(fronts.any { "\"two\"" in it }, "the deleted card stays deleted")
            assertTrue(fronts.any { "\"one\"" in it } && fronts.any { "\"three\"" in it })
            deleteAppFile("catalog/$id.json")
        }
}
