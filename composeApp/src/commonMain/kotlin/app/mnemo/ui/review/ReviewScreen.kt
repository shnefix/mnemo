package app.mnemo.ui.review

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mnemo.LocalAppGraph
import app.mnemo.domain.cards.RenderedCard
import app.mnemo.domain.language.ArabicGloss
import app.mnemo.domain.model.CardState
import app.mnemo.domain.model.NoteKind
import app.mnemo.domain.model.Rating
import app.mnemo.domain.model.ReviewMode
import app.mnemo.domain.review.AnswerMatcher
import app.mnemo.platform.Speech
import app.mnemo.platform.SpeechInput
import app.mnemo.platform.isMobilePlatform
import app.mnemo.platform.rememberSpeechInput
import app.mnemo.ui.components.CardInfoDialog
import app.mnemo.ui.components.FlagMark
import app.mnemo.ui.components.FlagMenu
import app.mnemo.ui.components.IconActionButton
import app.mnemo.ui.components.Kbd
import app.mnemo.ui.components.Layers
import app.mnemo.ui.components.MarkdownText
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.components.MnemoIcons
import app.mnemo.ui.components.MnemoTextField
import app.mnemo.ui.components.OcclusionImage
import app.mnemo.ui.nav.LocalWindowSize
import app.mnemo.ui.nav.WindowSize
import app.mnemo.ui.theme.MnemoColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
private fun ReviewTopBar(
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
private fun MoreItem(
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

private fun modeHint(mode: ReviewMode): String =
    when (mode) {
        ReviewMode.Classic -> "Show the answer, then grade yourself"
        ReviewMode.Type -> "Type the answer; Mnemo checks it"
        ReviewMode.Speak -> "Hear the question, answer out loud"
    }

/** The big light button under the card. */
@Composable
private fun ShowAnswerButton(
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

/**
 * The one card, filling the screen. Before the reveal the question sits big in the middle;
 * after it, the question shrinks to a reminder and the answer gets the room.
 * Once revealed, swipe right for Good, left for Again, up for Easy and down for Hard.
 */
@Composable
private fun FocusCard(
    state: ReviewUiState,
    compact: Boolean,
    onReveal: () -> Unit,
    onSwipe: (Rating) -> Unit,
    onTyped: (String) -> Unit,
    onSpoken: (String) -> Unit,
    onSpokenMore: (String) -> Unit,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val view = state.view ?: return
    val tapToReveal = !state.revealed && !state.typing
    val pad = if (compact) 22.dp else 32.dp

    // The next card waits underneath. While you drag, it grows into place and lights up in the
    // colour of the grade you'd give, stronger the further you go.
    val dx = offsetX.value
    val dy = offsetY.value
    val pull = (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) / SWIPE_PX).coerceIn(0f, 1f)
    // Stealth: a swipe is just "next", so the grade names stay hidden.
    val heading = if (state.stealth) null else swipeDirection(dx, dy)
    val (headFg, headBg) = heading?.let { gradeColors(it) } ?: (MnemoColors.text2 to MnemoColors.surface2)
    Box(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    val s = 0.94f + 0.06f * pull
                    scaleX = s
                    scaleY = s
                    translationY = (1f - pull) * (size.height * 0.03f + 10.dp.toPx())
                }.clip(RoundedCornerShape(32.dp))
                .background(
                    androidx.compose.ui.graphics
                        .lerp(MnemoColors.surface2, headBg, pull),
                ).border(2.dp, headFg.copy(alpha = pull), RoundedCornerShape(32.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (heading != null) {
                Text(
                    heading.label,
                    style = MaterialTheme.typography.displaySmall,
                    color = headFg.copy(alpha = pull),
                    modifier =
                        Modifier
                            .align(
                                when (heading) {
                                    Rating.Again -> Alignment.CenterEnd
                                    Rating.Good -> Alignment.CenterStart
                                    Rating.Easy -> Alignment.BottomCenter
                                    Rating.Hard -> Alignment.TopCenter
                                },
                            ).padding(28.dp),
                )
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = dx
                    translationY = dy
                    rotationZ = (dx / 36f).coerceIn(-10f, 10f)
                }.pointerInput(view.card.id, state.revealed) {
                    if (!state.revealed) return@pointerInput
                    var lastHint: Rating? = null
                    detectDragGestures(
                        onDragEnd = {
                            val picked = swipeRating(offsetX.value, offsetY.value)
                            lastHint = null
                            scope.launch {
                                if (picked == null) {
                                    launch { offsetX.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 500f)) }
                                    offsetY.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 500f))
                                    return@launch
                                }
                                haptic.performHapticFeedback(
                                    if (picked == Rating.Again) {
                                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                                    } else {
                                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
                                    },
                                )
                                val (tx, ty) =
                                    when (picked) {
                                        Rating.Good -> 900f to 0f
                                        Rating.Again -> -900f to 0f
                                        Rating.Easy -> 0f to -1600f
                                        Rating.Hard -> 0f to 1600f
                                    }
                                launch { offsetX.animateTo(tx, tween(220, easing = FastOutSlowInEasing)) }
                                offsetY.animateTo(ty, tween(220, easing = FastOutSlowInEasing))
                                onSwipe(picked)
                                offsetX.snapTo(0f)
                                offsetY.snapTo(0f)
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                launch { offsetX.animateTo(0f) }
                                offsetY.animateTo(0f)
                            }
                        },
                        onDrag = { change, drag ->
                            change.consume()
                            scope.launch {
                                offsetX.snapTo(offsetX.value + drag.x)
                                offsetY.snapTo(offsetY.value + drag.y)
                            }
                            // A light tick each time the swipe crosses into a grade.
                            val hint = swipeRating(offsetX.value, offsetY.value)
                            if (hint != null && hint != lastHint) {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            }
                            lastHint = hint
                        },
                    )
                }.clip(RoundedCornerShape(32.dp))
                .background(MnemoColors.surface)
                .clickable(enabled = tapToReveal, role = Role.Button, onClick = onReveal),
        ) {
            // The card's kind stays put while its two sides change underneath.
            Box(Modifier.padding(start = pad, end = pad, top = if (compact) 20.dp else 28.dp)) {
                CardMeta(state)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val viewport = maxHeight
                AnimatedContent(
                    targetState = state,
                    contentKey = { it.view?.card?.id to it.revealed },
                    transitionSpec = {
                        val sameCard = initialState.view?.card?.id == targetState.view?.card?.id
                        if (sameCard) {
                            // Showing the answer: the question lifts away and the answer settles in.
                            (fadeIn(tween(150, delayMillis = 30)) + scaleIn(tween(240, easing = FastOutSlowInEasing), initialScale = 0.97f))
                                .togetherWith(fadeOut(tween(90)) + slideOutVertically(tween(140)) { -it / 14 })
                        } else {
                            // The next card.
                            (
                                fadeIn(tween(170, delayMillis = 30)) +
                                    scaleIn(tween(220, delayMillis = 30, easing = FastOutSlowInEasing), initialScale = 0.95f)
                            ).togetherWith(fadeOut(tween(80)))
                        }.using(SizeTransform(clip = false))
                    },
                    label = "card face",
                ) { s ->
                    CardFace(s, compact, viewport, onReveal, onTyped, onSpoken, onSpokenMore, onPick)
                }
            }
        }
    }
}

