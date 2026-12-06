package app.mnemo.ui.review

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mnemo.LocalAppGraph
import app.mnemo.domain.model.Rating
import app.mnemo.domain.model.ReviewMode
import app.mnemo.platform.Speech
import app.mnemo.platform.isMobilePlatform
import app.mnemo.ui.components.CardInfoDialog
import app.mnemo.ui.components.FlagMenu
import app.mnemo.ui.components.IconActionButton
import app.mnemo.ui.components.Kbd
import app.mnemo.ui.components.MnemoIcons
import app.mnemo.ui.nav.LocalWindowSize
import app.mnemo.ui.nav.WindowSize
import app.mnemo.ui.theme.MnemoColors
import kotlinx.coroutines.delay

@Composable
fun ReviewScreen(
    deckId: Long?,
    weak: Boolean = false,
    layer: String? = null,
    custom: String? = null,
    studyMode: Long? = null,
    onExit: () -> Unit,
    onEdit: (noteId: Long) -> Unit,
    onSearch: () -> Unit = {},
) {
    val graph = LocalAppGraph.current
    val vm: ReviewViewModel =
        viewModel(key = "review-$deckId-$weak-$layer-$custom-$studyMode") {
            ReviewViewModel(graph, deckId, weak, layer, custom, studyMode)
        }
    var infoCard by remember { mutableStateOf<Long?>(null) }
    val state by vm.state.collectAsState()
    val compact = LocalWindowSize.current == WindowSize.Compact
    val focus = remember { FocusRequester() }

    // Engine starts with the screen, and leaving the screen silences it.
    DisposableEffect(Unit) {
        Speech.warmUp()
        onDispose { Speech.stop() }
    }
    LaunchedEffect(state.view?.card?.id) {
        // A new card (swipe/grade) cuts off the previous card's audio.
        Speech.stop()
        if (!state.typing) focus.requestFocus()
        // Dictation cards read their sentence aloud as soon as they appear.
        state.rendered?.listen?.let { if (Speech.available) Speech.speak(it, state.language) }
        // Speak mode is a mock interview: the question is asked out loud.
        if (state.mode == ReviewMode.Speak && state.rendered?.listen == null && Speech.available) {
            state.rendered?.question?.let { Speech.speak(spokenText(it), state.language) }
        }
    }
    LaunchedEffect(state.toast) {
        if (state.toast != null) {
            delay(2200)
            vm.dismissToast()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MnemoColors.background)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // Choice cards: 1–4 pick a choice before the answer shows.
                val choices = state.rendered?.choices.orEmpty()
                if (!state.revealed && choices.isNotEmpty() && !e.isCtrlPressed && !e.isMetaPressed) {
                    val i =
                        when (e.key) {
                            Key.One -> 0
                            Key.Two -> 1
                            Key.Three -> 2
                            Key.Four -> 3
                            else -> -1
                        }
                    if (i in choices.indices) {
                        vm.pick(choices[i])
                        return@onPreviewKeyEvent true
                    }
                }
                if (state.typing &&
                    choices.isEmpty() &&
                    !state.revealed &&
                    e.key != Key.Enter &&
                    e.key != Key.Escape
                ) {
                    return@onPreviewKeyEvent false
                }
                // Ctrl+1…7 flags the card, as in Anki.
                if (e.isCtrlPressed || e.isMetaPressed) {
                    val flag =
                        when (e.key) {
                            Key.One -> 1
                            Key.Two -> 2
                            Key.Three -> 3
                            Key.Four -> 4
                            Key.Five -> 5
                            Key.Six -> 6
                            Key.Seven -> 7
                            else -> 0
                        }
                    if (flag != 0) {
                        vm.flagCurrent(flag)
                        return@onPreviewKeyEvent true
                    }
                }
                // Stealth pages through the deck: no grades.
                if (state.stealth) {
                    when (e.key) {
                        Key.Spacebar, Key.Enter, Key.DirectionRight -> {
                            vm.next()
                            return@onPreviewKeyEvent true
                        }
                        Key.DirectionLeft, Key.Backspace -> {
                            vm.back()
                            return@onPreviewKeyEvent true
                        }
                        Key.G -> {
                            vm.showJump(true)
                            return@onPreviewKeyEvent true
                        }
                        Key.One, Key.Two, Key.Three, Key.Four, Key.U -> return@onPreviewKeyEvent true
                        else -> {}
                    }
                }
                when (e.key) {
                    Key.I -> {
                        state.view?.let { infoCard = it.card.id }
                        true
                    }
                    Key.Spacebar, Key.Enter -> {
                        if (!state.revealed) vm.reveal() else vm.grade(state.suggested ?: Rating.Good)
                        true
                    }
                    Key.One -> {
                        vm.grade(Rating.Again)
                        true
                    }
                    Key.Two -> {
                        vm.grade(Rating.Hard)
                        true
                    }
                    Key.Three -> {
                        vm.grade(Rating.Good)
                        true
                    }
                    Key.Four -> {
                        vm.grade(Rating.Easy)
                        true
                    }
                    Key.U -> {
                        vm.undo()
                        true
                    }
                    Key.S -> {
                        vm.suspendCurrent()
                        true
                    }
                    Key.B -> {
                        vm.buryCurrent()
                        true
                    }
                    Key.E -> {
                        state.view?.let { onEdit(it.card.noteId) }
                        true
                    }
                    Key.Escape -> {
                        onExit()
                        true
                    }
                    else -> false
                }
            },
    ) {
        Column(Modifier.fillMaxSize()) {
            // The finished screen has nothing for the bar to do: only a way out.
            if (state.finished && !state.loading) {
                Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 8.dp, bottom = 4.dp)) {
                    IconActionButton(MnemoIcons.Close, "Close", onClick = onExit, tint = MnemoColors.text, background = Color.Transparent)
                }
            } else {
                ReviewTopBar(
                    state = state,
                    onExit = onExit,
                    onMode = vm::setMode,
                    onSearch = onSearch,
                    onUndo = vm::undo,
                    onEdit = { state.view?.let { onEdit(it.card.noteId) } },
                    onSuspend = vm::suspendCurrent,
                    onBury = vm::buryCurrent,
                    onFlag = vm::flagCurrent,
                    onInfo = { state.view?.let { infoCard = it.card.id } },
                )
            }
            when {
                state.loading -> Box(Modifier.fillMaxSize())
                state.finished ->
                    FinishedView(
                        state,
                        onExit,
                        onUndo = if (state.stealth) vm::back else vm::undo,
                        onMissed = vm::reviewMissed,
                    )
                else ->
                    Box(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.fillMaxSize().padding(horizontal = if (compact) 16.dp else 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().weight(1f)) {
                                Spacer(Modifier.height(if (compact) 8.dp else 20.dp))
                                // The card takes all the room there is; the buttons stay at the bottom, under the thumb.
                                FocusCard(
                                    state = state,
                                    compact = compact,
                                    onReveal = vm::reveal,
                                    onSwipe = { if (state.stealth) vm.next() else vm.grade(it) },
                                    onTyped = vm::setTyped,
                                    onSpoken = vm::setSpoken,
                                    onSpokenMore = vm::addSpoken,
                                    onPick = vm::pick,
                                    modifier = Modifier.weight(1f),
                                )
                                // Type mode keeps a Check button (the card itself holds the text field);
                                // everywhere else a tap on the card shows the answer.
                                AnimatedVisibility(
                                    visible = !state.revealed && state.typing && state.rendered?.choices.isNullOrEmpty(),
                                    enter = fadeIn(tween(150)) + expandVertically(tween(190)),
                                    exit = fadeOut(tween(90)) + shrinkVertically(tween(150)),
                                ) {
                                    Column {
                                        Spacer(Modifier.height(14.dp))
                                        ShowAnswerButton("Check answer", onClick = vm::reveal)
                                    }
                                }
                                // The grade buttons rise in under the card once the answer shows.
                                AnimatedVisibility(
                                    visible = state.revealed,
                                    enter =
                                        fadeIn(tween(150, delayMillis = 20)) +
                                            expandVertically(spring(dampingRatio = 0.9f, stiffness = 900f), expandFrom = Alignment.Top),
                                    exit = fadeOut(tween(90)) + shrinkVertically(tween(160), shrinkTowards = Alignment.Top),
                                ) {
                                    Column {
                                        Spacer(Modifier.height(14.dp))
                                        if (state.stealth) {
                                            StealthBar(state, onBack = vm::back, onNext = vm::next, onJump = { vm.showJump(true) })
                                        } else {
                                            GradeBar(state = state, onGrade = vm::grade)
                                        }
                                        if (isMobilePlatform && !state.stealth) {
                                            Spacer(Modifier.height(10.dp))
                                            Text(
                                                "Or swipe: ← Again · ↓ Hard · → Good · ↑ Easy",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MnemoColors.text2,
                                                modifier = Modifier.align(Alignment.CenterHorizontally).then(rise(4)),
                                            )
                                        }
                                    }
                                }
                                if (!compact) {
                                    // Desktop has the room (and the keys): the actions stay in view with their shortcuts.
                                    Spacer(Modifier.height(12.dp))
                                    ActionsRow(state, compact, onUndo = vm::undo, onEdit = {
                                        state.view?.let { onEdit(it.card.noteId) }
                                    }, onSuspend = vm::suspendCurrent, onBury = vm::buryCurrent)
                                }
                                Spacer(Modifier.height(if (compact) 20.dp else 28.dp))
                            }
                        }
                        state.toast?.let { Toast(it, Modifier.align(Alignment.BottomCenter).padding(24.dp)) }
                    }
            }
        }
    }
    infoCard?.let { id -> CardInfoDialog(id, onDismiss = { infoCard = null }) }
    if (state.stealth && state.jumpOpen && !state.loading) {
        JumpSheet(state, onJump = vm::jumpTo, onDismiss = { vm.showJump(false) })
    }
}

