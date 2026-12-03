package app.mnemo.ui.decks

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mnemo.data.catalog.CatalogEntry
import app.mnemo.data.catalog.DeckCatalog
import app.mnemo.di.AppGraph
import app.mnemo.platform.decodeImage
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.theme.MnemoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The deck catalog: ready-made decks downloaded from GitHub ([DeckCatalog]), each with Download,
 * Update (a newer version is out) or Installed.
 */
@Composable
fun GetDecksDialog(
    graph: AppGraph,
    onDismiss: () -> Unit,
    onInstalled: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<CatalogEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    // Bumped after an install so the buttons re-read the installed versions.
    var installs by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        runCatching { withContext(Dispatchers.Default) { DeckCatalog.fetchIndex() } }
            .onSuccess { entries = it.decks }
            .onFailure { error = "Could not load the deck list. Check your internet connection." }
    }

    AlertDialog(
        onDismissRequest = { if (busy == null) onDismiss() },
        containerColor = MnemoColors.surface2,
        title = { Text("Get decks", color = MnemoColors.text) },
        text = {
            Column {
                when {
                    error != null -> Text(error!!, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text2)
                    entries == null -> Text("Loading…", style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text2)
                    else ->
                        LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(entries!!, key = { it.id }) { entry ->
                                val have = remember(installs, entry.id) { DeckCatalog.installedVersion(entry.id) }
                                CatalogRow(
                                    entry = entry,
                                    action =
                                        when {
                                            busy == entry.id -> "Working…"
                                            have == null -> "Download"
                                            have < entry.version -> "Update"
                                            else -> null
                                        },
                                    enabled = busy == null,
                                ) {
                                    busy = entry.id
                                    scope.launch {
                                        status =
                                            runCatching {
                                                withContext(Dispatchers.Default) {
                                                    DeckCatalog.download(graph, entry) { status = it }
                                                }
                                            }.fold(
                                                { n -> "${entry.name}: $n cards added or updated." },
                                                { "Download failed: ${it.message}" },
                                            )
                                        busy = null
                                        installs++
                                        onInstalled()
                                    }
                                }
                            }
                        }
                }
                status?.let {
                    Spacer(Modifier.padding(top = 10.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MnemoColors.success)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = busy == null) { Text("Done", color = MnemoColors.coral) }
        },
    )
}

@Composable
private fun CatalogRow(
    entry: CatalogEntry,
    action: String?,
    enabled: Boolean,
    onAction: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MnemoColors.surface)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cover by produceState<ImageBitmap?>(null, entry.id, entry.image) {
            value = withContext(Dispatchers.Default) { DeckCatalog.fetchImage(entry)?.let { decodeImage(it) } }
        }
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(MnemoColors.surface2)) {
            cover?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp)) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MnemoColors.text)
            if (entry.description.isNotBlank()) {
                Text(entry.description, style = MaterialTheme.typography.bodySmall, color = MnemoColors.text2)
            }
            Text(
                "${entry.notes} notes · " + if (entry.sizeKb >= 1024) "${entry.sizeKb / 1024} MB" else "${entry.sizeKb} kB",
                style = MaterialTheme.typography.labelSmall,
                color = MnemoColors.text3,
            )
        }
        Spacer(Modifier.width(10.dp))
        if (action == null) {
            Text("Installed", style = MaterialTheme.typography.labelLarge, color = MnemoColors.success)
        } else {
            MnemoButton(action, onClick = onAction, primary = action != "Working…", enabled = enabled, height = 36.dp)
        }
    }
}