/** One side of the card: the question (centred) or the answer (with the question as a reminder). */
@Composable
private fun CardFace(
    state: ReviewUiState,
    compact: Boolean,
    viewport: Dp,
    onReveal: () -> Unit,
    onTyped: (String) -> Unit,
    onSpoken: (String) -> Unit,
    onSpokenMore: (String) -> Unit,
    onPick: (String) -> Unit,
) {
    val view = state.view ?: return
    val rendered = state.rendered
    val tapToReveal = !state.revealed && !state.typing
    val pad = if (compact) 22.dp else 32.dp
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxWidth()
            // Only a long side scrolls; otherwise up and down swipes grade the card (Easy / Hard).
            .verticalScroll(scroll, enabled = scroll.maxValue > 0)
            .heightIn(min = viewport)
            .padding(start = pad, end = pad, top = 4.dp, bottom = if (compact) 20.dp else 28.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        if (!state.revealed) {
            // Something at the top, so SpaceBetween centres the question between it and the hint.
            Spacer(Modifier.height(1.dp))
            // The question, centred; short ones big and in the display face.
            val question = rendered?.question.orEmpty().replace("[...]", "\\_\\_\\_\\_\\_\\_")
            val short = plainCardText(question).length <= 140
            Column(
                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val big =
                    MaterialTheme.typography.headlineLarge.copy(
                        fontSize = if (compact) 28.sp else 32.sp,
                        lineHeight = if (compact) 35.sp else 40.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp,
                        textAlign = TextAlign.Center,
                    )
                val simple = if (short) remember(question) { inlineMarkdown(question) } else null
                val occlusion = rendered?.occlusion
                when {
                    occlusion != null -> {
                        if (question.isNotBlank()) {
                            CardText(question, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp, lineHeight = 28.sp))
                            Spacer(Modifier.height(14.dp))
                        }
                        OcclusionImage(occlusion, revealed = false)
                    }
                    // Plain text with bold / italics: drawn here so every line is centred.
                    simple != null -> Text(simple, style = big, color = MnemoColors.text, modifier = Modifier.fillMaxWidth())
                    short -> CardText(question, style = big)
                    else -> CardText(question, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp, lineHeight = 28.sp))
                }
                if (rendered?.listen != null) ListenButton(state, rendered.listen)
                val choices = rendered?.choices.orEmpty()
                if (choices.isNotEmpty()) {
                    Spacer(Modifier.height(24.dp))
                    ChoiceButtons(choices, picked = null, right = null, onPick = onPick)
                } else if (state.typing) {
                    Spacer(Modifier.height(22.dp))
                    MnemoTextField(
                        value = state.typed,
                        onValueChange = onTyped,
                        placeholder = "Type your answer, then Enter",
                        singleLine = true,
                        onSubmit = onReveal,
                    )
                }
                if (state.mode == ReviewMode.Speak && !state.typing) {
                    Spacer(Modifier.height(22.dp))
                    SpokenAnswer(state, onSpoken, onSpokenMore, onReveal)
                }
            }
            Text(
                when {
                    !tapToReveal -> ""
                    isMobilePlatform -> "Tap the card to see the answer"
                    else -> "Click the card or press Space to see the answer"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MnemoColors.text2,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        } else {
            // The answer at the top, the tags pinned to the bottom of the card.
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(16.dp))
                // The question again, small: a reminder of what was asked. A cloze answer already
                // is the whole sentence, so it doesn't need one.
                if (rendered?.occlusion != null) {
                    if (rendered.question.isNotBlank()) {
                        CardText(
                            rendered.question,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 23.sp),
                            color = MnemoColors.text2,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    Box(rise(0)) { OcclusionImage(rendered.occlusion, revealed = true) }
                    Spacer(Modifier.height(16.dp))
                } else if (view.noteKind != NoteKind.Cloze && rendered?.answerHasQuestion != true) {
                    CardText(
                        rendered?.question.orEmpty().replace("[...]", "\\_\\_\\_\\_"),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 23.sp),
                        color = MnemoColors.text2,
                        modifier = rise(0),
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .then(rise(0))
                            .background(MnemoColors.outline),
                    )
                    Spacer(Modifier.height(18.dp))
                } else {
                    Spacer(Modifier.height(6.dp))
                }
                if (state.typing) {
                    Box(rise(1)) { TypedFeedback(state) }
                    Spacer(Modifier.height(16.dp))
                }
                if (state.mode == ReviewMode.Speak && !state.typing) {
                    SpokenAnswer(state, onSpoken, onSpokenMore, onReveal)
                    if (state.spoken.isNotBlank()) Spacer(Modifier.height(16.dp))
                }
                if (state.picked != null && rendered != null && rendered.choices.isNotEmpty() && !state.typing) {
                    Box(rise(1)) { ChoiceButtons(rendered.choices, picked = state.picked, right = rendered.rightChoice, onPick = {}) }
                    Spacer(Modifier.height(16.dp))
                }
                val arabic =
                    remember(view.card.id, state.language) {
                        if (state.language == null ||
                            state.language.startsWith("en")
                        ) {
                            ArabicGloss.find(glossTerms(rendered))
                        } else {
                            emptyList()
                        }
                    }
                if (rendered?.answer.isNullOrBlank() || plainCardText(rendered?.answer.orEmpty()).trim('.', '…', ' ').isEmpty()) {
                    // An empty back would look like it is still loading.
                    Text(
                        "This card has no answer yet. Use ⋮ › Edit card to add one.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MnemoColors.text2,
                        modifier = rise(1),
                    )
                } else {
                    AnswerText(rendered?.answer.orEmpty(), compact, state.language, arabic)
                }
                if (rendered?.listen != null) Column(rise(3)) { ListenButton(state, rendered.listen) }
            }
            if (view.tags.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text(
                    view.tags.joinToString("  ") { "#$it" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MnemoColors.text2,
                    modifier = rise(3),
                )
            }
        }
    }
}

