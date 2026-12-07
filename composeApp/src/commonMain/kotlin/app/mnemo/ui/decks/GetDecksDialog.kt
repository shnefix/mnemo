package app.mnemo.ui.decks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.mnemo.data.catalog.CatalogEntry
import app.mnemo.data.catalog.DeckCatalog
import app.mnemo.di.AppGraph
import app.mnemo.platform.decodeImage
import app.mnemo.platform.logged
import app.mnemo.ui.components.MarkdownText
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.components.MnemoIcons
import app.mnemo.ui.components.MnemoTextField
import app.mnemo.ui.nav.LocalWindowSize
import app.mnemo.ui.nav.WindowSize
import app.mnemo.ui.theme.MnemoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a deck's button does: get it, update it, nothing (installed), or wait (downloading). */
private enum class DeckAction { Get, Update, Installed, Working }

/**
 * The deck store: ready-made decks downloaded from GitHub ([DeckCatalog]). A featured deck on
 * top, then one shelf per category; tapping a deck opens its details with a sample card and,
 * for an update, what is new. Full screen on a phone, a large panel on wider windows.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GetDecksDialog(
    graph: AppGraph,
    onDismiss: () -> Unit,
    onInstalled: () -> Unit,
    /** Where the catalog is read from (a local server in the screenshot test). */
    baseUrl: String = DeckCatalog.BASE_URL,
) {
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<CatalogEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loads by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusFailed by remember { mutableStateOf(false) }
    // Bumped after an install so the buttons re-read the installed versions.
    var installs by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<CatalogEntry?>(null) }
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    val covers = remember { mutableStateMapOf<String, ImageBitmap?>() }
    val compact = LocalWindowSize.current == WindowSize.Compact

    LaunchedEffect(loads) {
        error = null
        runCatching { withContext(Dispatchers.Default) { DeckCatalog.fetchIndex(baseUrl) } }
            .logged("Load deck catalog")
            .onSuccess { entries = it.decks }
            .onFailure { error = "Couldn't load the deck list. Check your internet connection." }
    }
    // A finished download's message stays a few seconds; progress lines stay while it runs.
    LaunchedEffect(status, busy) {
        if (status != null && busy == null) {
            delay(4000)
            status = null
        }
    }

    val installed = remember(installs, entries) { entries.orEmpty().associate { it.id to DeckCatalog.installedVersion(it.id) } }

    fun actionOf(entry: CatalogEntry): DeckAction {
        val have = installed[entry.id]
        return when {
            busy == entry.id -> DeckAction.Working
            have == null -> DeckAction.Get
            have < entry.version -> DeckAction.Update
            else -> DeckAction.Installed
        }
    }

    fun download(entry: CatalogEntry) {
        if (busy != null || actionOf(entry) == DeckAction.Installed) return
        busy = entry.id
        statusFailed = false
        scope.launch {
            val result =
                runCatching {
                    withContext(Dispatchers.Default) { DeckCatalog.download(graph, entry, baseUrl) { status = it } }
                }.logged("Download deck ${entry.id}")
            statusFailed = result.isFailure
            status =
                result.fold(
                    { n -> "${entry.name}: $n cards added or updated" },
                    { "Download failed: ${it.message}" },
                )
            busy = null
            installs++
            onInstalled()
        }
    }

    Dialog(
        onDismissRequest = {
            when {
                open != null -> open = null
                busy == null -> onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val frame =
            if (compact) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .widthIn(max = 920.dp)
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.9f)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, MnemoColors.outlineStrong, RoundedCornerShape(24.dp))
            }
        CompositionLocalProvider(LocalCatalogUrl provides baseUrl) {
            Box(frame.background(MnemoColors.background)) {
                LazyColumn(
                    Modifier.fillMaxSize().systemBarsPadding(),
                    contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item(key = "header") {
                        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Get decks", style = MaterialTheme.typography.headlineSmall, color = MnemoColors.text)
                                entries?.let {
                                    Text(
                                        "${it.size} ready-made decks · free",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MnemoColors.text2,
                                    )
                                }
                            }
                            IconButton(onClick = { if (busy == null) onDismiss() }) {
                                Icon(MnemoIcons.Close, contentDescription = "Close", tint = MnemoColors.text2)
                            }
                        }
                    }
                    item(key = "search") {
                        MnemoTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            placeholder = "Search decks",
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        )
                    }
                    val list = entries
                    when {
                        error != null ->
                            item(key = "error") {
                                Column(
                                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(error!!, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text2)
                                    MnemoButton("Try again", onClick = { loads++ }, primary = true)
                                }
                            }
                        list == null ->
                            item(key = "loading") { LoadingShelves() }
                        query.isNotBlank() -> {
                            val q = query.trim().lowercase()
                            val hits = list.filter { e -> listOf(e.name, e.description, e.category).any { q in it.lowercase() } }
                            item(key = "results") {
                                if (hits.isEmpty()) {
                                    Text(
                                        "No deck matches \"${query.trim()}\".",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MnemoColors.text2,
                                        modifier = Modifier.padding(horizontal = 20.dp),
                                    )
                                } else {
                                    FlowRow(
                                        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        hits.forEach { e -> DeckTile(e, actionOf(e), busy == null, covers, { open = e }, { download(e) }) }
                                    }
                                }
                            }
                        }
                        else -> {
                            val featured = list.firstOrNull { installed[it.id] == null && it.image != null } ?: list.firstOrNull()
                            if (featured != null) {
                                item(key = "featured") {
                                    FeaturedDeck(
                                        featured,
                                        actionOf(featured),
                                        busy == null,
                                        covers,
                                        { open = featured },
                                        { download(featured) },
                                    )
                                }
                            }
                            val shelves = list.groupBy { it.category.ifBlank { "More decks" } }
                            shelves.forEach { (category, decks) ->
                                item(key = "shelf-$category") {
                                    val all = category in expanded
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                category,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MnemoColors.text,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (decks.size > (if (compact) 2 else 5)) {
                                                Text(
                                                    if (all) "Show less" else "See all ${decks.size}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MnemoColors.coral,
                                                    modifier =
                                                        Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable(role = Role.Button) {
                                                                expanded = if (all) expanded - category else expanded + category
                                                            }.padding(horizontal = 6.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                        if (all) {
                                            FlowRow(
                                                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                decks.forEach { e ->
                                                    DeckTile(e, actionOf(e), busy == null, covers, { open = e }, { download(e) })
                                                }
                                            }
                                        } else {
                                            LazyRow(
                                                contentPadding = PaddingValues(horizontal = 20.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                items(decks, key = { it.id }) { e ->
                                                    DeckTile(e, actionOf(e), busy == null, covers, { open = e }, { download(e) })
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // The details sheet, over a scrim.
                AnimatedVisibility(open != null, enter = fadeIn(), exit = fadeOut()) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = null },
                    )
                }
                var shown by remember { mutableStateOf<CatalogEntry?>(null) }
                if (open != null) shown = open
                AnimatedVisibility(
                    open != null,
                    enter = slideInVertically { it },
                    exit = slideOutVertically { it },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    shown?.let { e ->
                        DeckDetails(
                            entry = e,
                            action = actionOf(e),
                            have = installed[e.id],
                            enabled = busy == null,
                            covers = covers,
                            onAction = { download(e) },
                            onClose = { open = null },
                        )
                    }
                }

                status?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (statusFailed) MnemoColors.danger else MnemoColors.text,
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .systemBarsPadding()
                                .padding(16.dp)
                                .widthIn(max = 480.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MnemoColors.surface3)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

private val LocalCatalogUrl = staticCompositionLocalOf { DeckCatalog.BASE_URL }

private val TILE_WIDTH = 140.dp

private fun sizeText(kb: Int) = if (kb >= 1024) "${kb / 1024} MB" else "$kb kB"

private fun cardsText(n: Int) = if (n == 1) "1 card" else "$n cards"

/** A deck's cover, fetched once per store visit; a coloured block with its initial until then. */
@Composable
private fun Cover(
    entry: CatalogEntry,
    covers: SnapshotStateMap<String, ImageBitmap?>,
    modifier: Modifier,
) {
    val baseUrl = LocalCatalogUrl.current
    LaunchedEffect(entry.id) {
        if (entry.id !in covers && entry.image != null) {
            covers[entry.id] = withContext(Dispatchers.Default) { DeckCatalog.fetchImage(entry, baseUrl)?.let { decodeImage(it) } }
        }
    }
    val tints = listOf(MnemoColors.sky, MnemoColors.lavender, MnemoColors.lime, MnemoColors.coral)
    val tint = tints[(entry.id.hashCode() and 0x7fffffff) % tints.size]
    Box(modifier.background(tint.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
        val bitmap = covers[entry.id]
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(entry.name.take(1), style = MaterialTheme.typography.headlineSmall, color = tint)
        }
    }
}

/** Get / Update / Installed / a spinner, as a pill. [wide] spells out "Installed". */
@Composable
private fun ActionPill(
    action: DeckAction,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = action == DeckAction.Get || action == DeckAction.Update
    Row(
        modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) MnemoColors.coral else MnemoColors.surface2)
            .clickable(enabled = active && enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        when (action) {
            DeckAction.Working ->
                CircularProgressIndicator(Modifier.size(16.dp), color = MnemoColors.coral, strokeWidth = 2.dp)
            DeckAction.Installed -> {
                Icon(MnemoIcons.Check, contentDescription = null, tint = MnemoColors.success, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Installed", style = MaterialTheme.typography.labelMedium, color = MnemoColors.success)
            }
            else ->
                Text(
                    if (action == DeckAction.Get) "Get" else "Update",
                    style = MaterialTheme.typography.labelLarge,
                    color = MnemoColors.onCoral,
                )
        }
    }
}

/** The big deck on top: the first one with a cover that you don't have yet. */
@Composable
private fun FeaturedDeck(
    entry: CatalogEntry,
    action: DeckAction,
    enabled: Boolean,
    covers: SnapshotStateMap<String, ImageBitmap?>,
    onOpen: () -> Unit,
    onAction: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MnemoColors.surface)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(entry, covers, Modifier.size(112.dp).clip(RoundedCornerShape(14.dp)))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Featured",
                style = MaterialTheme.typography.labelSmall,
                color = MnemoColors.onLime,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MnemoColors.lime)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                entry.name,
                style = MaterialTheme.typography.titleMedium,
                color = MnemoColors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                entry.description,
                style = MaterialTheme.typography.bodySmall,
                color = MnemoColors.text2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${cardsText(entry.notes)} · ${sizeText(entry.sizeKb)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MnemoColors.text3,
                    modifier = Modifier.weight(1f),
                )
                ActionPill(action, enabled, onAction)
            }
        }
    }
}

/** One deck on a shelf: cover, name, size and its button. Tapping the cover opens the details. */
@Composable
private fun DeckTile(
    entry: CatalogEntry,
    action: DeckAction,
    enabled: Boolean,
    covers: SnapshotStateMap<String, ImageBitmap?>,
    onOpen: () -> Unit,
    onAction: () -> Unit,
    width: Dp = TILE_WIDTH,
) {
    Column(
        Modifier
            .width(width)
            .clip(RoundedCornerShape(16.dp))
            .background(MnemoColors.surface)
            .clickable(role = Role.Button, onClick = onOpen),
    ) {
        Cover(entry, covers, Modifier.fillMaxWidth().aspectRatio(1f))
        Column(Modifier.padding(10.dp)) {
            Text(
                entry.name,
                style = MaterialTheme.typography.labelLarge,
                color = MnemoColors.text,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${cardsText(entry.notes)} · ${sizeText(entry.sizeKb)}",
                style = MaterialTheme.typography.labelSmall,
                color = MnemoColors.text3,
                maxLines = 1,
            )
            Spacer(Modifier.height(8.dp))
            ActionPill(action, enabled, onAction, Modifier.fillMaxWidth())
        }
    }
}

/** Placeholder shelves while the list loads. */
@Composable
private fun LoadingShelves() {
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(136.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MnemoColors.surface),
        )
        repeat(2) {
            Box(
                Modifier
                    .width(120.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MnemoColors.surface),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) {
                    Box(
                        Modifier
                            .width(TILE_WIDTH)
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MnemoColors.surface),
                    )
                }
            }
        }
    }
}

