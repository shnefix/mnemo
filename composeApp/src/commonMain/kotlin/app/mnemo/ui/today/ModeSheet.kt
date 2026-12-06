package app.mnemo.ui.today

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mnemo.domain.model.Deck
import app.mnemo.domain.review.StudyMode
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.components.MnemoIcons
import app.mnemo.ui.components.MnemoTextField
import app.mnemo.ui.theme.MnemoColors

/** The button on Today that opens the mode sheet; names the mode when it is not General. */
@Composable
fun ModeButton(
    mode: StudyMode?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focused = mode != null
    Row(
        modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (focused) MnemoColors.coral else MnemoColors.surface2)
            .border(1.dp, if (focused) MnemoColors.coral else MnemoColors.outline, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (focused) MnemoColors.surface else MnemoColors.text
        Icon(MnemoIcons.Decks, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            mode?.name ?: "General",
            style = MaterialTheme.typography.titleSmall,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp),
        )
    }
}

/**
 * Choose mode: General first, then the saved modes. Tap switches, long-press edits (General
 * can't be edited), "New mode" makes one.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ModeSheet(
    current: StudyMode?,
    modes: List<StudyMode>,
    decks: List<Deck>,
    deckStats: List<TodayDeck>,
    msPerCard: Long,
    onSelect: (Long?) -> Unit,
    onSave: (StudyMode) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by remember { mutableStateOf<StudyMode?>(null) }
    editing?.let { m ->
        ModeEditor(
            mode = m,
            decks = decks,
            deckStats = deckStats,
            msPerCard = msPerCard,
            onSave = {
                onSave(it)
                editing = null
            },
            onDelete =
                if (m.id != 0L) {
                    {
                        onDelete(m.id)
                        editing = null
                    }
                } else {
                    null
                },
            onDismiss = { editing = null },
        )
        return
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MnemoColors.surface2) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
        ) {
            Text("Choose mode", style = MaterialTheme.typography.headlineSmall, color = MnemoColors.text)
            Spacer(Modifier.size(8.dp))
            if (current?.id == app.mnemo.domain.review.StudyModes.QUICK_ID) {
                ModeRow("Focus: ${current.name}", "Today only", true, onClick = { onSelect(current.id) }, onLongClick = null)
            }
            ModeRow("General", "All decks", current == null, onClick = { onSelect(null) }, onLongClick = null)
            modes.sortedBy { it.name.lowercase() }.forEach { m ->
                val n = m.deckIds.count { id -> decks.any { it.id == id } }
                ModeRow(
                    m.name,
                    (if (n == 1) "1 deck" else "$n decks") + (m.reminderHour?.let { " · reminder at $it:00" } ?: ""),
                    current?.id == m.id,
                    onClick = { onSelect(m.id) },
                    onLongClick = { editing = m },
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { editing = StudyMode(0, "", emptyList()) }
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(MnemoIcons.Plus, contentDescription = null, tint = MnemoColors.coral, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text("New mode", style = MaterialTheme.typography.titleSmall, color = MnemoColors.coral)
            }
            if (modes.isNotEmpty()) {
                Text("Long-press a mode to edit it", style = MaterialTheme.typography.bodySmall, color = MnemoColors.text3)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModeRow(
    name: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall, color = MnemoColors.text)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MnemoColors.text2)
        }
        if (selected) Icon(MnemoIcons.Check, contentDescription = "Current mode", tint = MnemoColors.coral, modifier = Modifier.size(20.dp))
    }
}

/**
 * Name the mode and switch on its decks, as a bottom sheet like the update sheet. Top-level decks
 * only; a deck brings its sub-decks along. The footer stays put and shows what a day in this mode
 * costs (cards due now across the picked decks, and about how long they take).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ModeEditor(
    mode: StudyMode,
    decks: List<Deck>,
    deckStats: List<TodayDeck>,
    msPerCard: Long,
    onSave: (StudyMode) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(mode.name) }
    var picked by remember { mutableStateOf(mode.deckIds.toSet()) }
    var reminder by remember { mutableStateOf(mode.reminderHour) }
    var query by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val choices = decks.filter { it.parentId == null }.sortedBy { it.name.lowercase() }
    val stats = remember(deckStats) { deckStats.associateBy { it.deck.id } }
    val shown = if (query.isBlank()) choices else choices.filter { it.name.contains(query.trim(), ignoreCase = true) }
    val chosen = choices.filter { it.id in picked }
    val due = chosen.sumOf { stats[it.id]?.due?.total ?: 0 }
    val minutes = if (due == 0) 0 else ((due * msPerCard + 59_999) / 60_000).toInt()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MnemoColors.surface2) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MnemoColors.coral.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(MnemoIcons.Decks, contentDescription = null, tint = MnemoColors.coral, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (mode.id ==
                            0L
                        ) {
                            "New mode"
                        } else {
                            "Edit mode"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MnemoColors.text,
                    )
                    Text(
                        "Pick the decks to study while this mode is on",
                        style = MaterialTheme.typography.bodySmall,
                        color = MnemoColors.text2,
                    )
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(8.dp))
                MnemoTextField(
                    name,
                    {
                        name = it
                        error = null
                    },
                    label = "Name",
                    placeholder = "Exam week",
                    singleLine = true,
                    onSubmit = {},
                )
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Decks", style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2)
                    Text(
                        " · ${chosen.size} of ${choices.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (chosen.isEmpty()) MnemoColors.text3 else MnemoColors.coral,
                        modifier = Modifier.weight(1f),
                    )
                    val all = chosen.size == choices.size && choices.isNotEmpty()
                    Text(
                        if (all) "Clear" else "Select all",
                        style = MaterialTheme.typography.labelLarge,
                        color = MnemoColors.coral,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    picked = if (all) emptySet() else choices.map { it.id }.toSet()
                                    error = null
                                }.padding(horizontal = 8.dp, vertical = 8.dp),
                    )
                }
                if (choices.size > 6) {
                    Spacer(Modifier.height(4.dp))
                    MnemoTextField(query, { query = it }, placeholder = "Search decks", singleLine = true, onSubmit = {})
                }
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MnemoColors.surface)) {
                    if (shown.isEmpty()) {
                        Text(
                            "No deck matches \"${query.trim()}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MnemoColors.text2,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    shown.forEachIndexed { i, d ->
                        if (i > 0) HorizontalDivider(color = MnemoColors.outline, modifier = Modifier.padding(start = 60.dp))
                        DeckToggleRow(d, stats[d.id], d.id in picked) {
                            picked = if (d.id in picked) picked - d.id else picked + d.id
                            error = null
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(MnemoIcons.Clock, contentDescription = null, tint = MnemoColors.coral, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Extra reminder",
                        style = MaterialTheme.typography.labelLarge,
                        color = MnemoColors.text2,
                        modifier = Modifier.weight(1f),
                    )
                    Text("On top of your daily one", style = MaterialTheme.typography.bodySmall, color = MnemoColors.text3)
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 4,
                ) {
                    REMINDER_HOURS.forEach { h ->
                        val on = h == reminder
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (on) MnemoColors.coral.copy(alpha = 0.16f) else MnemoColors.surface)
                                .border(1.dp, if (on) MnemoColors.coral else MnemoColors.outline, RoundedCornerShape(12.dp))
                                .selectable(selected = on, role = Role.RadioButton) { reminder = h }
                                .heightIn(min = 44.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                h?.let { "$it:00" } ?: "Off",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (on) MnemoColors.coral else MnemoColors.text,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            HorizontalDivider(color = MnemoColors.outline)
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 12.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        error ?: if (chosen.isEmpty()) {
                            "No decks picked yet"
                        } else if (due == 1) {
                            "1 card due now"
                        } else {
                            "$due cards due now"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (error != null) MnemoColors.gradeAgain else MnemoColors.text2,
                        modifier = Modifier.weight(1f),
                    )
                    if (error == null && minutes > 0) {
                        Text("about $minutes min", style = MaterialTheme.typography.bodySmall, color = MnemoColors.text2)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = MnemoColors.gradeAgain) }
                    TextButton(onClick = onDismiss) { Text("Cancel", color = MnemoColors.text2) }
                    Spacer(Modifier.width(4.dp))
                    MnemoButton(
                        if (mode.id == 0L) "Create mode" else "Save",
                        onClick = {
                            when {
                                name.isBlank() -> error = "Enter a name"
                                picked.isEmpty() -> error = "Pick at least one deck"
                                else ->
                                    onSave(
                                        mode.copy(
                                            name = name.trim(),
                                            deckIds = choices.map { it.id }.filter { it in picked },
                                            reminderHour = reminder,
                                        ),
                                    )
                            }
                        },
                        primary = true,
                        height = 48.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** One deck in the editor: a letter tile, its size and what's due, and a switch. */