/**
 * Fades a piece in while it rises a little, [index] steps after the others, so the answer
 * arrives top to bottom instead of all at once.
 */
@Composable
private fun rise(index: Int): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(260, delayMillis = 40 + index * 40, easing = FastOutSlowInEasing)) }
    val dy = with(LocalDensity.current) { 14.dp.toPx() }
    return Modifier.graphicsLayer {
        alpha = p.value
        translationY = (1f - p.value) * dy
    }
}

/** "● Review  ·  recall 82%" along the top of the card, in the layer colours. */
@Composable
private fun CardMeta(state: ReviewUiState) {
    val card = state.view?.card ?: return
    val leech = card.lapses >= state.leechThreshold
    val (label, dot) =
        when {
            leech -> "Leech" to MnemoColors.danger
            else ->
                when (card.state) {
                    CardState.New -> "New"
                    CardState.Learning -> "Learning"
                    CardState.Relearning -> "Relearning"
                    CardState.Review -> "Review"
                } to Layers.dot(card.state)
        }
    if (state.stealth) {
        // Stealth is about the content: only the kind of card, no learning state or recall.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(state.view.noteKind.displayName, style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2)
            if (card.flag != 0) {
                Spacer(Modifier.width(8.dp))
                FlagMark(card.flag)
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2)
        if (card.flag != 0) {
            Spacer(Modifier.width(8.dp))
            FlagMark(card.flag)
        }
        val kind = state.view.noteKind.displayName
        if (kind.isNotBlank()) {
            Text("  ·  $kind", style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2)
        }
        Spacer(Modifier.weight(1f))
        if (card.state != CardState.New) {
            Text(
                "recall ${(state.retrievability * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = MnemoColors.text2,
            )
        }
    }
}

/**
 * The answer: a short first line (a word, a name, a number) is shown big in the accent colour,
 * the rest as normal reading text underneath.
 */
