package app.mnemo

import app.mnemo.data.catalog.CatalogEntry
import app.mnemo.data.catalog.CatalogIndex
import app.mnemo.data.catalog.CatalogSample
import app.mnemo.data.catalog.DeckCatalog
import app.mnemo.data.catalog.DeckPack
import app.mnemo.data.catalog.PackDeck
import app.mnemo.data.catalog.PackEdge
import app.mnemo.data.catalog.PackGraph
import app.mnemo.data.catalog.PackMedia
import app.mnemo.data.catalog.PackNote
import app.mnemo.data.catalog.PackTopic
import app.mnemo.data.db.DriverFactory
import app.mnemo.data.seed.AiDeck
import app.mnemo.data.seed.AiEngineeringBook
import app.mnemo.data.seed.EnglishB2Deck
import app.mnemo.data.seed.EnglishDeck
import app.mnemo.data.seed.GermanA0Deck
import app.mnemo.data.seed.GermanA1Deck
import app.mnemo.data.seed.HandsOnLlmBook
import app.mnemo.data.seed.HandsOnMlBook
import app.mnemo.data.seed.PoliteEnglishDeck
import app.mnemo.data.seed.RagCookbookBook
import app.mnemo.data.seed.SeedMedia
import app.mnemo.data.seed.StorytellingBook
import app.mnemo.data.seed.VectorDatabasesBook
import app.mnemo.di.AppGraph
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Builds the downloadable deck catalog from the deck builders in `src/seedDecks`.
 *
 * `make catalog` runs this with `-PcatalogOut=…` and writes `catalog/index.json` and
 * `catalog/decks/<id>.json`; a plain test run checks that the committed catalog is up to date and
 * that every pack installs into an empty collection.
 */
class CatalogExportTest {
    private class Source(
        val id: String,
        val root: String,
        val version: Int,
        val description: String,
        val graph: PackGraph? = null,
        val install: suspend (AppGraph) -> Unit,
    )

    private val sources =
        listOf(
            Source(
                "english",
                EnglishDeck.ROOT,
                EnglishDeck.VERSION,
                "Vocabulary, idioms, grammar, pronunciation and photo cards for B1–B2 English.",
                PackGraph(
                    parent = EnglishDeck.grammar.name,
                    cardTag = "english",
                    marker = "english-topic:",
                    topics = EnglishDeck.topics.map { (tag, name) -> PackTopic(tag, tag, name) },
                    edges = EnglishDeck.topicEdges.map { (a, b, r) -> PackEdge(a, b, r.code) },
                ),
            ) { EnglishDeck.install(it) },
            Source(
                "english-b2",
                EnglishB2Deck.ROOT,
                EnglishB2Deck.VERSION,
                "Common mistakes, work English, phrasal verbs, word families and linking words.",
            ) { EnglishB2Deck.install(it) },
            Source("german-a0", GermanA0Deck.ROOT, GermanA0Deck.VERSION, "First German words, colours, articles and phrases.") {
                GermanA0Deck.install(it)
            },
            Source("german-a1", GermanA1Deck.ROOT, GermanA1Deck.VERSION, "German A1 verbs, word order, questions and the du form.") {
                GermanA1Deck.install(it)
            },
            Source(
                "ai",
                AiDeck.ROOT,
                AiDeck.VERSION,
                "AI & machine learning: history, people, papers, formulas, diagrams and debugging.",
                PackGraph(
                    cardTag = "ai-ml",
                    marker = "ai-topic:",
                    topics = AiDeck.topics.map { (code, name) -> PackTopic(code, "ml-$code", name) },
                    edges = AiDeck.topicEdges.map { (a, b, r) -> PackEdge(a, b, r.code) },
                ),
            ) { AiDeck.install(it) },
            Source(
                "ai-engineering",
                AiEngineeringBook.ROOT,
                AiEngineeringBook.VERSION,
                "Question cards on Chip Huyen's book AI Engineering, one sub-deck per chapter.",
            ) { AiEngineeringBook.install(it) },
            Source(
                "polite-english",
                PoliteEnglishDeck.ROOT,
                PoliteEnglishDeck.VERSION,
                "Polite requests, opinions, apologies, small talk and work English: what to say, and when.",
            ) { PoliteEnglishDeck.install(it) },
            Source(
                "hands-on-llm",
                HandsOnLlmBook.ROOT,
                HandsOnLlmBook.VERSION,
                "Question cards on Alammar and Grootendorst's Hands-On Large Language Models, one sub-deck per chapter.",
            ) { HandsOnLlmBook.install(it) },
            Source(
                "rag-cookbook",
                RagCookbookBook.ROOT,
                RagCookbookBook.VERSION,
                "Question cards on Dominik Polzer's RAG with Python Cookbook, one sub-deck per chapter.",
            ) { RagCookbookBook.install(it) },
            Source(
                "vector-databases",
                VectorDatabasesBook.ROOT,
                VectorDatabasesBook.VERSION,
                "Question cards on Nitin Borwankar's Vector Databases: A Practical Introduction, one sub-deck per chapter.",
            ) { VectorDatabasesBook.install(it) },
            Source(
                "hands-on-ml",
                HandsOnMlBook.ROOT,
                HandsOnMlBook.VERSION,
                "Question cards on Aurélien Géron's Hands-On Machine Learning with Scikit-Learn and PyTorch, one sub-deck per chapter.",
            ) { HandsOnMlBook.install(it) },
            Source(
                "storytelling-data",
                StorytellingBook.ROOT,
                StorytellingBook.VERSION,
                "Question cards on Cole Nussbaumer Knaflic's Storytelling with Data, one sub-deck per chapter.",
            ) { StorytellingBook.install(it) },
        )