@Composable
private fun DeckToggleRow(
    deck: Deck,
    stat: TodayDeck?,
    on: Boolean,
    onToggle: () -> Unit,
) {
    val tint =
        when ((deck.name.hashCode() and Int.MAX_VALUE) % 4) {
            0 -> MnemoColors.lavender
            1 -> MnemoColors.sky
            2 -> MnemoColors.lime
            else -> MnemoColors.coral
        }
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch) { onToggle() }
            .heightIn(min = 60.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                deck.name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•",
                style = MaterialTheme.typography.titleSmall,
                color = tint,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                deck.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MnemoColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (stat != null) {
                val d = stat.due.total
                Row {
                    Text(
                        (if (stat.cards == 1) "1 card" else "${stat.cards} cards") + " · ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MnemoColors.text3,
                    )
                    Text(
                        if (d == 0) "nothing due" else "$d due",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (d > 0) MnemoColors.coral else MnemoColors.text3,
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = on,
            onCheckedChange = null,
            colors =
                SwitchDefaults.colors(
                    checkedTrackColor = MnemoColors.coral,
                    checkedThumbColor = MnemoColors.onCoral,
                    checkedBorderColor = MnemoColors.coral,
                    uncheckedTrackColor = MnemoColors.surface3,
                    uncheckedThumbColor = MnemoColors.text3,
                    uncheckedBorderColor = MnemoColors.outlineStrong,
                ),
        )
    }
}

private val REMINDER_HOURS = listOf<Int?>(null, 7, 9, 12, 15, 18, 20, 22)