/** A deck's details: what it is, a sample card, what a new version brings, and the button. */
@Composable
private fun DeckDetails(
    entry: CatalogEntry,
    action: DeckAction,
    have: Int?,
    enabled: Boolean,
    covers: SnapshotStateMap<String, ImageBitmap?>,
    onAction: () -> Unit,
    onClose: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(max = maxHeight * 0.88f)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(MnemoColors.surface2)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .systemBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MnemoColors.outlineStrong),
            )
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cover(entry, covers, Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.name, style = MaterialTheme.typography.titleMedium, color = MnemoColors.text)
                        if (entry.category.isNotBlank()) {
                            Text(entry.category, style = MaterialTheme.typography.bodySmall, color = MnemoColors.text2)
                        }
                        Text(
                            "${cardsText(entry.notes)} · ${sizeText(entry.sizeKb)} · version ${entry.version}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MnemoColors.text3,
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(MnemoIcons.Close, contentDescription = "Close details", tint = MnemoColors.text2)
                    }
                }
                if (entry.description.isNotBlank()) {
                    Text(entry.description, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text2)
                }
                if (action == DeckAction.Update) {
                    Text(
                        buildString {
                            append("New in version ${entry.version}")
                            if (entry.changes.isNotBlank()) append(": ${entry.changes}") else append(" (you have ${have ?: "?"})")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MnemoColors.gradeEasy,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MnemoColors.gradeEasyBg)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
                entry.sample?.let { sample ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Sample card", style = MaterialTheme.typography.labelLarge, color = MnemoColors.text3)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MnemoColors.surface)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MarkdownText(sample.front)
                            HorizontalDivider(color = MnemoColors.outline)
                            MarkdownText(sample.back, color = MnemoColors.text2)
                        }
                    }
                }
            }
            val label =
                when (action) {
                    DeckAction.Get -> "Get deck"
                    DeckAction.Update -> "Update deck"
                    DeckAction.Installed -> "Installed"
                    DeckAction.Working -> "Downloading…"
                }
            MnemoButton(
                label,
                onClick = onAction,
                primary = action == DeckAction.Get || action == DeckAction.Update,
                enabled = enabled || action == DeckAction.Working,
                height = 52.dp,
                icon = if (action == DeckAction.Installed) MnemoIcons.Check else null,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
            )
        }
    }
}
