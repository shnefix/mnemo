package app.mnemo.ui.update

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.mnemo.LocalAppGraph
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.components.MnemoIcons
import app.mnemo.ui.theme.MnemoColors

/** The update offer as a bottom sheet: ready, downloading (with progress) or failed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSheetHost() {
    val update by UpdateCenter.offer.collectAsState()
    val visible by UpdateCenter.visible.collectAsState()
    val phase by UpdateCenter.phase.collectAsState()
    val u = update ?: return
    if (!visible) return
    val graph = LocalAppGraph.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (phase is UpdateCenter.Phase.Downloading) UpdateCenter.hide() else UpdateCenter.later() },
        sheetState = sheet,
        containerColor = MnemoColors.surface2,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
        ) {
            when (val p = phase) {
                UpdateCenter.Phase.Ready -> Ready(u, onUpdate = { UpdateCenter.start { graph.clock.now() } })
                is UpdateCenter.Phase.Downloading -> Downloading(u, p, now = graph.clock.now())
                is UpdateCenter.Phase.Failed -> Failed(p, onRetry = { UpdateCenter.start { graph.clock.now() } })
            }
        }
    }
}

@Composable
private fun Header(
    title: String,
    subtitle: String,
    danger: Boolean = false,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (danger) MnemoColors.gradeAgainBg else MnemoColors.coral.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (danger) MnemoIcons.Info else MnemoIcons.Import,
                contentDescription = null,
                tint = if (danger) MnemoColors.gradeAgain else MnemoColors.coral,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MnemoColors.text)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text2)
        }
    }
}

@Composable
private fun Chip(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MnemoColors.text2,
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(MnemoColors.surface).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ready(
    u: app.mnemo.platform.AppUpdate,
    onUpdate: () -> Unit,
) {
    var all by remember { mutableStateOf(false) }
    Header("Update available", if (u.fromVersion.isNotEmpty()) "${u.fromVersion} → ${u.versionName}" else u.versionName)
    Spacer(Modifier.height(14.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (u.sizeBytes > 0) Chip(megabytes(u.sizeBytes))
        releasedLabel(u.publishedOn)?.let { Chip(it) }
        Chip("Your cards stay safe")
    }
    if (u.changes.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        Text("What's new", style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2)
        Spacer(Modifier.height(6.dp))
        val shown = if (all) u.changes else u.changes.take(SHOWN)
        shown.forEach { line ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(MnemoColors.coral),
                )
                Spacer(Modifier.width(10.dp))
                Text(line, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text)
            }
        }
        if (!all && u.changes.size > SHOWN) {
            Text(
                "+${u.changes.size - SHOWN} more · See all",
                style = MaterialTheme.typography.bodySmall,
                color = MnemoColors.coral,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { all = true }.padding(vertical = 6.dp),
            )
        }
    }
    Spacer(Modifier.height(18.dp))
    MnemoButton(
        if (u.sizeBytes > 0) "Update now · ${megabytes(u.sizeBytes)}" else "Update now",
        onClick = onUpdate,
        primary = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextLink("Later", MnemoColors.text2) { UpdateCenter.later() }
        TextLink("Skip this version", MnemoColors.text3) { UpdateCenter.skip() }
    }
}

@Composable
private fun Downloading(
    u: app.mnemo.platform.AppUpdate,
    p: UpdateCenter.Phase.Downloading,
    now: Long,
) {
    Text("Downloading ${u.versionName}", style = MaterialTheme.typography.titleLarge, color = MnemoColors.text)
    Text("You can keep studying", style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text2)
    Spacer(Modifier.height(16.dp))
    val fraction = if (p.total > 0) (p.done.toFloat() / p.total).coerceIn(0f, 1f) else 0f
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MnemoColors.surface),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MnemoColors.coral),
        )
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        Text(
            if (p.total > 0) "${megabytes(p.done)} of ${megabytes(p.total)}" else megabytes(p.done),
            style = MaterialTheme.typography.bodySmall,
            color = MnemoColors.text3,
            modifier = Modifier.weight(1f),
        )
        val left = secondsLeft(p, now)
        Text(
            "${(fraction * 100).toInt()}%" + (left?.let { " · about $it s left" } ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = MnemoColors.text3,
        )
    }
    Spacer(Modifier.height(18.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MnemoButton("Hide", onClick = { UpdateCenter.hide() }, modifier = Modifier.weight(1f))
        MnemoButton("Cancel", onClick = { UpdateCenter.cancel() }, modifier = Modifier.weight(1f))
    }
    Spacer(Modifier.height(10.dp))
    Text(
        "Android will ask you to confirm the install",
        style = MaterialTheme.typography.bodySmall,
        color = MnemoColors.text3,
        modifier = Modifier.fillMaxWidth(),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
}

@Composable
private fun Failed(
    p: UpdateCenter.Phase.Failed,
    onRetry: () -> Unit,
) {
    Header(
        "Download stopped",
        if (p.done > 0 && p.total > 0) "Got ${megabytes(p.done)} of ${megabytes(p.total)}" else "Nothing downloaded yet",
        danger = true,
    )
    Spacer(Modifier.height(14.dp))
    Text(p.message, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text)
    if (p.done > 0) {
        Text("Mnemo will pick up where it stopped.", style = MaterialTheme.typography.bodySmall, color = MnemoColors.text2)
    }
    Spacer(Modifier.height(18.dp))
    MnemoButton("Try again", onClick = onRetry, primary = true, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        TextLink("Later", MnemoColors.text2) { UpdateCenter.later() }
    }
}

@Composable
private fun TextLink(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 12.dp),
    )
}

private const val SHOWN = 3

/** Seconds left at the speed since this download (or resume) started; null until it is measurable. */
private fun secondsLeft(
    p: UpdateCenter.Phase.Downloading,
    now: Long,
): Long? {
    val got = p.done - p.startedFrom
    val ms = now - p.startedAt
    if (got <= 0 || ms < 800 || p.total <= 0) return null
    return ((p.total - p.done) * ms / got / 1000).coerceAtLeast(1)
}

/** "Released today" / "Released yesterday" / "Released 3 days ago" / "Released 2026-11-30". */
@OptIn(kotlin.time.ExperimentalTime::class)
private fun releasedLabel(isoDate: String): String? {
    val d = runCatching { kotlinx.datetime.LocalDate.parse(isoDate) }.getOrNull() ?: return null
    val today =
        kotlin.time.Clock.System
            .now()
            .toEpochMilliseconds()
            .let {
                app.mnemo.domain.stats
                    .localDate(it)
            }
    val days = (today.toEpochDays() - d.toEpochDays()).toLong()
    return when {
        days <= 0 -> "Released today"
        days == 1L -> "Released yesterday"
        days < 30 -> "Released $days days ago"
        else -> "Released $isoDate"
    }
}
