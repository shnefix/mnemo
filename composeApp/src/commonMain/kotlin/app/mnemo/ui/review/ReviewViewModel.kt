package app.mnemo.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mnemo.di.AppGraph
import app.mnemo.domain.cards.CardGenerator
import app.mnemo.domain.cards.RenderedCard
import app.mnemo.domain.graph.WeakSpots
import app.mnemo.domain.model.CardState
import app.mnemo.domain.model.CardView
import app.mnemo.domain.model.NoteType
import app.mnemo.domain.model.Rating
import app.mnemo.domain.model.ReviewMode
import app.mnemo.domain.review.AnswerMatcher
import app.mnemo.domain.review.CustomStudy
import app.mnemo.domain.review.ReviewSession
import app.mnemo.domain.scheduler.Scheduled
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReviewUiState(
    val loading: Boolean = true,
    val deckName: String = "All decks",
    val language: String? = null,
    val view: CardView? = null,
    val rendered: RenderedCard? = null,
    val revealed: Boolean = false,
    val previews: Map<Rating, Scheduled> = emptyMap(),
    val done: Int = 0,
    val total: Int = 0,
    val canUndo: Boolean = false,
    val finished: Boolean = false,
    val mode: ReviewMode = ReviewMode.Classic,
    val typed: String = "",
    /** The choice button tapped (cards with choices in the question). */
    val picked: String? = null,
    /** What you said (or jotted down) in Speak mode, shown next to the model answer. */
    val spoken: String = "",
    val verdict: AnswerMatcher.Verdict? = null,
    /** Typed-answer comparison (Type mode, after reveal): verdict plus a character diff. */
    val comparison: AnswerMatcher.Result? = null,
    val suggested: Rating? = null,
    val toast: String? = null,
    val retrievability: Double = 0.0,
    val sessionCorrect: Int = 0,
    val sessionAgain: Int = 0,
    /** Time spent answering this session (sum of response times). */
    val sessionMs: Long = 0,
    /** Day streak including today, for the summary at the end. */
    val streak: Int = 0,
    /** How many cards got each grade this session. */
    val grades: Map<Rating, Int> = emptyMap(),
    /** Cards graded Again this session, oldest first, for "Review the missed". */
    val missed: List<Long> = emptyList(),
    /** When the last Again card comes back, e.g. "10m". */
    val soonLabel: String? = null,
    /** Cards due tomorrow, for the summary. */
    val dueTomorrow: Int = 0,
    /** The current card's deck leech threshold, for the Leech pill. */
    val leechThreshold: Int = 8,
    /** A preview (custom study without rescheduling): grades change nothing. */
    val previewOnly: Boolean = false,
    /** Stealth: the answer shows at once, no grades; Next and Back page through the deck. */
    val stealth: Boolean = false,
    /** Stealth: the decks (chapters) the cards come from, in order. */
    val chapters: List<app.mnemo.domain.review.Chapter> = emptyList(),
    /** Stealth: the chapter and card-number picker is open. */
    val jumpOpen: Boolean = false,
) {
    val progress: Float get() = if (total == 0) 0f else done.toFloat() / total

    /** Typing the answer: in Type mode, and always on dictation cards (there is nothing else to do). */
    val typing: Boolean get() = !stealth && rendered?.expected != null && (mode == ReviewMode.Type || rendered.listen != null)
}

/** The card states a Today layer ("review", "learning", "new") stands for. */
private fun layerStates(layer: String?): Set<CardState>? =
    when (layer) {
        "review" -> setOf(CardState.Review)
        "learning" -> setOf(CardState.Learning, CardState.Relearning)
        "new" -> setOf(CardState.New)
        else -> null
    }

