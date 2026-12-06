package app.mnemo.ui.review

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mnemo.domain.model.Rating
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.components.MnemoIcons
import app.mnemo.ui.theme.MnemoColors

@Composable
internal fun FinishedView(
    state: ReviewUiState,
    onExit: () -> Unit,
    onUndo: () -> Unit,
    onMissed: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (state.stealth) {
                Text(
                    if (state.total == 0) "No cards" else "All ${state.total} cards seen",
                    style = MaterialTheme.typography.displaySmall,
                    color = MnemoColors.text,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (state.total ==
                        0
                    ) {
                        "${state.deckName.substringBefore(" · ").replace("::", " › ")} has no cards to show."
                    } else {
                        "Nothing was graded or rescheduled."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MnemoColors.text2,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))
                if (state.canUndo) {
                    MnemoButton("Back to the last card", onClick = onUndo, height = 52.dp, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                }
                MnemoButton("Done", onClick = onExit, primary = true, height = 52.dp, modifier = Modifier.fillMaxWidth())
                return@Column
            }
            if (state.total == 0) {
                Box(
                    Modifier.size(72.dp).clip(RoundedCornerShape(36.dp)).background(MnemoColors.lime),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(MnemoIcons.Check, contentDescription = null, tint = MnemoColors.onLime, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.height(20.dp))
                Text("Nothing due", style = MaterialTheme.typography.displaySmall, color = MnemoColors.text)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Come back later, or add new cards to ${state.deckName}.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MnemoColors.text2,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))
                MnemoButton("Done", onClick = onExit, primary = true, height = 52.dp, modifier = Modifier.fillMaxWidth())
                return@Column
            }
            val answered = state.sessionCorrect + state.sessionAgain
            val minutes = ((state.sessionMs + 30_000) / 60_000).toInt()
            val right = if (answered == 0) 0 else state.sessionCorrect * 100 / answered
            // The score ring: the one number that matters most.
            val sweep = remember { Animatable(0f) }
            LaunchedEffect(right) { sweep.animateTo(right / 100f, tween(700, easing = FastOutSlowInEasing)) }
            val track = MnemoColors.surface2
            val ringColor =
                when {
                    right >= 85 -> MnemoColors.lime
                    right >= 65 -> MnemoColors.gradeHard
                    else -> MnemoColors.gradeAgain
                }
            Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val w = 12.dp.toPx()
                    val inset = w / 2
                    val arcSize =
                        androidx.compose.ui.geometry
                            .Size(size.width - w, size.height - w)
                    val tl =
                        androidx.compose.ui.geometry
                            .Offset(inset, inset)
                    drawArc(
                        track,
                        0f,
                        360f,
                        false,
                        tl,
                        arcSize,
                        style =
                            androidx.compose.ui.graphics.drawscope
                                .Stroke(w),
                    )
                    drawArc(
                        ringColor,
                        -90f,
                        360f * sweep.value,
                        false,
                        tl,
                        arcSize,
                        style =
                            androidx.compose.ui.graphics.drawscope
                                .Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (answered == 0) "—" else "$right%", style = MaterialTheme.typography.headlineLarge, color = MnemoColors.text)
                    Text("right", style = MaterialTheme.typography.labelMedium, color = MnemoColors.text2)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                when {
                    state.previewOnly -> "Practice done"
                    right >= 90 -> "Excellent"
                    right >= 75 -> "Nice work"
                    right >= 50 -> "Good effort"
                    else -> "Tough one"
                },
                style = MaterialTheme.typography.displaySmall,
                color = MnemoColors.text,
            )
            Spacer(Modifier.height(6.dp))
            val time = if (minutes < 1) "under a minute" else "$minutes min"
            val streak = if (state.streak > 0) " · ${state.streak}-day streak" else ""
            Text(
                "$answered ${if (answered == 1) "card" else "cards"} in $time$streak",
                style = MaterialTheme.typography.bodyMedium,
                color = MnemoColors.text2,
            )
            // How you graded: one bar in the four grade colours.
            if (answered > 0) {
                Spacer(Modifier.height(24.dp))
                Row(
                    Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Rating.entries.forEach { r ->
                        val n = state.grades[r] ?: 0
                        if (n > 0) Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(gradeColors(r).first))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Rating.entries.forEach { r ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(gradeColors(r).first))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "${state.grades[r] ?: 0} ${r.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MnemoColors.text2,
                            )
                        }
                    }
                }
            }
            // What comes next.
            if (!state.previewOnly) {
                Spacer(Modifier.height(20.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(
                            RoundedCornerShape(16.dp),
                        ).background(MnemoColors.surface)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(MnemoIcons.Clock, contentDescription = null, tint = MnemoColors.text2, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Next due", style = MaterialTheme.typography.titleSmall, color = MnemoColors.text, modifier = Modifier.weight(1f))
                    val soon = state.missed.size
                    val parts =
                        listOfNotNull(
                            if (soon > 0) "$soon in ${state.soonLabel ?: "a few min"}" else null,
                            "${state.dueTomorrow} tomorrow",
                        )
                    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text2)
                }
            }
            Spacer(Modifier.height(24.dp))
            MnemoButton("Done", onClick = onExit, primary = true, height = 52.dp, modifier = Modifier.fillMaxWidth())
            val missed = state.missed.distinct().size
            if (missed > 0 || state.canUndo) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (missed > 0) {
                        MnemoButton(
                            "Review the $missed missed",
                            onClick = onMissed,
                            height = 48.dp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (state.canUndo) {
                        MnemoButton(
                            "Undo",
                            onClick = onUndo,
                            icon = MnemoIcons.Undo,
                            height = 48.dp,
                            modifier = if (missed > 0) Modifier else Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
