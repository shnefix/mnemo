package app.mnemo.data.catalog

import app.mnemo.data.seed.SeedInstaller
import app.mnemo.di.AppGraph
import app.mnemo.domain.graph.DeckGraph
import app.mnemo.domain.model.DeckSettings
import app.mnemo.domain.model.NoteKind
import app.mnemo.domain.model.Relation
import app.mnemo.platform.MediaFiles
import app.mnemo.platform.Prefs
import app.mnemo.platform.RELEASES_REPO
import app.mnemo.platform.httpGet
import app.mnemo.platform.readAppFile
import app.mnemo.platform.writeAppFile
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The list of downloadable decks (`catalog/index.json` in the repo). */
@Serializable
data class CatalogIndex(
    val decks: List<CatalogEntry>,
)

@Serializable
data class CatalogEntry(
    val id: String,
    val name: String,
    val description: String = "",
    val version: Int,
    /** Number of notes in the deck. */
    val notes: Int = 0,
    /** Download size in kB, pictures included. */
    val sizeKb: Int = 0,
    /** Path of the [DeckPack] inside `catalog/`. */
    val file: String,
    /** Cover picture, path inside `catalog/` (`covers/<id>.png`). */
    val image: String? = null,
    /** Shelf the store shows it on ("Languages", "AI & ML", "Books"). */
    val category: String = "",
    /** One card from the deck, shown before downloading. */
    val sample: CatalogSample? = null,
    /** What changed in this version, in plain words ("40 new cards"). */
    val changes: String = "",
)

/** A card's two sides as Markdown. */
@Serializable
data class CatalogSample(
    val front: String,
    val back: String,
)

/** One downloadable deck: its sub-decks, notes, pictures and topics on the knowledge graph. */
@Serializable
data class DeckPack(
    val id: String,
    val version: Int,
    /** Name of the top-level deck. */
    val root: String,
    val decks: List<PackDeck>,
    val notes: List<PackNote>,
    val media: List<PackMedia> = emptyList(),
    val graph: PackGraph? = null,
)

@Serializable
data class PackDeck(
    /** Path below the root ("" is the root itself), `::`-separated. */
    val path: String,
    val settings: DeckSettings = DeckSettings(),
)

@Serializable
data class PackNote(
    /** The deck's [PackDeck.path]. */
    val deck: String,
    /** [NoteKind.code]. */
    val kind: String = NoteKind.Basic.code,
    val fields: Map<String, String>,
    val tags: List<String> = emptyList(),
)

@Serializable
data class PackMedia(
    /** File name in the media folder (what the cards refer to). */
    val name: String,
    /** Path inside `catalog/`. */
    val path: String,
)

/** Topics for the knowledge graph: one concept per topic, linked to the cards carrying its tag. */
@Serializable
data class PackGraph(
    /** Deck (path below the root) whose concept the topics are "part of". */
    val parent: String = "",
    /** Only cards with this tag are linked. */
    val cardTag: String,
    /** Hidden marker prefix in each topic concept's description, so a rerun finds them. */
    val marker: String,
    val topics: List<PackTopic>,
    val edges: List<PackEdge> = emptyList(),
)

@Serializable
data class PackTopic(
    val code: String,
    /** The card tag of this topic. */
    val tag: String,
    val name: String,
)

@Serializable
data class PackEdge(
    val from: String,
    val to: String,
    /** [Relation.code]. */
    val relation: String,
)

/**
 * Decks that are downloaded instead of shipped with the app. They live in the repo's `catalog/`
 * folder (made by `make catalog`) and are read straight from GitHub, so a new deck or a new
 * version of one needs no app release.
 *
 * Installing again (an update) refreshes the cards the user has not edited and adds the cards that
 * are new since the version they had; cards they deleted stay deleted.
 */
object DeckCatalog {
    const val BASE_URL = "https://raw.githubusercontent.com/$RELEASES_REPO/main/catalog/"