@Composable
private fun AnswerText(
    answer: String,
    compact: Boolean,
    language: String?,
    arabic: List<Pair<String, String>>,
) {
    val trimmed = answer.trim()
    val firstLine = trimmed.substringBefore('\n').trim()
    val rest = trimmed.substringAfter('\n', "").trim()
    val headline =
        firstLine.isNotEmpty() &&
            plainCardText(firstLine).length <= 32 &&
            !firstLine.startsWith("#") &&
            !firstLine.startsWith("```") &&
            !firstLine.startsWith("|") &&
            !firstLine.startsWith("- ") &&
            "![" !in firstLine &&
            "[sound:" !in firstLine
    val body = MaterialTheme.typography.bodyLarge.copy(fontSize = if (compact) 18.sp else 19.sp, lineHeight = if (compact) 27.sp else 29.sp)
    if (headline) {
        CardText(
            firstLine,
            modifier = rise(1),
            style =
                MaterialTheme.typography.displaySmall.copy(
                    fontSize = if (compact) 40.sp else 46.sp,
                    lineHeight = if (compact) 44.sp else 50.sp,
                ),
            color = if (MnemoColors.isDark) MnemoColors.lime else MnemoColors.text,
        )
        // Listen reads only this big (green) line, and Arabic explains the card's hard word.
        AnswerTools(spokenText(firstLine).takeIf { Speech.available && it.isNotBlank() }, language, arabic, Modifier.then(rise(1)))
        if (rest.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            CardText(rest, style = body, modifier = rise(2))
        }
    } else {
        if (arabic.isNotEmpty()) {
            AnswerTools(null, language, arabic, Modifier.then(rise(1)))
            Spacer(Modifier.height(10.dp))
        }
        CardText(trimmed, style = body, modifier = rise(1))
    }
}

/**
 * Small buttons under the answer's big line: Listen (that line only, in the deck's voice) and
 * Arabic, which opens the Arabic for the card's hard English words.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnswerTools(
    listen: String?,
    language: String?,
    arabic: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
) {
    if (listen == null && arabic.isEmpty()) return
    var showArabic by remember(arabic) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (listen != null) {
                MnemoButton("Listen", icon = MnemoIcons.Speaker, height = 36.dp, onClick = { Speech.speak(listen, language) })
            }
            if (arabic.isNotEmpty()) {
                MnemoButton(
                    if (showArabic) "Hide Arabic" else "عربي",
                    height = 36.dp,
                    primary = showArabic,
                    onClick = { showArabic = !showArabic },
                )
            }
        }
        AnimatedVisibility(
            visible = showArabic,
            enter = fadeIn(tween(150)) + expandVertically(tween(180)),
            exit =
                fadeOut(tween(90)) + shrinkVertically(tween(140)),
        ) {
            Column(
                Modifier
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MnemoColors.surface2)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                arabic.forEach { (en, ar) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(en, style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            ar,
                            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Rtl),
                            color = MnemoColors.text,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.4f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The choices taken out of the question, as buttons. Once one is picked they show the result:
 * the right one green, a wrong pick red.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceButtons(
    choices: List<String>,
    picked: String?,
    right: String?,
    onPick: (String) -> Unit,
) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        choices.forEach { c ->
            val isRight = right != null && c.equals(right, ignoreCase = true)
            val isPicked = picked != null && c.equals(picked, ignoreCase = true)
            val (bg, fg, edge) =
                when {
                    picked == null -> Triple(MnemoColors.surface2, MnemoColors.text, MnemoColors.outline)
                    isRight -> Triple(MnemoColors.success.copy(alpha = 0.18f), MnemoColors.success, MnemoColors.success)
                    isPicked && right != null -> Triple(MnemoColors.danger.copy(alpha = 0.16f), MnemoColors.danger, MnemoColors.danger)
                    isPicked -> Triple(MnemoColors.surface2, MnemoColors.text, MnemoColors.text2)
                    else -> Triple(MnemoColors.surface2, MnemoColors.text3, MnemoColors.outline)
                }
            Box(
                Modifier
                    .heightIn(min = 52.dp)
                    .widthIn(min = 92.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(bg)
                    .border(if (picked != null && (isRight || isPicked)) 2.dp else 1.dp, edge, RoundedCornerShape(16.dp))
                    .clickable(enabled = picked == null, role = Role.Button) { onPick(c) }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(c, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = fg)
            }
        }
    }
}

/**
 * What to look up in the Arabic list: the bold word the question asks about, the choices and the
 * bold answer of a choice card, and a cloze's hidden word. Picture cards ("**watch**" on the
 * back) are left out on purpose: their bold word is a thing, not a hard word.
 */
private fun glossTerms(rendered: RenderedCard?): List<String> {
    if (rendered == null) return emptyList()
    val bold = Regex("""\*\*(.+?)\*\*""")
    val terms = mutableListOf<String>()
    // A choice card's own words first ("say", "tell"), then what the question and answer stress.
    terms += rendered.choices
    terms += bold.findAll(rendered.question).map { it.groupValues[1] }
    if (rendered.choices.isNotEmpty()) terms += bold.findAll(rendered.answer).map { it.groupValues[1] }
    if (rendered.expected != null && rendered.listen == null) terms += rendered.expected
    return terms
}

/**
 * Card Markdown in a given text style: the renderer reads its sizes from the theme, so the
 * theme's body styles are swapped for [style] around it.
 */
