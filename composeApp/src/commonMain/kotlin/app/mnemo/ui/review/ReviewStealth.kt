package app.mnemo.ui.review

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mnemo.platform.isMobilePlatform
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.components.MnemoTextField
import app.mnemo.ui.theme.MnemoColors

/** Stealth's buttons in place of the grades: page back and forth, or jump anywhere. */
@Composable
internal fun StealthBar(
    state: ReviewUiState,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onJump: () -> Unit,
) {
    val number = (state.done + 1).coerceAtMost(state.total)
    val chapter = state.chapters.lastOrNull { it.start <= state.done }
    Text(
        "Card $number of ${state.total}" + (chapter?.let { " · ${it.name}" } ?: ""),
        style = MaterialTheme.typography.labelMedium,
        color = MnemoColors.text2,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    val h = if (isMobilePlatform) 60.dp else 56.dp
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MnemoButton(
            "Back",
            onClick = onBack,
            enabled = state.canUndo,
            height = h,
            kbd = if (isMobilePlatform) null else "←",
            modifier = Modifier.weight(1f),
        )
        MnemoButton(
            if (state.chapters.size > 1) "Chapters" else "Go to",
            onClick = onJump,
            height = h,
            kbd = if (isMobilePlatform) null else "G",
            modifier = Modifier.weight(1.2f),
        )
        MnemoButton(
            "Next",
            onClick = onNext,
            primary = true,
            height = h,
            kbd = if (isMobilePlatform) null else "→",
            modifier = Modifier.weight(1.4f),
        )
    }
}

/** Stealth: type a card number, or pick the chapter (sub-deck) to start reading from. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun JumpSheet(
    state: ReviewUiState,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var number by remember { mutableStateOf("") }
    val target = number.toIntOrNull()?.takeIf { it in 1..state.total }
    val current = state.chapters.lastOrNull { it.start <= state.done }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MnemoColors.surface2,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text("Go to", style = MaterialTheme.typography.headlineSmall, color = MnemoColors.text)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                MnemoTextField(
                    value = number,
                    onValueChange = { t -> number = t.filter { it.isDigit() }.take(6) },
                    label = "Card number (1–${state.total})",
                    placeholder = "${(state.done + 1).coerceAtMost(state.total)}",
                    singleLine = true,
                    onSubmit = { target?.let { onJump(it - 1) } },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                MnemoButton("Go", onClick = { target?.let { onJump(it - 1) } }, primary = true, enabled = target != null, height = 48.dp)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MnemoButton("First card", onClick = { onJump(0) }, height = 40.dp, modifier = Modifier.weight(1f))
                MnemoButton("Last card", onClick = { onJump(state.total - 1) }, height = 40.dp, modifier = Modifier.weight(1f))
            }
            if (state.chapters.size > 1) {
                Spacer(Modifier.height(16.dp))
                Text("Chapters", style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2)
                Spacer(Modifier.height(4.dp))
                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(state.chapters.size) { i ->
                        val c = state.chapters[i]
                        val here = c == current
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (here) MnemoColors.surface3 else Color.Transparent)
                                .clickable(role = Role.Button) { onJump(c.start) }
                                .padding(start = 10.dp + 14.dp * c.depth.coerceAtMost(4), end = 10.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                c.name.substringAfterLast(" › "),
                                style = MaterialTheme.typography.titleSmall,
                                color = MnemoColors.text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (c.count == 1) "card ${c.start + 1}" else "cards ${c.start + 1}–${c.start + c.count}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MnemoColors.text2,
                            )
                        }
                    }
                }
            }
        }
    }
}
