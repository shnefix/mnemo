package app.mnemo.ui.review

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mnemo.domain.model.Rating
import app.mnemo.platform.isMobilePlatform
import app.mnemo.ui.components.Kbd
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.components.MnemoIcons
import app.mnemo.ui.theme.MnemoColors
import kotlin.math.roundToInt

@Composable
internal fun GradeBar(
    state: ReviewUiState,
    onGrade: (Rating) -> Unit,
) {
    Column {
        if (state.suggested != null) {
            Text(
                "Suggested: ${state.suggested.label}" + if (isMobilePlatform) "" else " · Enter accepts, 1–4 overrides",
                style = MaterialTheme.typography.labelMedium,
                color = MnemoColors.text2,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Rating.entries.forEach { r ->
                // All four look alike, so none nudges you; the suggested one (Type mode) gets a ring.
                val (fg, bg) = gradeColors(r)
                val suggested = state.suggested == r
                val ring = fg
                Column(
                    Modifier
                        .weight(1f)
                        .then(rise(r.ordinal))
                        .height(if (isMobilePlatform) 68.dp else 80.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(bg)
                        // The suggested grade (Type mode) gets a ring so Enter's target is obvious.
                        .then(if (suggested) Modifier.border(2.5.dp, ring, RoundedCornerShape(18.dp)) else Modifier)
                        .clickable(role = Role.Button) { onGrade(r) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(r.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = fg)
                    Text(
                        state.previews[r]?.intervalLabel ?: "",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = fg.copy(alpha = 0.85f),
                    )
                    if (!isMobilePlatform) {
                        Spacer(Modifier.height(2.dp))
                        Kbd(if (suggested) "⏎ / ${r.key}" else r.key)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActionsRow(
    state: ReviewUiState,
    compact: Boolean,
    onUndo: () -> Unit,
    onEdit: () -> Unit,
    onSuspend: () -> Unit,
    onBury: () -> Unit,
) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        MnemoButton(
            "Undo",
            onClick = onUndo,
            icon = MnemoIcons.Undo,
            enabled = state.canUndo,
            kbd = if (compact) null else "U",
            height = 40.dp,
        )
        MnemoButton("Edit", onClick = onEdit, icon = MnemoIcons.Edit, kbd = if (compact) null else "E", height = 40.dp)
        MnemoButton("Suspend", onClick = onSuspend, icon = MnemoIcons.Pause, kbd = if (compact) null else "S", height = 40.dp)
        MnemoButton("Bury", onClick = onBury, icon = MnemoIcons.Clock, kbd = if (compact) null else "B", height = 40.dp)
        state.view?.card?.let { c ->
            if (!compact && c.stability != null) {
                Text(
                    "S ${fmt(c.stability)} d · D ${fmt(c.difficulty ?: 0.0)} · R ${(state.retrievability * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MnemoColors.text3,
                )
            }
        }
    }
}

internal fun fmt(d: Double): String = ((d * 10).roundToInt() / 10.0).toString()