@Composable
private fun CardText(
    text: String,
    style: TextStyle,
    color: Color = MnemoColors.text,
    modifier: Modifier = Modifier,
) {
    val t = MaterialTheme.typography
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        typography = t.copy(bodyLarge = style, bodyMedium = style, bodySmall = style.copy(fontSize = style.fontSize * 0.85f)),
    ) {
        MarkdownText(text, color = color, modifier = modifier.fillMaxWidth())
    }
}

@Composable
private fun ListenButton(
    state: ReviewUiState,
    listen: String?,
) {
    val rendered = state.rendered
    if ((state.language != null || listen != null) && Speech.available) {
        Spacer(Modifier.height(14.dp))
        MnemoButton(
            if (listen != null) "Listen again" else "Listen",
            icon = MnemoIcons.Speaker,
            height = 40.dp,
            onClick = {
                Speech.speak(
                    listen ?: spokenText(if (state.revealed) rendered?.answer else rendered?.question),
                    state.language,
                )
            },
        )
    } else if (listen != null && !state.revealed) {
        // No voice on this device: show the sentence, so the card still works as a typing drill.
        Spacer(Modifier.height(12.dp))
        Text("No voice available — read it: $listen", style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text2)
    }
}

/**
 * Speak mode: answer out loud like in an interview, then compare with the model answer.
 * Each recording adds to the answer; without a recognizer (desktop) it is a text box.
 */
@Composable
private fun SpokenAnswer(
    state: ReviewUiState,
    onSpoken: (String) -> Unit,
    onSpokenMore: (String) -> Unit,
    onReveal: () -> Unit,
) {
    var failed by remember(state.view?.card?.id) { mutableStateOf(false) }
    val listen =
        rememberSpeechInput(state.language) { text ->
            failed = text == null
            if (text != null) onSpokenMore(text)
        }
    if (state.revealed) {
        if (state.spoken.isNotBlank()) {
            Text("Your answer", style = MaterialTheme.typography.labelMedium, color = MnemoColors.text3)
            Spacer(Modifier.height(4.dp))
            Text(state.spoken, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text2)
        }
        return
    }
    if (SpeechInput.available) {
        if (state.spoken.isNotBlank()) {
            Text("You said", style = MaterialTheme.typography.labelMedium, color = MnemoColors.text3)
            Spacer(Modifier.height(4.dp))
            Text(state.spoken, style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text)
            Spacer(Modifier.height(12.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MnemoButton(
                if (state.spoken.isBlank()) "Answer out loud" else "Add more",
                icon = MnemoIcons.Mic,
                primary = state.spoken.isBlank(),
                onClick = {
                    Speech.stop()
                    listen()
                },
            )
            if (state.spoken.isNotBlank()) MnemoButton("Show answer", primary = true, onClick = onReveal)
        }
        if (failed) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Didn't catch that. Try again, or just answer in your head and show the answer.",
                style = MaterialTheme.typography.bodySmall,
                color = MnemoColors.text3,
            )
        }
    } else {
        MnemoTextField(
            value = state.spoken,
            onValueChange = onSpoken,
            placeholder = "Say your answer out loud, or jot down the key points",
            minLines = 3,
        )
    }
}

/** Verdict banner for Type mode: correct / close / wrong, with a character diff against the expected answer. */
@Composable
private fun TypedFeedback(state: ReviewUiState) {
    val verdict = state.verdict ?: return
    val (title, fg, bg) =
        when (verdict) {
            AnswerMatcher.Verdict.Correct -> Triple("Correct", MnemoColors.gradeGood, MnemoColors.gradeGoodBg)
            AnswerMatcher.Verdict.Close -> Triple("Close", MnemoColors.gradeHard, MnemoColors.gradeHardBg)
            AnswerMatcher.Verdict.Wrong -> Triple("Not quite", MnemoColors.gradeAgain, MnemoColors.gradeAgainBg)
        }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            if (verdict == AnswerMatcher.Verdict.Wrong) MnemoIcons.Close else MnemoIcons.Check,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(18.dp).padding(top = 1.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge, color = fg)
            val diff = state.comparison?.diff.orEmpty()
            if (verdict == AnswerMatcher.Verdict.Correct || diff.isEmpty()) {
                Text(
                    "You typed: ${state.typed.ifBlank { "—" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MnemoColors.text2,
                )
            } else {
                Spacer(Modifier.height(4.dp))
                Text(diffText(diff), style = MaterialTheme.typography.bodyLarge, color = MnemoColors.text)
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        if (diff.any { it.kind == AnswerMatcher.Kind.Missing }) append("underlined: missing")
                        if (diff.any { it.kind == AnswerMatcher.Kind.Extra }) {
                            if (isNotEmpty()) append(" · ")
                            append("struck out: extra")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MnemoColors.text3,
                )
            }
        }
    }
}

/** Expected spelling in plain text; missing letters underlined in the Again colour, extra ones struck out. */
@Composable
private fun diffText(diff: List<AnswerMatcher.Segment>): AnnotatedString =
    buildAnnotatedString {
        diff.forEach { seg ->
            when (seg.kind) {
                AnswerMatcher.Kind.Same -> append(seg.text)
                AnswerMatcher.Kind.Missing ->
                    withStyle(
                        SpanStyle(
                            color = MnemoColors.gradeAgain,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = TextDecoration.Underline,
                        ),
                    ) { append(seg.text) }
                AnswerMatcher.Kind.Extra ->
                    withStyle(SpanStyle(color = MnemoColors.text3, textDecoration = TextDecoration.LineThrough)) { append(seg.text) }
            }
        }
    }

