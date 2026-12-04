package app.mnemo.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.Deck
import app.mnemo.domain.model.NoteKind
import app.mnemo.platform.Ai
import app.mnemo.platform.SuggestedCard
import app.mnemo.platform.rememberPhotoPicker
import app.mnemo.platform.shrinkPhoto
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.components.MnemoIcons
import app.mnemo.ui.components.MnemoSelect
import app.mnemo.ui.components.MnemoTextField
import app.mnemo.ui.theme.MnemoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface PhotoStep {
    data object Pick : PhotoStep

    data object Reading : PhotoStep

    data class Review(
        val cards: List<SuggestedCard>,
    ) : PhotoStep
}

/**
 * Photo to cards: take or choose a photo of notes or a page, Claude suggests cards, you tick
 * the ones to keep and they're added to the chosen deck as Basic cards (tagged `photo`).
 */
@Composable
fun PhotoCards(
    graph: AppGraph,
    decks: List<Deck>,
    initialDeck: Deck?,
    onAdded: (Int) -> Unit,
    onCancel: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<PhotoStep>(PhotoStep.Pick) }
    var hint by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var deck by remember { mutableStateOf(initialDeck ?: decks.firstOrNull()) }
    val keep = remember { mutableStateListOf<Int>() }

    val picker =
        rememberPhotoPicker { bytes ->
            if (bytes == null) return@rememberPhotoPicker
            error = null
            step = PhotoStep.Reading
            scope.launch {
                val result =
                    runCatching {
                        val jpeg = withContext(Dispatchers.Default) { shrinkPhoto(bytes) }
                        Ai.cardsFromPhoto(jpeg, hint)
                    }
                result.fold(
                    onSuccess = { cards ->
                        if (cards.isEmpty()) {
                            error = "No cards found in that photo. Try a sharper photo, or one with more text on it."
                            step = PhotoStep.Pick
                        } else {
                            keep.clear()
                            keep.addAll(cards.indices)
                            step = PhotoStep.Review(cards)
                        }
                    },
                    onFailure = {
                        error = it.message ?: "Something went wrong reading the photo."
                        step = PhotoStep.Pick
                    },
                )
            }
        }

    Column(Modifier.fillMaxWidth()) {
        when (val s = step) {
            PhotoStep.Pick -> {
                Text(
                    "Take a photo of your notes, a textbook page or a vocabulary list. Claude reads it and suggests cards; " +
                        "you choose which to keep.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MnemoColors.text2,
                )
                Spacer(Modifier.height(14.dp))
                MnemoTextField(
                    value = hint,
                    onValueChange = { hint = it },
                    label = "Anything Claude should know? (optional)",
                    placeholder = "German words with their English meaning",
                    singleLine = true,
                )
                Spacer(Modifier.height(14.dp))
                if (!Ai.configured) {
                    Text(
                        "Add your Anthropic API key in Settings › AI to use this.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MnemoColors.danger,
                    )
                    Spacer(Modifier.height(10.dp))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    picker.takePhoto?.let {
                        MnemoButton(
                            "Take photo",
                            onClick = it,
                            primary = true,
                            enabled = Ai.configured,
                            icon = MnemoIcons.Camera,
                            height = 48.dp,
                        )
                    }
                    MnemoButton(
                        "Choose photo",
                        onClick = picker.choosePhoto,
                        primary = picker.takePhoto == null,
                        enabled = Ai.configured,
                        icon = MnemoIcons.Import,
                        height = 48.dp,
                    )
                    MnemoButton("Cancel", onClick = onCancel, height = 48.dp)
                }
                error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.danger)
                }
            }
            PhotoStep.Reading -> {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 24.dp)) {
                    CircularProgressIndicator(color = MnemoColors.coral, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(14.dp))
                    Text("Reading the photo…", style = MaterialTheme.typography.titleMedium, color = MnemoColors.text)
                }
                Text(
                    "This usually takes a few seconds.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MnemoColors.text2,
                )
            }
            is PhotoStep.Review -> {
                Text(
                    "${s.cards.size} cards suggested. Untick any you don't want.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MnemoColors.text2,
                )
                Spacer(Modifier.height(12.dp))
                MnemoSelect(
                    label = "Add to deck",
                    options = decks,
                    selected = deck,
                    display = { it.path },
                    onSelect = { deck = it },
                )
                Spacer(Modifier.height(12.dp))
                s.cards.forEachIndexed { i, card ->
                    val on = i in keep
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (on) MnemoColors.surface2 else MnemoColors.surface)
                            .clickable(role = Role.Checkbox) { if (on) keep.remove(i) else keep.add(i) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = on,
                            onCheckedChange = null,
                            colors = CheckboxDefaults.colors(checkedColor = MnemoColors.coral),
                            modifier = Modifier.padding(10.dp),
                        )
                        Column(Modifier.weight(1f).padding(top = 10.dp, bottom = 10.dp, end = 14.dp)) {
                            Text(
                                card.front,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (on) MnemoColors.text else MnemoColors.text3,
                            )
                            Text(
                                card.back,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (on) MnemoColors.text2 else MnemoColors.text3,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MnemoButton(
                        "Add ${keep.size} card${if (keep.size == 1) "" else "s"}",
                        primary = true,
                        enabled = keep.isNotEmpty() && deck != null,
                        height = 48.dp,
                        onClick = {
                            val target = deck ?: return@MnemoButton
                            val chosen = keep.sorted().map { s.cards[it] }
                            scope.launch {
                                val basic = graph.notes.noteTypeOf(NoteKind.Basic)
                                chosen.forEach { c ->
                                    graph.notes.create(target.id, basic, mapOf("Front" to c.front, "Back" to c.back), listOf("photo"))
                                }
                                onAdded(chosen.size)
                            }
                        },
                    )
                    MnemoButton("Try another photo", onClick = { step = PhotoStep.Pick }, height = 48.dp)
                }
            }
        }
    }
}