class ReviewViewModel(
    private val graph: AppGraph,
    private val deckId: Long?,
    private val weak: Boolean = false,
    private val layer: String? = null,
    /** A custom-study session ([CustomStudy.encode]) instead of what is due. */
    private val custom: String? = null,
    /** A study mode ([app.mnemo.domain.review.StudyMode.id]): what is due in its decks. */
    private val studyMode: Long? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(ReviewUiState())
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()
    private lateinit var session: ReviewSession
    private var types: Map<Long, NoteType> = emptyMap()
    private var shownAt: Long = 0
    private var deckLanguage: String? = null

    init {
        viewModelScope.launch {
            try {
                start()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                app.mnemo.platform.ErrorLog
                    .record("Loading review cards", e)
                _state.update { it.copy(loading = false, finished = true, toast = "Couldn't load cards: ${e.message}") }
            }
        }
    }

    private suspend fun start() {
        run {
            types = graph.notes.noteTypes().associateBy { it.id }
            val deck = deckId?.let { graph.decks.byId(it) }
            val study = custom?.let { CustomStudy.decode(it) }
            val mode =
                app.mnemo.domain.review.StudyModes
                    .byId(studyMode)
            val studyIds = study?.let { CustomStudy.cardIds(graph, deckId, it) }
            session =
                when {
                    study != null -> ReviewSession(graph, deckId, studyIds, reschedule = study.reschedules)
                    weak -> ReviewSession(graph, null, WeakSpots.sessionCards(graph, graph.clock.now()))
                    mode != null ->
                        ReviewSession(
                            graph,
                            null,
                            states = layerStates(layer),
                            deckIds =
                                app.mnemo.domain.review.StudyModes
                                    .roots(mode, graph.decks.all()),
                        )
                    else -> ReviewSession(graph, deckId, states = layerStates(layer))
                }
            session.load()
            val chapters =
                if (study == CustomStudy.Stealth && studyIds != null) CustomStudy.chapters(graph, deckId, studyIds) else emptyList()
            _state.update {
                it.copy(
                    deckName =
                        when {
                            study != null -> (deck?.path ?: "All decks") + " · " + study.title
                            weak -> "Weak spots"
                            mode != null -> mode.name + (layer?.let { " · $it only" } ?: "")
                            else -> (deck?.path ?: "All decks") + (layer?.let { " · $it only" } ?: "")
                        },
                    previewOnly = !session.reschedule,
                    stealth = study == CustomStudy.Stealth,
                    chapters = chapters,
                    // A deck with chapters starts by asking where to begin.
                    jumpOpen = chapters.size > 1,
                    // Stealth only reads cards: no typing, no questions read out.
                    mode = if (study == CustomStudy.Stealth) ReviewMode.Classic else deck?.settings?.mode ?: ReviewMode.Classic,
                    language = deck?.let { d -> languageOf(d.id) },
                )
            }
            deckLanguage = deck?.let { d -> languageOf(d.id) }
            showNext()
        }
    }

    private suspend fun showNext() {
        val view = session.current()
        if (view == null) {
            _state.update {
                it.copy(
                    loading = false,
                    view = null,
                    rendered = null,
                    finished = true,
                    done = session.done,
                    total = session.total,
                    canUndo = session.canUndo,
                )
            }
            return
        }
        val type = types[view.noteTypeId]
        val rendered = type?.let { CardGenerator.render(it, view.fields, view.card.templateIndex) }
        val previews = session.preview(view)
        val deckSettings =
            graph.decks.byId(view.deckId)?.settings ?: app.mnemo.domain.model
                .DeckSettings()
        val scheduler = graph.scheduler(deckSettings)
        shownAt = graph.clock.now()
        _state.update {
            it.copy(
                loading = false,
                view = view,
                rendered = rendered,
                revealed = it.stealth,
                previews = previews,
                done = session.done,
                total = session.total,
                canUndo = session.canUndo,
                finished = false,
                typed = "",
                picked = null,
                spoken = "",
                verdict = null,
                comparison = null,
                suggested = null,
                retrievability = scheduler.retrievability(view.card, shownAt),
                // The card's own deck decides the voice, so "All decks" can still read English cards.
                language = languageOf(view.deckId) ?: deckLanguage,
                leechThreshold = deckSettings.leechThreshold,
            )
        }
    }

    fun reveal() {
        val s = _state.value
        if (s.revealed || s.view == null) return
        if (s.typing && s.rendered?.expected != null) {
            val comparison = AnswerMatcher.compare(s.typed, s.rendered.expected)
            val fast = graph.clock.now() - shownAt < 6_000
            val suggested =
                when (comparison.verdict) {
                    AnswerMatcher.Verdict.Correct -> if (fast) Rating.Easy else Rating.Good
                    AnswerMatcher.Verdict.Close -> Rating.Hard
                    AnswerMatcher.Verdict.Wrong -> Rating.Again
                }
            _state.update { it.copy(revealed = true, verdict = comparison.verdict, comparison = comparison, suggested = suggested) }
        } else {
            _state.update { it.copy(revealed = true) }
        }
    }

    fun setTyped(text: String) = _state.update { it.copy(typed = text) }

    /** A choice button: typed-answer cards check it like typing it; others say right or wrong. */
    fun pick(choice: String) {
        val s = _state.value
        if (s.revealed || s.view == null) return
        if (s.typing) {
            _state.update { it.copy(typed = choice, picked = choice) }
            reveal()
            return
        }
        val right = s.rendered?.rightChoice
        if (right == null) {
            _state.update { it.copy(picked = choice, revealed = true) }
            return
        }
        val ok = choice.equals(right, ignoreCase = true)
        val fast = graph.clock.now() - shownAt < 6_000
        _state.update {
            it.copy(
                picked = choice,
                revealed = true,
                verdict = if (ok) AnswerMatcher.Verdict.Correct else AnswerMatcher.Verdict.Wrong,
                suggested =
                    if (!ok) {
                        Rating.Again
                    } else if (fast) {
                        Rating.Easy
                    } else {
                        Rating.Good
                    },
            )
        }
    }

    private val languages = mutableMapOf<Long, String?>()

    /**
     * The voice for a deck: its own language, else the nearest parent's (sub-decks made before
     * the language was set have none), else a guess from the path ("German …" reads German).
     */
    private suspend fun languageOf(deckId: Long): String? =
        languages.getOrPut(deckId) {
            var id: Long? = deckId
            var root = ""
            var found: String? = null
            var hops = 0
            while (id != null && found == null && hops++ < 12) {
                val d = graph.decks.byId(id) ?: break
                found = d.settings.language?.takeIf { it.isNotBlank() }
                root = d.name
                id = d.parentId
            }
            found ?: guessLanguage(root)
        }

    /** Speak mode: replaces (desktop text box) or extends (each recording adds on) the answer. */
    fun setSpoken(text: String) = _state.update { it.copy(spoken = text) }

    fun addSpoken(text: String) =
        _state.update { s ->
            s.copy(
                spoken = listOf(s.spoken, text).filter { it.isNotBlank() }.joinToString(" "),
            )
        }

    fun setMode(mode: ReviewMode) = _state.update { it.copy(mode = mode) }

    /** True from a grade until the next card is on screen: a second tap must not grade that card unseen. */
    private var grading = false

    fun grade(rating: Rating) {
        val s = _state.value
        if (grading || !s.revealed || s.view == null) return
        grading = true
        viewModelScope.launch {
            try {
                val responseMs = graph.clock.now() - shownAt
                val overrode = s.suggested != null && s.suggested != rating
                val result = session.answer(rating, responseMs, s.mode, s.verdict?.name?.lowercase(), null, overrode)
                val label = result?.intervalLabel ?: ""
                _state.update {
                    it.copy(
                        toast =
                            when {
                                !session.reschedule -> if (rating == Rating.Again) "Again · shown once more" else "Practice · not scheduled"
                                else -> "${rating.label} · next in $label" + if (overrode) " · override logged" else ""
                            },
                        sessionCorrect = it.sessionCorrect + if (rating != Rating.Again) 1 else 0,
                        sessionAgain = it.sessionAgain + if (rating == Rating.Again) 1 else 0,
                        sessionMs = it.sessionMs + responseMs.coerceIn(0, 120_000),
                        grades = it.grades + (rating to (it.grades[rating] ?: 0) + 1),
                        missed = if (rating == Rating.Again) it.missed + s.view.card.id else it.missed,
                        soonLabel = if (rating == Rating.Again && session.reschedule) label else it.soonLabel,
                    )
                }
                showNext()
                if (_state.value.finished) {
                    val tomorrow =
                        runCatching {
                            graph.cards.forecast(sessionDeckIds(), graph.clock.now(), 2)[1]
                        }.getOrDefault(0)
                    _state.update { it.copy(dueTomorrow = tomorrow) }
                    val streak =
                        runCatching {
                            app.mnemo.domain.reminder.Reminder
                                .streakInfo(graph)
                                .first
                        }.getOrDefault(0)
                    _state.update { it.copy(streak = streak) }
                }
            } finally {
                grading = false
            }
        }
    }

    /** Stealth: on to the next card (nothing is graded or saved). */
    fun next() {
        val s = _state.value
        if (grading || !s.stealth || s.view == null) return
        grading = true
        viewModelScope.launch {
            try {
                session.answer(Rating.Good, 0)
                showNext()
            } finally {
                grading = false
            }
        }
    }

    /** Stealth: opens or closes the chapter and card-number picker. */
    fun showJump(open: Boolean) = _state.update { it.copy(jumpOpen = open) }

    /** Stealth: jumps to card [index] (0-based); the cards before count as seen. */
    fun jumpTo(index: Int) {
        if (grading || !_state.value.stealth) return
        grading = true
        viewModelScope.launch {
            try {
                session.seek(index)
                _state.update { it.copy(jumpOpen = false) }
                showNext()
            } finally {
                grading = false
            }
        }
    }

    /** Stealth: back to the card before. */
    fun back() {
        if (grading || !_state.value.stealth || !session.canUndo) return
        grading = true
        viewModelScope.launch {
            try {
                session.undo()
                showNext()
            } finally {
                grading = false
            }
        }
    }

    /** The decks this session draws from, for counts such as "due tomorrow". */
    private suspend fun sessionDeckIds(): List<Long> {
        val mode =
            app.mnemo.domain.review.StudyModes
                .byId(studyMode)
        return when {
            mode != null ->
                app.mnemo.domain.review.StudyModes
                    .roots(mode, graph.decks.all())
                    .flatMap { graph.decks.subtreeIds(it) }
            deckId != null -> graph.decks.subtreeIds(deckId)
            else -> graph.decks.all().map { it.id }
        }.distinct()
    }

    /** Goes over this session's Again cards once more, as practice (nothing is rescheduled). */
    fun reviewMissed() {
        val ids = _state.value.missed.distinct()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            session = ReviewSession(graph, deckId, ids, reschedule = false)
            session.load()
            _state.update {
                ReviewUiState(
                    loading = true,
                    deckName = "Missed cards",
                    previewOnly = true,
                    mode = it.mode,
                    language = it.language,
                    streak = it.streak,
                )
            }
            showNext()
        }
    }

    fun undo() {
        viewModelScope.launch {
            when (val undone = session.undo()) {
                null -> return@launch
                is ReviewSession.Undone.Answer -> {
                    _state.update {
                        it.copy(
                            toast = "Last review undone",
                            sessionCorrect = it.sessionCorrect - if (undone.rating != Rating.Again) 1 else 0,
                            sessionAgain = it.sessionAgain - if (undone.rating == Rating.Again) 1 else 0,
                            grades = it.grades + (undone.rating to ((it.grades[undone.rating] ?: 1) - 1).coerceAtLeast(0)),
                            missed = if (undone.rating == Rating.Again) it.missed.dropLast(1) else it.missed,
                        )
                    }
                    showNext()
                    _state.update { it.copy(revealed = true) }
                }
                ReviewSession.Undone.Suspend -> {
                    _state.update { it.copy(toast = "Suspend undone") }
                    showNext()
                }
                ReviewSession.Undone.Bury -> {
                    _state.update { it.copy(toast = "Bury undone") }
                    showNext()
                }
            }
        }
    }

    fun suspendCurrent() {
        viewModelScope.launch {
            if (session.suspendCurrent()) {
                _state.update { it.copy(toast = "Card suspended") }
                showNext()
            }
        }
    }

    /** Toggles flag [number] on the current card (the same flag again clears it). */
    fun flagCurrent(number: Int) {
        viewModelScope.launch {
            val flag = session.flagCurrent(number) ?: return@launch
            _state.update { s ->
                s.copy(
                    view = s.view?.let { v -> v.copy(card = v.card.copy(flag = flag)) },
                    toast = if (flag == 0) "Flag removed" else "${app.mnemo.domain.model.Flag.of(flag)?.label} flag",
                )
            }
        }
    }

    fun buryCurrent() {
        viewModelScope.launch {
            if (session.buryCurrent()) {
                _state.update { it.copy(toast = "Card buried until tomorrow") }
                showNext()
            }
        }
    }

    /** Re-reads the current card (after returning from the editor). */
    fun refreshCurrent() {
        viewModelScope.launch {
            types = graph.notes.noteTypes().associateBy { it.id }
            val wasRevealed = _state.value.revealed
            showNext()
            if (wasRevealed) _state.update { it.copy(revealed = true) }
        }
    }

    fun dismissToast() = _state.update { it.copy(toast = null) }
}

/** A language from a deck's path when none is set: "German (A0)::…" → "de". */
internal fun guessLanguage(path: String): String? {
    val root = path.substringBefore("::").lowercase()
    return when {
        "german" in root || "deutsch" in root -> "de"
        "spanish" in root || "español" in root -> "es"
        "french" in root || "français" in root -> "fr"
        "italian" in root -> "it"
        "portuguese" in root -> "pt"
        "english" in root -> "en"
        else -> null
    }
}