/** Stealth's buttons in place of the grades: page back and forth, or jump anywhere. */
@Composable
private fun StealthBar(
    state: ReviewUiState,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onJump: () -> Unit,
) {
    val number = (state.done + 1).coerceAtMost(state.total)
    val chapter = state.chapters.lastOrNull { it.start <= state.done }
    Text(
        "Card $number of ${state.total}" + (chapter?.let { " · ${it.name}" } ?: ""),
        style = MaterialTheme.typography.labelMedium,
        color = MnemoColors.text2,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    val h = if (isMobilePlatform) 60.dp else 56.dp
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MnemoButton(
            "Back",
            onClick = onBack,
            enabled = state.canUndo,
            height = h,
            kbd = if (isMobilePlatform) null else "←",
            modifier = Modifier.weight(1f),
        )
        MnemoButton(
            if (state.chapters.size > 1) "Chapters" else "Go to",
            onClick = onJump,
            height = h,
            kbd = if (isMobilePlatform) null else "G",
            modifier = Modifier.weight(1.2f),
        )
        MnemoButton(
            "Next",
            onClick = onNext,
            primary = true,
            height = h,
            kbd = if (isMobilePlatform) null else "→",
            modifier = Modifier.weight(1.4f),
        )
    }
}

/** Stealth: type a card number, or pick the chapter (sub-deck) to start reading from. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun JumpSheet(
    state: ReviewUiState,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var number by remember { mutableStateOf("") }
    val target = number.toIntOrNull()?.takeIf { it in 1..state.total }
    val current = state.chapters.lastOrNull { it.start <= state.done }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MnemoColors.surface2,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text("Go to", style = MaterialTheme.typography.headlineSmall, color = MnemoColors.text)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                MnemoTextField(
                    value = number,
                    onValueChange = { t -> number = t.filter { it.isDigit() }.take(6) },
                    label = "Card number (1–${state.total})",
                    placeholder = "${(state.done + 1).coerceAtMost(state.total)}",
                    singleLine = true,
                    onSubmit = { target?.let { onJump(it - 1) } },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                MnemoButton("Go", onClick = { target?.let { onJump(it - 1) } }, primary = true, enabled = target != null, height = 48.dp)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MnemoButton("First card", onClick = { onJump(0) }, height = 40.dp, modifier = Modifier.weight(1f))
                MnemoButton("Last card", onClick = { onJump(state.total - 1) }, height = 40.dp, modifier = Modifier.weight(1f))
            }
            if (state.chapters.size > 1) {
                Spacer(Modifier.height(16.dp))
                Text("Chapters", style = MaterialTheme.typography.labelLarge, color = MnemoColors.text2)
                Spacer(Modifier.height(4.dp))
                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(state.chapters.size) { i ->
                        val c = state.chapters[i]
                        val here = c == current
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (here) MnemoColors.surface3 else Color.Transparent)
                                .clickable(role = Role.Button) { onJump(c.start) }
                                .padding(start = 10.dp + 14.dp * c.depth.coerceAtMost(4), end = 10.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                c.name.substringAfterLast(" › "),
                                style = MaterialTheme.typography.titleSmall,
                                color = MnemoColors.text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (c.count == 1) "card ${c.start + 1}" else "cards ${c.start + 1}–${c.start + c.count}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MnemoColors.text2,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeBar(
    state: ReviewUiState,
    onGrade: (Rating) -> Unit,
) {
    Column {
        if (state.suggested != null) {
            Text(
                "Suggested: ${state.suggested.label}" + if (isMobilePlatform) "" else " · Enter accepts, 1–4 overrides",
                style = MaterialTheme.typography.labelMedium,
                color = MnemoColors.text2,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Rating.entries.forEach { r ->
                // All four look alike, so none nudges you; the suggested one (Type mode) gets a ring.
                val (fg, bg) = gradeColors(r)
                val suggested = state.suggested == r
                val ring = fg
                Column(
                    Modifier
                        .weight(1f)
                        .then(rise(r.ordinal))
                        .height(if (isMobilePlatform) 68.dp else 80.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(bg)
                        // The suggested grade (Type mode) gets a ring so Enter's target is obvious.
                        .then(if (suggested) Modifier.border(2.5.dp, ring, RoundedCornerShape(18.dp)) else Modifier)
                        .clickable(role = Role.Button) { onGrade(r) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(r.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = fg)
                    Text(
                        state.previews[r]?.intervalLabel ?: "",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = fg.copy(alpha = 0.85f),
                    )
                    if (!isMobilePlatform) {
                        Spacer(Modifier.height(2.dp))
                        Kbd(if (suggested) "⏎ / ${r.key}" else r.key)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionsRow(
    state: ReviewUiState,
    compact: Boolean,
    onUndo: () -> Unit,
    onEdit: () -> Unit,
    onSuspend: () -> Unit,
    onBury: () -> Unit,
) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        MnemoButton(
            "Undo",
            onClick = onUndo,
            icon = MnemoIcons.Undo,
            enabled = state.canUndo,
            kbd = if (compact) null else "U",
            height = 40.dp,
        )
        MnemoButton("Edit", onClick = onEdit, icon = MnemoIcons.Edit, kbd = if (compact) null else "E", height = 40.dp)
        MnemoButton("Suspend", onClick = onSuspend, icon = MnemoIcons.Pause, kbd = if (compact) null else "S", height = 40.dp)
        MnemoButton("Bury", onClick = onBury, icon = MnemoIcons.Clock, kbd = if (compact) null else "B", height = 40.dp)
        state.view?.card?.let { c ->
            if (!compact && c.stability != null) {
                Text(
                    "S ${fmt(c.stability)} d · D ${fmt(c.difficulty ?: 0.0)} · R ${(state.retrievability * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MnemoColors.text3,
                )
            }
        }
    }
}

private fun fmt(d: Double): String = ((d * 10).roundToInt() / 10.0).toString()

@Composable
private fun FinishedView(
    state: ReviewUiState,
    onExit: () -> Unit,
    onUndo: () -> Unit,
    onMissed: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (state.stealth) {
                Text(
                    if (state.total == 0) "No cards" else "All ${state.total} cards seen",
                    style = MaterialTheme.typography.displaySmall,
                    color = MnemoColors.text,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (state.total ==
                        0
                    ) {
                        "${state.deckName.substringBefore(" · ").replace("::", " › ")} has no cards to show."
                    } else {
                        "Nothing was graded or rescheduled."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MnemoColors.text2,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))
                if (state.canUndo) {
                    MnemoButton("Back to the last card", onClick = onUndo, height = 52.dp, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                }
                MnemoButton("Done", onClick = onExit, primary = true, height = 52.dp, modifier = Modifier.fillMaxWidth())
                return@Column
            }
            if (state.total == 0) {
                Box(
                    Modifier.size(72.dp).clip(RoundedCornerShape(36.dp)).background(MnemoColors.lime),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(MnemoIcons.Check, contentDescription = null, tint = MnemoColors.onLime, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.height(20.dp))
                Text("Nothing due", style = MaterialTheme.typography.displaySmall, color = MnemoColors.text)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Come back later, or add new cards to ${state.deckName}.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MnemoColors.text2,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))
                MnemoButton("Done", onClick = onExit, primary = true, height = 52.dp, modifier = Modifier.fillMaxWidth())
                return@Column
            }
            val answered = state.sessionCorrect + state.sessionAgain
            val minutes = ((state.sessionMs + 30_000) / 60_000).toInt()
            val right = if (answered == 0) 0 else state.sessionCorrect * 100 / answered
            // The score ring: the one number that matters most.
            val sweep = remember { Animatable(0f) }
            LaunchedEffect(right) { sweep.animateTo(right / 100f, tween(700, easing = FastOutSlowInEasing)) }
            val track = MnemoColors.surface2
            val ringColor =
                when {
                    right >= 85 -> MnemoColors.lime
                    right >= 65 -> MnemoColors.gradeHard
                    else -> MnemoColors.gradeAgain
                }
            Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val w = 12.dp.toPx()
                    val inset = w / 2
                    val arcSize =
                        androidx.compose.ui.geometry
                            .Size(size.width - w, size.height - w)
                    val tl =
                        androidx.compose.ui.geometry
                            .Offset(inset, inset)
                    drawArc(
                        track,
                        0f,
                        360f,
                        false,
                        tl,
                        arcSize,
                        style =
                            androidx.compose.ui.graphics.drawscope
                                .Stroke(w),
                    )
                    drawArc(
                        ringColor,
                        -90f,
                        360f * sweep.value,
                        false,
                        tl,
                        arcSize,
                        style =
                            androidx.compose.ui.graphics.drawscope
                                .Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (answered == 0) "—" else "$right%", style = MaterialTheme.typography.headlineLarge, color = MnemoColors.text)
                    Text("right", style = MaterialTheme.typography.labelMedium, color = MnemoColors.text2)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                when {
                    state.previewOnly -> "Practice done"
                    right >= 90 -> "Excellent"
                    right >= 75 -> "Nice work"
                    right >= 50 -> "Good effort"
                    else -> "Tough one"
                },
                style = MaterialTheme.typography.displaySmall,
                color = MnemoColors.text,
            )
            Spacer(Modifier.height(6.dp))
            val time = if (minutes < 1) "under a minute" else "$minutes min"
            val streak = if (state.streak > 0) " · ${state.streak}-day streak" else ""
            Text(
                "$answered ${if (answered == 1) "card" else "cards"} in $time$streak",
                style = MaterialTheme.typography.bodyMedium,
                color = MnemoColors.text2,
            )
            // How you graded: one bar in the four grade colours.
            if (answered > 0) {
                Spacer(Modifier.height(24.dp))
                Row(
                    Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Rating.entries.forEach { r ->
                        val n = state.grades[r] ?: 0
                        if (n > 0) Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(gradeColors(r).first))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Rating.entries.forEach { r ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(gradeColors(r).first))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "${state.grades[r] ?: 0} ${r.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MnemoColors.text2,
                            )
                        }
                    }
                }
            }
            // What comes next.
            if (!state.previewOnly) {
                Spacer(Modifier.height(20.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(
                            RoundedCornerShape(16.dp),
                        ).background(MnemoColors.surface)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(MnemoIcons.Clock, contentDescription = null, tint = MnemoColors.text2, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Next due", style = MaterialTheme.typography.titleSmall, color = MnemoColors.text, modifier = Modifier.weight(1f))
                    val soon = state.missed.size
                    val parts =
                        listOfNotNull(
                            if (soon > 0) "$soon in ${state.soonLabel ?: "a few min"}" else null,
                            "${state.dueTomorrow} tomorrow",
                        )
                    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MnemoColors.text2)
                }
            }
            Spacer(Modifier.height(24.dp))
            MnemoButton("Done", onClick = onExit, primary = true, height = 52.dp, modifier = Modifier.fillMaxWidth())
            val missed = state.missed.distinct().size
            if (missed > 0 || state.canUndo) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (missed > 0) {
                        MnemoButton(
                            "Review the $missed missed",
                            onClick = onMissed,
                            height = 48.dp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (state.canUndo) {
                        MnemoButton(
                            "Undo",
                            onClick = onUndo,
                            icon = MnemoIcons.Undo,
                            height = 48.dp,
                            modifier = if (missed > 0) Modifier else Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Toast(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(MnemoColors.surface3).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MnemoColors.text)
    }
}

private val blockMarkdown =
    Regex("""!\[|\[sound:|```|^\s*[-+] |^\s*\* |^\s*\d+\. |^\s*#|^\s*>|\||\$|<[a-zA-Z/]|\[[^\]]*]\(""", RegexOption.MULTILINE)

/**
 * Short card text with only **bold**, *italics* and line breaks, as styled text; null when it
 * has anything more (images, lists, code, maths, links, HTML), which the Markdown renderer handles.
 */
