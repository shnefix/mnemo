package app.mnemo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mnemo.platform.ErrorLog
import app.mnemo.ui.theme.MnemoColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One "Undo" offer at a time, shown at the bottom of every screen for a few seconds. */
object UndoCenter {
    class Offer(
        val text: String,
        val undo: suspend () -> Unit,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _offer = MutableStateFlow<Offer?>(null)
    val offer: StateFlow<Offer?> = _offer.asStateFlow()

    /** Called after a big action, e.g. "Deleted “German”" with what brings it back. */
    fun offer(
        text: String,
        undo: suspend () -> Unit,
    ) {
        _offer.value = Offer(text, undo)
    }

    fun dismiss(o: Offer) {
        _offer.compareAndSet(o, null)
    }

    fun undo(o: Offer) {
        dismiss(o)
        scope.launch { runCatching { o.undo() }.onFailure { ErrorLog.record("Undo", it) } }
    }

    const val SHOW_MS = 8_000L
}

@Composable
fun UndoHost(modifier: Modifier = Modifier) {
    val o by UndoCenter.offer.collectAsState()
    val offer = o ?: return
    LaunchedEffect(offer) {
        delay(UndoCenter.SHOW_MS)
        UndoCenter.dismiss(offer)
    }
    Row(
        modifier
            .navigationBarsPadding()
            .padding(16.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MnemoColors.text)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            offer.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MnemoColors.background,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { UndoCenter.undo(offer) }) { Text("Undo", color = MnemoColors.coral) }
    }
}
