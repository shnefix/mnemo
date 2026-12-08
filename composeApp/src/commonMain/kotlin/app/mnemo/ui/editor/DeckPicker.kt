package app.mnemo.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mnemo.domain.model.Deck
import app.mnemo.ui.components.MnemoIcons
import app.mnemo.ui.components.MnemoTextField
import app.mnemo.ui.theme.MnemoColors

private val Deck.parts: List<String> get() = path.split("::").map { it.trim() }

/** "Books › Hands-On LLM" for a nested deck, null at the top level. */
private val Deck.parentLabel: String? get() = parts.dropLast(1).takeIf { it.isNotEmpty() }?.joinToString(" › ")

private val Deck.shortName: String get() = parts.last()

/**
 * The deck to add cards to: one tidy field showing the deck's own name (and where it sits, for a
 * nested deck). Tapping it opens a sheet with every deck as a tree, a search box and "New deck".
 */
@Composable
fun DeckPicker(
    decks: List<Deck>,
    selected: Deck?,
    onSelect: (Deck) -> Unit,
    onNewDeck: (() -> Unit)?,
    modifier: Modifier = Modifier,
    label: String = "Deck",
) {
    var open by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MnemoColors.surface2)
                .border(1.dp, MnemoColors.outline, RoundedCornerShape(16.dp))
                .clickable(role = Role.DropdownList) { if (decks.isEmpty() && onNewDeck != null) onNewDeck() else open = true }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeckBadge(MnemoIcons.Decks, MnemoColors.lavender)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                if (selected == null) {
                    Text(
                        if (decks.isEmpty()) "Create your first deck" else "Choose a deck",
                        style = MaterialTheme.typography.titleSmall,
                        color = MnemoColors.text2,
                    )
                } else {
                    Text(
                        selected.shortName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MnemoColors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    selected.parentLabel?.let {
                        Text(
                            "in $it",
                            style = MaterialTheme.typography.bodySmall,
                            color = MnemoColors.text3,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Text("Change", style = MaterialTheme.typography.labelMedium, color = MnemoColors.text2)
            Spacer(Modifier.width(4.dp))
            Icon(MnemoIcons.Chevron, contentDescription = null, tint = MnemoColors.text2, modifier = Modifier.size(14.dp))
        }
    }
    if (open) {
        DeckSheet(
            decks = decks,
            selected = selected,
            onSelect = {
                onSelect(it)
                open = false
            },
            onNewDeck =
                onNewDeck?.let { create ->
                    {
                        open = false
                        create()
                    }
                },
            onDismiss = { open = false },
        )
    }
}

@Composable
private fun DeckBadge(
    icon: ImageVector,
    tint: androidx.compose.ui.graphics.Color,
) {
    Box(
        Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MnemoColors.surface3),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeckSheet(
    decks: List<Deck>,
    selected: Deck?,
    onSelect: (Deck) -> Unit,
    onNewDeck: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val sorted = remember(decks) { decks.sortedBy { it.path.lowercase() } }
    val q = query.trim()
    val shown = if (q.isEmpty()) sorted else sorted.filter { it.path.contains(q, ignoreCase = true) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MnemoColors.surface) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text("Choose a deck", style = MaterialTheme.typography.titleLarge, color = MnemoColors.text)
            Spacer(Modifier.height(12.dp))
            if (decks.size > 6) {
                MnemoTextField(value = query, onValueChange = { query = it }, placeholder = "Search decks", singleLine = true)
                Spacer(Modifier.height(10.dp))
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                items(shown, key = { it.id }) { deck ->
                    val on = deck.id == selected?.id
                    // A tree while browsing; flat with the parent path underneath while searching.
                    val depth = if (q.isEmpty()) deck.parts.size - 1 else 0
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) MnemoColors.surface3 else MnemoColors.surface)
                            .clickable(role = Role.RadioButton) { onSelect(deck) }
                            .padding(start = 10.dp + (depth * 18).dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (depth > 0) {
                            Box(Modifier.width(2.dp).height(18.dp).background(MnemoColors.outlineStrong))
                            Spacer(Modifier.width(10.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                deck.shortName,
                                style =
                                    MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight =
                                            if (depth ==
                                                0
                                            ) {
                                                FontWeight.SemiBold
                                            } else {
                                                FontWeight.Normal
                                            },
                                    ),
                                color = MnemoColors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (q.isNotEmpty()) {
                                deck.parentLabel?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MnemoColors.text3, maxLines = 1)
                                }
                            }
                        }
                        if (on) {
                            Icon(
                                MnemoIcons.Check,
                                contentDescription = "Selected",
                                tint = MnemoColors.coral,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                if (shown.isEmpty()) {
                    item {
                        Text(
                            "No deck matches “$q”.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MnemoColors.text2,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                }
            }
            if (onNewDeck != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onNewDeck)
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DeckBadge(MnemoIcons.Plus, MnemoColors.lime)
                    Spacer(Modifier.width(12.dp))
                    Text("New deck", style = MaterialTheme.typography.titleSmall, color = MnemoColors.text)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
