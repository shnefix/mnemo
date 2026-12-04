package app.mnemo.ui.today

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mnemo.domain.model.Deck
import app.mnemo.domain.review.StudyMode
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
    onSelect: (Long?) -> Unit,
    onSave: (StudyMode) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by remember { mutableStateOf<StudyMode?>(null) }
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
    editing?.let { m ->
        ModeEditor(
            mode = m,
            decks = decks,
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

/** Name the mode and tick its decks. Top-level decks only; a deck brings its sub-decks along. */
@Composable
private fun ModeEditor(
    mode: StudyMode,
    decks: List<Deck>,
    onSave: (StudyMode) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(mode.name) }
    var picked by remember { mutableStateOf(mode.deckIds.toSet()) }
    var reminder by remember { mutableStateOf(mode.reminderHour) }
    var error by remember { mutableStateOf<String?>(null) }
    val choices = decks.filter { it.parentId == null }.sortedBy { it.name.lowercase() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MnemoColors.surface2,
        title = { Text(if (mode.id == 0L) "New mode" else "Edit mode", color = MnemoColors.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                Spacer(Modifier.size(8.dp))
                Text("Decks", style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2)
                choices.forEach { d ->
                    val on = d.id in picked
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable {
                            picked = if (on) picked - d.id else picked + d.id
                            error = null
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = on,
                            onCheckedChange = null,
                            colors = CheckboxDefaults.colors(checkedColor = MnemoColors.coral),
                            modifier = Modifier.padding(8.dp),
                        )
                        Text(d.name, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text)
                    }
                }
                Spacer(Modifier.size(8.dp))
                Text("Extra reminder while in this mode", style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (listOf<Int?>(null) + listOf(7, 9, 12, 15, 18, 20, 22)).forEach { h ->
                        val on = h == reminder
                        Text(
                            h?.let { "$it:00" } ?: "Off",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (on) MnemoColors.surface else MnemoColors.text,
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (on) MnemoColors.coral else MnemoColors.surface)
                                    .clickable { reminder = h }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MnemoColors.gradeAgain) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    name.isBlank() -> error = "Enter a name"
                    picked.isEmpty() -> error = "Pick at least one deck"
                    else ->
                        onSave(
                            mode.copy(name = name.trim(), deckIds = choices.map { it.id }.filter { it in picked }, reminderHour = reminder),
                        )
                }
            }) { Text("Save", color = MnemoColors.coral) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = MnemoColors.gradeAgain) }
                TextButton(onClick = onDismiss) { Text("Cancel", color = MnemoColors.text2) }
            }
        },
    )
}