private fun inlineMarkdown(text: String): AnnotatedString? {
    if (blockMarkdown.containsMatchIn(text)) return null
    val s = text.trim().replace(Regex("""\n{2,}"""), "\n")
    return buildAnnotatedString {
        var bold = false
        var italic = false
        var i = 0
        while (i < s.length) {
            when {
                s[i] == '\\' && i + 1 < s.length -> {
                    append(s[i + 1])
                    i += 2
                }
                s.startsWith("**", i) -> {
                    if (bold) pop() else pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    bold = !bold
                    i += 2
                }
                s[i] == '*' -> {
                    if (italic) {
                        pop()
                    } else {
                        pushStyle(
                            SpanStyle(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium, color = MnemoColors.text2),
                        )
                    }
                    italic = !italic
                    i++
                }
                else -> {
                    append(s[i])
                    i++
                }
            }
        }
    }
}

/** Card text without Markdown images or `[sound:…]` tags, for copying and sharing. */
private fun plainCardText(text: String?): String =
    text
        .orEmpty()
        .replace(Regex("""!\[[^\]]*\]\([^)]+\)"""), "")
        .replace(Regex("""\[sound:[^\]]+\]"""), "")
        .replace(Regex("""<[^>]+>"""), "")
        .trim()

/**
 * Card text as it should be read aloud: no Markdown marks, pictures, emoji or quotes, which some
 * voices read out ("Stern", "Raute" in German).
 */
