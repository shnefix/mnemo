package app.mnemo.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.components.MnemoTextField
import app.mnemo.ui.theme.MnemoColors
import kotlinx.coroutines.launch

@Composable
internal fun UpdatesSection() {
    if (!app.mnemo.platform.Updater.supported) return
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    Text(
        "Version ${app.mnemo.platform.Updater.currentVersionName()}. New versions are checked for each time the app opens." +
            (note?.let { " $it" } ?: ""),
        style = MaterialTheme.typography.bodySmall,
        color = MnemoColors.text2,
    )
    Spacer(Modifier.height(8.dp))
    MnemoButton("Check for updates", onClick = {
        scope.launch {
            note = "Checking…"
            val u =
                app.mnemo.platform.Updater
                    .check()
            note =
                if (u == null) {
                    "You have the latest version."
                } else {
                    app.mnemo.ui.update.UpdateCenter
                        .show(u, manual = true)
                    null
                }
        }
    })
}

/** Settings › AI: the user's own API key (Anthropic or Google Gemini), used for AI cards and Photo to cards. */
@Composable
internal fun AiKeySection(onChanged: () -> Unit) {
    var entered by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(app.mnemo.platform.Ai.apiKey) }
    Hint(
        "AI cards (answering your questions) and Photo to cards use your own API key: a Google Gemini key " +
            "(aistudio.google.com › API keys, starts with AIza) or an Anthropic key (console.anthropic.com, starts with sk-ant). " +
            "It stays on this device; everything else in Mnemo works offline without it.",
    )
    saved?.let { k ->
        Text(
            "Saved key (${app.mnemo.platform.AiProvider.of(k).label}): ${k.take(6)}…${k.takeLast(4)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MnemoColors.text,
        )
        Spacer(Modifier.height(8.dp))
    }
    MnemoTextField(
        value = entered,
        onValueChange = { entered = it },
        placeholder = if (saved == null) "AIza… or sk-ant-…" else "Paste a new key to replace it",
        singleLine = true,
    )
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MnemoButton("Save key", primary = true, enabled = entered.isNotBlank(), onClick = {
            app.mnemo.platform.Ai
                .saveKey(entered)
            saved = app.mnemo.platform.Ai.apiKey
            entered = ""
            onChanged()
        })
        if (saved != null) {
            MnemoButton("Remove key", danger = true, onClick = {
                app.mnemo.platform.Ai
                    .saveKey("")
                saved = null
                onChanged()
            })
        }
    }
}
