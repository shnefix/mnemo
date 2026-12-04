package app.mnemo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.mnemo.ui.nav.LocalWindowSize
import app.mnemo.ui.nav.WindowSize
import app.mnemo.ui.theme.MnemoColors
import app.mnemo.ui.theme.masteryColor

/** A raised surface on the black ground. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    color: Color = MnemoColors.surface,
    radius: Dp = 20.dp,
    padding: PaddingValues = PaddingValues(20.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var m = modifier.clip(RoundedCornerShape(radius)).background(color)
    if (onClick != null) m = m.clickable(role = Role.Button, onClick = onClick)
    Column(modifier = m.padding(padding), content = content)
}

/** Page title with optional subtitle, Design A style. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    actions: @Composable FlowRowScope.() -> Unit = {},
) {
    val titleBlock: @Composable (Modifier) -> Unit = { mod ->
        // Title first, then the line about it, as on Decks and Browse.
        Column(mod) {
            Text(title, style = MaterialTheme.typography.displaySmall, color = MnemoColors.text)
            if (subtitle != null && subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2)
            }
        }
    }
    if (LocalWindowSize.current == WindowSize.Compact) {
        // Phone: actions wrap under the title instead of squeezing it to zero width.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            titleBlock(Modifier.fillMaxWidth())
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            titleBlock(Modifier.weight(1f))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}

@Composable
fun MnemoButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 44.dp,
    kbd: String? = null,
) {
    // Disabled still reads as "the main button, not yet": a faded coral for primary, and
    // secondary text (not the faint hint grey) so the label stays legible.
    val bg =
        when {
            !enabled && primary -> MnemoColors.coral.copy(alpha = 0.3f)
            !enabled -> MnemoColors.surface2
            primary -> MnemoColors.coral
            danger -> MnemoColors.gradeAgainBg
            else -> MnemoColors.surface2
        }
    val fg =
        when {
            !enabled && primary -> MnemoColors.text.copy(alpha = 0.7f)
            !enabled -> MnemoColors.text2
            primary -> MnemoColors.onCoral
            danger -> MnemoColors.danger
            else -> MnemoColors.text
        }
    Row(
        modifier =
            modifier
                .heightIn(min = height)
                .clip(RoundedCornerShape(12.dp))
                .background(bg)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, color = fg)
            if (kbd != null && LocalWindowSize.current != WindowSize.Compact) {
                Spacer(Modifier.width(10.dp))
                Kbd(kbd, onDark = !primary)
            }
        }
    }
}

@Composable
fun IconActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MnemoColors.text2,
    background: Color = MnemoColors.surface2,
    size: Dp = 44.dp,
) {
    Box(
        modifier =
            modifier
                .size(size)
                .clip(RoundedCornerShape(size / 2))
                .background(background)
                .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/** Keyboard shortcut hint. */
@Composable
fun Kbd(
    text: String,
    onDark: Boolean = true,
) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = if (onDark) MnemoColors.text2 else MnemoColors.onCoral.copy(alpha = 0.8f),
        modifier =
            Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(if (onDark) MnemoColors.surface3 else Color.Black.copy(alpha = 0.12f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun Chip(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MnemoColors.surface2,
    textColor: Color = MnemoColors.text2,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    var m =
        modifier
            .height(32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) MnemoColors.coral else color)
    if (onClick != null) m = m.clickable(role = Role.Button, onClick = onClick)
    Box(m.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MnemoColors.onCoral else textColor,
        )
    }
}

/** Segmented control (Classic / Type / Speak, Q&A / Cloze / Both …). */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabledMask: List<Boolean>? = null,
) {
    val scrolls = options.size > 3 && LocalWindowSize.current == WindowSize.Compact
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(12.dp))
                .background(MnemoColors.surface2)
                .then(if (scrolls) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val enabled = enabledMask?.getOrNull(i) ?: true
            Box(
                modifier =
                    Modifier
                        .then(if (scrolls) Modifier else Modifier.weight(1f))
                        .height(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (on) MnemoColors.text else Color.Transparent)
                        .clickable(enabled = enabled, role = Role.RadioButton) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false,
                    modifier = if (scrolls) Modifier.padding(horizontal = 14.dp) else Modifier.padding(horizontal = 4.dp),
                    color =
                        when {
                            on -> MnemoColors.background
                            !enabled -> MnemoColors.text3
                            else -> MnemoColors.text2
                        },
                )
            }
        }
    }
}

/** Thin bar with a mastery percentage, colored by the mastery ramp. */
@Composable
fun MasteryBar(
    mastery: Double,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MnemoColors.surface3),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(mastery.coerceIn(0.0, 1.0).toFloat())
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(masteryColor(mastery)),
            )
        }
        if (showLabel) {
            Spacer(Modifier.width(10.dp))
            Text(
                "${(mastery * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MnemoColors.text,
                modifier = Modifier.width(40.dp),
            )
        }
    }
}

/** Stacked bar: new / learning / review. */
@Composable
fun DueBar(
    new: Int,
    learning: Int,
    review: Int,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp,
) {
    val total = (new + learning + review).coerceAtLeast(1)
    Row(modifier.height(height), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(new to MnemoColors.stateNew, learning to MnemoColors.stateLearning, review to MnemoColors.stateReview)
            .filter { it.first > 0 }
            .forEach { (n, c) ->
                Box(
                    Modifier
                        .weight(n.toFloat() / total)
                        .height(height)
                        .clip(RoundedCornerShape(4.dp))
                        .background(c),
                )
            }
        if (new + learning + review == 0) {
            Box(
                Modifier
                    .weight(1f)
                    .height(height)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MnemoColors.surface3),
            )
        }
    }
}

@Composable
fun LegendDot(
    color: Color,
    label: String,
    value: String? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MnemoColors.text2)
        if (value != null) {
            Spacer(Modifier.width(6.dp))
            Text(value, style = MaterialTheme.typography.labelMedium, color = MnemoColors.text)
        }
    }
}

/** Section label in small caps. */
@Composable
fun Eyebrow(
    text: String,
    color: Color = MnemoColors.text2,
) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold)
}

@Composable
fun StatTile(
    label: String,
    value: String,
    note: String? = null,
    modifier: Modifier = Modifier,
    accent: Color? = null,
) {
    Panel(modifier = modifier, padding = PaddingValues(18.dp)) {
        Eyebrow(label)
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.displayMedium, color = accent ?: MnemoColors.text)
        if (note != null) {
            Spacer(Modifier.height(2.dp))
            Text(note, style = MaterialTheme.typography.bodySmall, color = MnemoColors.text2)
        }
    }
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(MnemoColors.outline))
}

@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: @Composable (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().border(1.dp, MnemoColors.outline, RoundedCornerShape(20.dp)).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MnemoColors.text)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text2)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}