@Composable
internal fun ReviewTopBar(
    state: ReviewUiState,
    onExit: () -> Unit,
    onMode: (ReviewMode) -> Unit,
    onSearch: () -> Unit,
    onUndo: () -> Unit,
    onEdit: () -> Unit,
    onSuspend: () -> Unit,
    onBury: () -> Unit,
    onFlag: (Int) -> Unit,
    onInfo: () -> Unit,
) {
    var modeMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var flagMenu by remember { mutableStateOf(false) }

    @Suppress("DEPRECATION")
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconActionButton(MnemoIcons.Close, "End session", onClick = onExit, tint = MnemoColors.text, background = Color.Transparent)
        Column(Modifier.weight(1f).padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                state.deckName.replace("::", " › "),
                style = MaterialTheme.typography.titleSmall,
                color = MnemoColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                // The bar gives way to the count on a narrow phone, never the other way round.
                Modifier
                    .widthIn(max = 180.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "${state.done} of ${state.total} cards done" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MnemoColors.surface3),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(state.progress)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MnemoColors.coral),
                    )
                }
                Spacer(Modifier.width(8.dp))
                // One line, always: "34/96" wrapped to "34/9 / 6" on a narrow phone.
                Text(
                    "${state.done}/${state.total}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MnemoColors.text2,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        // Stealth only shows cards: there is no way of answering to choose.
        if (!state.stealth) {
            Box {
                Row(
                    Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .border(1.dp, MnemoColors.outline, RoundedCornerShape(999.dp))
                        .clickable(role = Role.Button) { modeMenu = true }
                        .semantics { contentDescription = "How you answer: ${state.mode.label}" }
                        .padding(start = 12.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        state.mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MnemoColors.text2,
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        MnemoIcons.Chevron,
                        contentDescription = null,
                        tint = MnemoColors.text2,
                        modifier = Modifier.size(16.dp).rotate(90f),
                    )
                }
                DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                    ReviewMode.entries.forEach { m ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(m.label, color = MnemoColors.text, fontWeight = if (m == state.mode) FontWeight.Bold else null)
                                    Text(modeHint(m), style = MaterialTheme.typography.bodySmall, color = MnemoColors.text2)
                                }
                            },
                            trailingIcon =
                                if (m == state.mode) {
                                    { Icon(MnemoIcons.Check, contentDescription = "Selected", tint = MnemoColors.text) }
                                } else {
                                    null
                                },
                            onClick = {
                                modeMenu = false
                                onMode(m)
                            },
                        )
                    }
                }
            }
        }
        Box {
            IconActionButton(
                MnemoIcons.More,
                "Undo, edit, suspend or bury",
                onClick = { moreMenu = true },
                tint = MnemoColors.text2,
                background = Color.Transparent,
            )
            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                MoreItem("Undo last answer", MnemoIcons.Undo, enabled = state.canUndo) {
                    moreMenu = false
                    onUndo()
                }
                MoreItem("Edit card", MnemoIcons.Edit) {
                    moreMenu = false
                    onEdit()
                }
                MoreItem("Copy card", MnemoIcons.Copy) {
                    moreMenu = false
                    val r = state.rendered
                    val text =
                        if (state.revealed) {
                            "${plainCardText(r?.question)}\n\n${plainCardText(r?.answer)}"
                        } else {
                            plainCardText(r?.question)
                        }
                    clipboard.setText(AnnotatedString(text))
                }
                MoreItem("Flag card", MnemoIcons.Flag) {
                    moreMenu = false
                    flagMenu = true
                }
                MoreItem("Card info", MnemoIcons.Info) {
                    moreMenu = false
                    onInfo()
                }
                MoreItem("Bury until tomorrow", MnemoIcons.Clock) {
                    moreMenu = false
                    onBury()
                }
                MoreItem("Suspend card", MnemoIcons.Pause) {
                    moreMenu = false
                    onSuspend()
                }
                MoreItem("Search cards", MnemoIcons.Search) {
                    moreMenu = false
                    onSearch()
                }
            }
            FlagMenu(flagMenu, state.view?.card?.flag, onDismiss = { flagMenu = false }) {
                flagMenu = false
                onFlag(if (it == 0) state.view?.card?.flag ?: 0 else it)
            }
        }
    }
}

@Composable
internal fun MoreItem(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label, color = if (enabled) MnemoColors.text else MnemoColors.text3) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = MnemoColors.text2) },
        enabled = enabled,
        onClick = onClick,
    )
}

internal fun modeHint(mode: ReviewMode): String =
    when (mode) {
        ReviewMode.Classic -> "Show the answer, then grade yourself"
        ReviewMode.Type -> "Type the answer; Mnemo checks it"
        ReviewMode.Speak -> "Hear the question, answer out loud"
    }

/** The big light button under the card. */
@Composable
internal fun ShowAnswerButton(
    text: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MnemoColors.text)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MnemoColors.background)
        if (!isMobilePlatform) {
            Spacer(Modifier.width(10.dp))
            Kbd("Space")
        }
    }
}

@Composable
internal fun Toast(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(MnemoColors.surface3).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MnemoColors.text)
    }
}