internal fun spokenText(text: String?): String =
    plainCardText(text)
        .replace(Regex("""\[([^\]]*)]\([^)]*\)"""), "$1")
        .replace(Regex("""[*_`#>|~]"""), "")
        .replace(Regex("""[\x{1F000}-\x{1FAFF}\x{2600}-\x{27BF}\x{FE0F}\x{200D}]"""), "")
        .replace("……", " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

/** The grade a swipe of ([x], [y]) pixels gives, or null while it is still too short. */
private fun swipeRating(
    x: Float,
    y: Float,
): Rating? {
    val ax = kotlin.math.abs(x)
    val ay = kotlin.math.abs(y)
    return when {
        maxOf(ax, ay) < SWIPE_PX -> null
        ax >= ay -> if (x > 0) Rating.Good else Rating.Again
        else -> if (y < 0) Rating.Easy else Rating.Hard
    }
}

private const val SWIPE_PX = 140f

/** Which grade a drag of ([x], [y]) is heading for, from the first few pixels on. */
private fun swipeDirection(
    x: Float,
    y: Float,
): Rating? {
    val ax = kotlin.math.abs(x)
    val ay = kotlin.math.abs(y)
    return when {
        maxOf(ax, ay) < 6f -> null
        ax >= ay -> if (x > 0) Rating.Good else Rating.Again
        else -> if (y < 0) Rating.Easy else Rating.Hard
    }
}

/** A grade's text colour and its tinted background. */
private fun gradeColors(r: Rating): Pair<Color, Color> =
    when (r) {
        Rating.Again -> MnemoColors.gradeAgain to MnemoColors.gradeAgainBg
        Rating.Hard -> MnemoColors.gradeHard to MnemoColors.gradeHardBg
        Rating.Good -> MnemoColors.gradeGood to MnemoColors.gradeGoodBg
        Rating.Easy -> MnemoColors.gradeEasy to MnemoColors.gradeEasyBg
    }
