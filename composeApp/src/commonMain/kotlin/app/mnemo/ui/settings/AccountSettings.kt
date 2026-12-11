package app.mnemo.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.mnemo.platform.logged
import app.mnemo.ui.components.Eyebrow
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.theme.MnemoColors
import kotlinx.coroutines.launch

/** Google account: the same decks and progress on every phone signed in to it. */
@Composable
internal fun AccountSection(graph: app.mnemo.di.AppGraph) {
    if (!app.mnemo.platform.Cloud.supported) return
    val scope = rememberCoroutineScope()
    val status by app.mnemo.domain.sync.CloudSync.status
        .collectAsState()
    var email by remember {
        mutableStateOf(
            app.mnemo.platform.Cloud
                .userEmail(),
        )
    }
    var error by remember { mutableStateOf<String?>(null) }
    Text(
        if (email == null) {
            "Sign in with Google on each phone to keep the same decks and progress on all of them. " +
                "Syncs by itself when you open and leave the app."
        } else {
            "Signed in as $email. " +
                when (val st = status) {
                    is app.mnemo.domain.sync.CloudSync.Status.Syncing -> "Syncing…"
                    is app.mnemo.domain.sync.CloudSync.Status.Done ->
                        "Synced${if (st.changed > 0) " — ${st.changed} notes updated from your other phone" else ""}."
                    is app.mnemo.domain.sync.CloudSync.Status.Failed -> "Last sync failed: ${st.message}"
                    is app.mnemo.domain.sync.CloudSync.Status.Offline -> "No connection, will sync when you're back online."
                    else -> ""
                }
        },
        style = MaterialTheme.typography.bodySmall,
        color = MnemoColors.text2,
    )
    error?.let {
        Spacer(Modifier.height(4.dp))
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (email == null) {
            MnemoButton("Sign in with Google", onClick = {
                scope.launch {
                    error = null
                    app.mnemo.domain.sync.CloudSync
                        .signIn(graph)
                        .onSuccess { email = it }
                        .onFailure { error = "Sign-in failed: ${it.message}" }
                }
            })
        } else {
            MnemoButton(
                "Sync now",
                enabled = status !is app.mnemo.domain.sync.CloudSync.Status.Syncing,
                onClick = {
                    scope.launch {
                        app.mnemo.domain.sync.CloudSync
                            .sync(graph)
                    }
                },
            )
            MnemoButton("Sign out", onClick = {
                scope.launch {
                    app.mnemo.domain.sync.CloudSync
                        .signOut()
                    email = null
                }
            })
        }
    }
    if (email != null) CloudHistory(graph)
}

/** The daily cloud copies: a way back when a deletion has already synced to every phone. */
@Composable
internal fun CloudHistory(graph: app.mnemo.di.AppGraph) {
    val scope = rememberCoroutineScope()
    var days by remember { mutableStateOf<List<String>?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        days =
            runCatching {
                app.mnemo.domain.sync.CloudSync
                    .history()
            }.logged("List cloud copies").getOrDefault(emptyList())
    }
    Spacer(Modifier.height(16.dp))
    Eyebrow("Cloud copies")
    Spacer(Modifier.height(6.dp))
    Text(
        "One copy a day, the last ${app.mnemo.domain.sync.CloudSync.HISTORY_KEEP} kept. Restoring brings back what that day had " +
            "and this phone has lost; nothing here is duplicated or undone." + (note?.let { " $it" } ?: ""),
        style = MaterialTheme.typography.bodySmall,
        color = MnemoColors.text2,
    )
    Spacer(Modifier.height(8.dp))
    when (val d = days) {
        null -> Text("Loading…", style = MaterialTheme.typography.bodySmall, color = MnemoColors.text3)
        emptyList<String>() ->
            Text(
                "No cloud copy yet; the first is made at the next sync.",
                style = MaterialTheme.typography.bodySmall,
                color = MnemoColors.text3,
            )
        else ->
            d.forEach { day ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "${day.substring(6, 8)}.${day.substring(4, 6)}.${day.substring(0, 4)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MnemoColors.text,
                        modifier = Modifier.weight(1f),
                    )
                    MnemoButton("Restore", height = 36.dp, enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            note =
                                runCatching {
                                    app.mnemo.domain.sync.CloudSync
                                        .restoreFromHistory(graph, day)
                                }.logged("Restore cloud copy").fold({ "Restored $it notes." }, { "Restore failed: ${it.message}" })
                            busy = false
                        }
                    })
                }
            }
    }
}