    val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
            prettyPrint = false
        }

    /** A deck's cover picture, or null when it has none or it cannot be loaded. */
    suspend fun fetchImage(
        entry: CatalogEntry,
        baseUrl: String = BASE_URL,
    ): ByteArray? = entry.image?.let { runCatching { httpGet(baseUrl + it) }.getOrNull() }

    /** The version of a deck installed on this device, or null. */
    fun installedVersion(id: String): Int? = Prefs.get(PREF_PREFIX + id)?.toIntOrNull()

    suspend fun fetchIndex(baseUrl: String = BASE_URL): CatalogIndex =
        json.decodeFromString(CatalogIndex.serializer(), httpGet(baseUrl + "index.json").decodeToString())

    /**
     * Downloads [entry] with its pictures and installs it. [progress] gets short status lines.
     * Returns how many notes were added or changed.
     */
    suspend fun download(
        graph: AppGraph,
        entry: CatalogEntry,
        baseUrl: String = BASE_URL,
        progress: (String) -> Unit = {},
    ): Int {
        progress("Downloading ${entry.name}…")
        val pack = json.decodeFromString(DeckPack.serializer(), httpGet(baseUrl + entry.file).decodeToString())
        val missing = pack.media.filterNot { MediaFiles.exists(it.name) }
        missing.forEachIndexed { i, m ->
            progress("Pictures ${i + 1}/${missing.size}…")
            MediaFiles.write(m.name, httpGet(baseUrl + m.path))
        }
        progress("Adding cards…")
        return install(graph, pack)
    }

    /** Installs or updates [pack] (already downloaded). */
    suspend fun install(
        graph: AppGraph,
        pack: DeckPack,
    ): Int {
        val root = graph.decks.all().firstOrNull { it.name == pack.root && it.parentId == null }
        val seed = SeedInstaller(graph, pack.root, fresh = root == null)
        if (root != null) {
            // Cards new since the version this device had (all missing ones if that is unknown).
            val before = loadPack(pack.id)?.notes?.mapTo(HashSet()) { it.deck to it.fields.values.firstOrNull() }
            // No copy of the pack here, yet its cards are: the deck came from the other phone by sync.
            // Then a missing card is one the user deleted, not a new one: adding it back would undo
            // the deletion on both phones (audit N7). New cards of this version arrive by sync from the
            // phone that installed it; the pack saved below lets the next update tell what is new.
            val cameBySync = before == null && hasPackCards(graph, root.id, pack)
            val added =
                if (cameBySync) {
                    emptyList()
                } else {
                    pack.notes.filter {
                        before == null ||
                            (it.deck to it.fields.values.firstOrNull()) !in before
                    }
                }
            seed.alwaysCreate(added.map { SeedInstaller.Card(it.fields, it.tags) })
        }
        val ids = HashMap<String, Long>()
        pack.decks.forEach { ids[it.path] = seed.deck(it.path, it.settings) }
        pack.notes
            .groupBy { it.deck to it.kind }
            .forEach { (key, notes) ->
                val (deck, kind) = key
                val deckId = ids[deck] ?: seed.deck(deck, DeckSettings()).also { ids[deck] = it }
                val noteKind = NoteKind.entries.firstOrNull { it.code == kind } ?: NoteKind.Basic
                seed.fill(deckId, noteKind, notes.map { SeedInstaller.Card(it.fields, it.tags) }, emptyList())
            }
        val changed = seed.commit()
        savePack(pack)
        Prefs.set(PREF_PREFIX + pack.id, pack.version.toString())
        runCatching { syncGraph(graph, pack.id) }
        return changed
    }

    /**
     * Run on launch: decks installed by older app versions (when they were built in) count as
     * installed at their version, and installed decks' topics are kept in step on the graph.
     */
    suspend fun onLaunch(graph: AppGraph) {
        LEGACY.forEach { (pref, id) ->
            val old = Prefs.get(pref)?.toIntOrNull() ?: return@forEach
            if (old > 0 && installedVersion(id) == null) Prefs.set(PREF_PREFIX + id, old.toString())
        }
        installedIds().forEach { runCatching { syncGraph(graph, it) } }
        // A deck from the built-in days has no saved copy yet: fetch the same version once, so
        // its topics stay on the graph and a later update knows which cards are new.
        val unsaved = LEGACY.values.filter { installedVersion(it) != null && it !in installedIds() }
        if (unsaved.isEmpty()) return
        app.mnemo.platform.runCatchingCancellable {
            val index = fetchIndex()
            unsaved.forEach { id ->
                val entry = index.decks.firstOrNull { it.id == id && it.version == installedVersion(id) } ?: return@forEach
                val pack = json.decodeFromString(DeckPack.serializer(), httpGet(BASE_URL + entry.file).decodeToString())
                savePack(pack)
                runCatching { syncGraph(graph, id) }
            }
        }
    }

    /** True when a deck under [rootId] already holds one of [pack]'s cards (matched by first field). */
    private suspend fun hasPackCards(
        graph: AppGraph,
        rootId: Long,
        pack: DeckPack,
    ): Boolean {
        val keys = pack.notes.mapNotNullTo(HashSet()) { it.fields.values.firstOrNull() }
        return graph.decks.subtreeIds(rootId).any { deck ->
            graph.notes.byDeck(deck).any { it.fields.values.firstOrNull() in keys }
        }
    }

    private fun installedIds(): List<String> =
        Prefs
            .get(INSTALLED)
            ?.split(",")
            ?.filter { it.isNotBlank() }
            .orEmpty()

    private fun savePack(pack: DeckPack) {
        writeAppFile(packFile(pack.id), json.encodeToString(DeckPack.serializer(), pack))
        pack.graph?.let { writeAppFile(graphFile(pack.id), json.encodeToString(GraphFile.serializer(), GraphFile(pack.root, it))) }
        Prefs.set(INSTALLED, (installedIds() + pack.id).distinct().joinToString(","))
    }

    internal fun loadPack(id: String): DeckPack? =
        runCatching { readAppFile(packFile(id))?.let { json.decodeFromString(DeckPack.serializer(), it) } }.getOrNull()

    @Serializable
    private data class GraphFile(
        val root: String,
        val graph: PackGraph,
    )

    /**
     * Puts a deck's topics on the knowledge graph, linked to their cards, "part of" the deck's own
     * concept, with the order to learn them in. Safe to run again; topics the user deleted stay
     * deleted, and they all go when the deck is gone.
     */
    suspend fun syncGraph(
        graph: AppGraph,
        id: String,
    ) {
        val file =
            runCatching { readAppFile(graphFile(id))?.let { json.decodeFromString(GraphFile.serializer(), it) } }.getOrNull() ?: return
        DeckGraph.lock.withLock { syncGraphLocked(graph, file.root, file.graph) }
    }

    private suspend fun syncGraphLocked(
        graph: AppGraph,
        rootName: String,
        spec: PackGraph,
    ) {
        val decks = graph.decks.all()
        val root = decks.firstOrNull { it.name == rootName && it.parentId == null }
        val parent =
            if (spec.parent.isEmpty()) {
                root
            } else {
                root?.let { r -> decks.firstOrNull { it.path == "${r.name}::${spec.parent}" } }
            }
        if (parent == null) {
            // The deck is gone: so are its topics.
            graph.concepts
                .all()
                .filter { it.description.startsWith(spec.marker) }
                .forEach { graph.concepts.delete(it.id) }
            return
        }
        val parentConcept = DeckGraph.conceptFor(graph, parent)
        val hidden = DeckGraph.hiddenMarkers()
        val concepts = graph.concepts.all().associateBy { it.description }
        val byCode = HashMap<String, Long>()
        spec.topics.forEach { t ->
            val marker = spec.marker + t.code
            val existing = concepts[marker]
            when {
                existing != null -> byCode[t.code] = existing.id
                marker !in hidden -> byCode[t.code] = graph.concepts.create(t.name, marker)
            }
        }
        if (byCode.isEmpty()) return
        val byTag = spec.topics.mapNotNull { t -> byCode[t.code]?.let { t.tag to it } }.toMap()
        val links =
            graph.cards
                .decksAndTags()
                .filter { spec.cardTag in it.tags }
                .flatMap { p -> p.tags.mapNotNull { byTag[it] }.map { p.cardId to it } }
        graph.concepts.linkMany(links)
        spec.edges.forEach { e ->
            val a = byCode[e.from] ?: return@forEach
            val b = byCode[e.to] ?: return@forEach
            val relation = Relation.entries.firstOrNull { it.code == e.relation } ?: Relation.RelatedTo
            graph.concepts.addEdge(a, b, relation)
        }
        if (parentConcept != null) byCode.values.forEach { graph.concepts.addEdge(it, parentConcept.id, Relation.PartOf) }
    }

    private fun packFile(id: String) = "catalog/$id.json"

    private fun graphFile(id: String) = "catalog/$id.graph.json"

    private const val PREF_PREFIX = "catalog."
    private const val INSTALLED = "catalog.installed"

    /** Preference keys of the decks that used to be built in → their catalog id. */
    private val LEGACY =
        mapOf(
            Prefs.ENGLISH_DECK to "english",
            Prefs.ENGLISH_B2_DECK to "english-b2",
            Prefs.GERMAN_A0_DECK to "german-a0",
            Prefs.GERMAN_A1_DECK to "german-a1",
            Prefs.AI_DECK to "ai",
            Prefs.AI_ENGINEERING_DECK to "ai-engineering",
        )
}
