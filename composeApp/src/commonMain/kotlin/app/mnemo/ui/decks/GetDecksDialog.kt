package app.mnemo.ui.decks

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.items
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
import app.mnemo.platform.logged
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
            .logged("Load deck catalog")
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
                        // Three across, three rows tall; more decks scroll.
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                            columns =
                                androidx.compose.foundation.lazy.grid.GridCells
                                    .Fixed(3),
                            modifier = Modifier.heightIn(max = TILE_HEIGHT * 3 + 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(entries!!, key = { it.id }) { entry ->
                                val have = remember(installs, entry.id) { DeckCatalog.installedVersion(entry.id) }
                                CatalogTile(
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
                                            }.logged("Download deck ${entry.id}").fold(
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

private val TILE_HEIGHT = 168.dp

/** One deck in the 3×3 grid: cover, name, size, and Download / Update / Installed. */
@Composable
private fun CatalogTile(
    entry: CatalogEntry,
    action: String?,
    enabled: Boolean,
    onAction: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(TILE_HEIGHT)
            .clip(RoundedCornerShape(16.dp))
            .background(MnemoColors.surface)
            .clickable(enabled = enabled && action != null && action != "Working…", onClick = onAction)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val cover by produceState<ImageBitmap?>(null, entry.id, entry.image) {
            value = withContext(Dispatchers.Default) { DeckCatalog.fetchImage(entry)?.let { decodeImage(it) } }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.6f)
                .clip(RoundedCornerShape(12.dp))
                .background(MnemoColors.surface2),
        ) {
            cover?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            entry.name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MnemoColors.text,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        Text(
            if (entry.sizeKb >= 1024) "${entry.sizeKb / 1024} MB" else "${entry.sizeKb} kB",
            style = MaterialTheme.typography.labelSmall,
            color = MnemoColors.text3,
        )
        Spacer(Modifier.height(4.dp))
        val (label, bg, fg) =
            when (action) {
                null -> Triple("Installed", MnemoColors.surface2, MnemoColors.success)
                "Working…" -> Triple("…", MnemoColors.surface2, MnemoColors.text2)
                else -> Triple(action, MnemoColors.coral, MnemoColors.onCoral)
            }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 1,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(bg)
                    .padding(vertical = 5.dp),
        )
    }
}
