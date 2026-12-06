package app.mnemo.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mnemo.ui.components.Eyebrow
import app.mnemo.ui.components.MnemoIcons
import app.mnemo.ui.theme.MnemoColors

/** A titled group of rows on one rounded surface. */
@Composable
internal fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column {
        Box(Modifier.padding(start = 4.dp)) { Eyebrow(title) }
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MnemoColors.surface2),
            content = content,
        )
    }
}

/** One setting: icon, name, one-line hint and current value; tapping it opens its controls underneath. */
@Composable
internal fun SettingRow(
    title: String,
    hint: String,
    icon: ImageVector,
    tint: Color,
    value: String,
    first: Boolean,
    open: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!first) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(start = 60.dp)
                .height(1.dp)
                .background(MnemoColors.outline),
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(tint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MnemoColors.onLime, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MnemoColors.text)
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MnemoColors.text2,
                // Two lines, so the hint reads in full next to a value.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (value.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(value, style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2, maxLines = 1)
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            MnemoIcons.Chevron,
            contentDescription = if (open) "Close" else "Open",
            tint = MnemoColors.text3,
            modifier = Modifier.size(16.dp).rotate(if (open) 90f else 0f),
        )
    }
    if (open) {
        Column(Modifier.fillMaxWidth().padding(start = 60.dp, end = 16.dp, bottom = 16.dp), content = content)
    }
}

@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MnemoColors.text2)
    Spacer(Modifier.height(10.dp))
}
