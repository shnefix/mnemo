package app.mnemo.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.Deck
import app.mnemo.domain.model.NoteKind
import app.mnemo.platform.Ai
import app.mnemo.platform.SuggestedCard
import app.mnemo.ui.components.IconActionButton
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.components.MnemoIcons
import app.mnemo.ui.components.MnemoSelect
import app.mnemo.ui.components.MnemoTextField
import app.mnemo.ui.components.Panel
import app.mnemo.ui.theme.MnemoColors
import kotlinx.coroutines.launch

/** Most questions sent in one go, so a reply never runs out of room. */
private const val MAX_QUESTIONS = 40

/**
 * AI mode of Add cards: pick a deck, type questions one per line, the AI tidies each question
 * and writes its answer. You check and edit the cards, then save them as Basic notes (tagged `ai`).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AiCards(
    graph: AppGraph,
    decks: List<Deck>,
    deck: Deck?,
    onSelectDeck: (Deck) -> Unit,
    onNewDeck: () -> Unit,
    onAdded: (Int, Deck) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // Non-empty once the AI has answered: the cards to check before saving.
    val cards = remember { mutableStateListOf<SuggestedCard>() }
    val questions = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    Column(Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            MnemoSelect(
                label = "Deck",
                options = decks,
                selected = deck,
                display = { it.path },
                onSelect = onSelectDeck,
                modifier = Modifier.weight(1f),
                placeholder = "Create a deck first",
            )
            MnemoButton("New deck", onClick = onNewDeck)
        }
        Spacer(Modifier.height(16.dp))

        if (cards.isEmpty()) {
            MnemoTextField(
                value = text,
                onValueChange = {
                    text = it
                    error = null
                },
                label = "Questions, one per line",
                placeholder = "What does the mitochondria do?\nWhat is osmosis?\nDefine photosynthesis",
                minLines = 7,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    questions.isEmpty() -> "Only write the questions. The AI tidies them up and writes the answers."
                    questions.size > MAX_QUESTIONS -> "${questions.size} questions. Up to $MAX_QUESTIONS at a time."
                    else -> "${questions.size} question${if (questions.size == 1) "" else "s"} · the AI writes the answers"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (questions.size > MAX_QUESTIONS) MnemoColors.danger else MnemoColors.text2,
            )
            Spacer(Modifier.height(16.dp))
            if (!Ai.configured) {
                Text(
                    "Add your API key in Settings › AI to use this, or switch to Manual.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MnemoColors.danger,
                )
                Spacer(Modifier.height(10.dp))
            }
            error?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.danger)
                Spacer(Modifier.height(10.dp))
            }
            if (working) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    CircularProgressIndicator(color = MnemoColors.lavender, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Writing the answers…", style = MaterialTheme.typography.titleSmall, color = MnemoColors.text)
                }
            } else {
                MnemoButton(
                    if (questions.size > 1) "Generate ${questions.size} cards" else "Generate card",
                    primary = true,
                    icon = MnemoIcons.Bulb,
                    height = 48.dp,
                    enabled = Ai.configured && deck != null && questions.isNotEmpty() && questions.size <= MAX_QUESTIONS,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val target = deck ?: return@MnemoButton
                        working = true
                        error = null
                        scope.launch {
                            runCatching {
                                // A few of the deck's own cards show the AI the style, length and language to match.
                                val examples =
                                    graph.notes
                                        .byDeck(target.id)
                                        .asSequence()
                                        .mapNotNull { n ->
                                            val v = n.fields.values.toList()
                                            val f = v.getOrNull(0)?.trim().orEmpty()
                                            val b = v.getOrNull(1)?.trim().orEmpty()
                                            if (f.isEmpty() || b.isEmpty() || "{{c" in f) null else SuggestedCard(f, b)
                                        }.toList()
                                        .takeLast(8)
                                Ai.answerQuestions(questions, target.path, examples)
                            }
                                .onSuccess {
                                    if (it.isEmpty()) {
                                        error = "No answers came back. Try again."
                                    } else {
                                        cards.clear()
                                        cards.addAll(it)
                                    }
                                }.onFailure { error = it.message ?: "Something went wrong. Try again." }
                            working = false
                        }
                    },
                )
            }
        } else {
            Text(
                "Check the answers and fix anything before saving.",
                style = MaterialTheme.typography.bodyMedium,
                color = MnemoColors.text2,
            )
            Spacer(Modifier.height(12.dp))
            cards.forEachIndexed { i, card ->
                Panel(padding = PaddingValues(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            MnemoTextField(
                                value = card.front,
                                onValueChange = { cards[i] = card.copy(front = it) },
                                label = "Question",
                            )
                            Spacer(Modifier.height(8.dp))
                            MnemoTextField(
                                value = card.back,
                                onValueChange = { cards[i] = card.copy(back = it) },
                                label = "Answer",
                                minLines = 2,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        IconActionButton(MnemoIcons.Trash, "Remove this card", onClick = { cards.removeAt(i) })
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            error?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.danger)
                Spacer(Modifier.height(10.dp))
            }
            val ready = cards.filter { it.front.isNotBlank() && it.back.isNotBlank() }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MnemoButton(
                    "Save ${ready.size} card${if (ready.size == 1) "" else "s"}",
                    primary = true,
                    height = 48.dp,
                    enabled = ready.isNotEmpty() && deck != null && !working,
                    onClick = {
                        val target = deck ?: return@MnemoButton
                        working = true
                        scope.launch {
                            runCatching {
                                val basic = graph.notes.noteTypeOf(NoteKind.Basic)
                                ready.forEach { c ->
                                    graph.notes.create(target.id, basic, mapOf("Front" to c.front.trim(), "Back" to c.back.trim()), listOf("ai"))
                                }
                            }.onSuccess {
                                cards.clear()
                                text = ""
                                onAdded(ready.size, target)
                            }.onFailure { error = it.message ?: "Could not save" }
                            working = false
                        }
                    },
                )
                MnemoButton("Back to questions", height = 48.dp, onClick = {
                    cards.clear()
                    error = null
                })
            }
        }
    }
}