    private val pretty =
        Json {
            prettyPrint = true
            encodeDefaults = false
        }

    private suspend fun build(source: Source): DeckPack {
        val g = AppGraph.create(DriverFactory(), dbPath = null, fuzz = null).also { it.seed() }
        SeedMedia.used.clear()
        source.install(g)
        val decks =
            g.decks
                .all()
                .filter { it.path == source.root || it.path.startsWith(source.root + "::") }
                .sortedBy { it.id }
        val types = g.notes.noteTypes().associateBy { it.id }

        fun rel(path: String) = path.removePrefix(source.root).removePrefix("::")
        val notes =
            decks.flatMap { d ->
                g.notes.byDeck(d.id).sortedBy { it.id }.map { n ->
                    PackNote(rel(d.path), types.getValue(n.noteTypeId).kind.code, n.fields, n.tags)
                }
            }
        return DeckPack(
            id = source.id,
            version = source.version,
            root = source.root,
            decks = decks.map { PackDeck(rel(it.path), it.settings) },
            notes = notes,
            media = SeedMedia.used.map { (name, path) -> PackMedia(name, path) },
            graph = source.graph,
        )
    }

    /** The store's shelf for a deck: languages, the AI & ML deck, and the rest are books. */
    private fun categoryOf(id: String): String =
        when {
            id.startsWith("english") || id.startsWith("german") || id.startsWith("polite") -> "Languages"
            id == "ai" -> "AI & ML"
            else -> "Books"
        }

    /** A short, picture-free question card, so the store can show what the deck is like. */
    private fun sampleOf(pack: DeckPack): CatalogSample? {
        val media = Regex("""!\[|\[sound:""")
        return pack.notes
            .asSequence()
            .filter { it.kind in setOf("basic", "reversed", "type", "vocab") && it.fields.size >= 2 }
            .map { it.fields.values.toList() }
            .firstOrNull { (front, back) ->
                front.isNotBlank() && front.length <= 160 && back.length <= 360 && !media.containsMatchIn(front + back)
            }?.let { (front, back) -> CatalogSample(front.trim(), back.trim()) }
    }

    /**
     * What a new version brings, for the store's "New in vN" line. The same version keeps the line
     * it was published with; a new one counts the cards the published version did not have.
     */
    private fun changesOf(
        pack: DeckPack,
        old: CatalogEntry?,
        oldPack: DeckPack?,
    ): String {
        if (old == null || oldPack == null) return ""
        if (old.version == pack.version) return old.changes
        val before = oldPack.notes.map { it.fields }.toSet()
        val added = pack.notes.count { it.fields !in before }
        return when (added) {
            0 -> "Cards corrected and improved"
            1 -> "1 new card"
            else -> "$added new cards"
        }
    }

    @Test
    fun catalogIsUpToDateAndInstalls() =
        runBlocking {
            val repo = File(System.getProperty("mnemo.repoDir"))
            val out = System.getProperty("mnemo.catalogOut")?.let { File(repo, it).canonicalFile }
            val catalog = File(repo, "catalog")
            val entries = mutableListOf<CatalogEntry>()
            val published =
                File(catalog, "index.json")
                    .takeIf { it.exists() }
                    ?.let { DeckCatalog.json.decodeFromString(CatalogIndex.serializer(), it.readText()) }
                    ?.decks
                    ?.associateBy { it.id }
                    .orEmpty()
            sources.forEach { source ->
                val pack = build(source)
                val text = pretty.encodeToString(DeckPack.serializer(), pack) + "\n"
                val file = "decks/${source.id}.json"
                val mediaBytes = pack.media.sumOf { File(catalog, it.path).length() }
                val oldPack =
                    File(catalog, file)
                        .takeIf { it.exists() }
                        ?.let { DeckCatalog.json.decodeFromString(DeckPack.serializer(), it.readText()) }
                entries +=
                    CatalogEntry(
                        id = source.id,
                        name = source.root,
                        description = source.description,
                        version = source.version,
                        notes = pack.notes.size,
                        sizeKb = ((text.length + mediaBytes) / 1024).toInt(),
                        file = file,
                        image = "covers/${source.id}.png".takeIf { File(catalog, it).exists() },
                        category = categoryOf(source.id),
                        sample = sampleOf(pack),
                        changes = changesOf(pack, published[source.id], oldPack),
                    )
                if (out != null) {
                    File(out, file).apply { parentFile.mkdirs() }.writeText(text)
                } else {
                    assertEquals(
                        text,
                        File(catalog, file).takeIf { it.exists() }?.readText(),
                        "catalog/$file is out of date: run `make catalog`",
                    )
                }
                pack.media.forEach { assertTrue(File(catalog, it.path).exists(), "missing catalog/${it.path}") }

                // The pack installs into an empty collection, and a second install adds nothing.
                val g = AppGraph.create(DriverFactory(), dbPath = null, fuzz = null).also { it.seed() }
                val parsed = DeckCatalog.json.decodeFromString(DeckPack.serializer(), text)
                assertEquals(pack.notes.size, DeckCatalog.install(g, parsed), source.id)
                assertEquals(pack.notes.size.toLong(), g.notes.countAll(), source.id)
                assertEquals(0, DeckCatalog.install(g, parsed), "${source.id} again")
            }
            val index = pretty.encodeToString(CatalogIndex.serializer(), CatalogIndex(entries)) + "\n"
            if (out != null) {
                File(out, "index.json").writeText(index)
            } else {
                assertEquals(
                    index,
                    File(catalog, "index.json").takeIf { it.exists() }?.readText(),
                    "catalog/index.json is out of date: run `make catalog`",
                )
            }
        }
}
