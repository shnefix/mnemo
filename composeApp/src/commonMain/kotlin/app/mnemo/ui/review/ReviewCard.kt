package app.mnemo.ui.review

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mnemo.domain.language.ArabicGloss
import app.mnemo.domain.model.CardState
import app.mnemo.domain.model.NoteKind
import app.mnemo.domain.model.Rating
import app.mnemo.domain.model.ReviewMode
import app.mnemo.platform.isMobilePlatform
import app.mnemo.ui.components.FlagMark
import app.mnemo.ui.components.Layers
import app.mnemo.ui.components.MnemoTextField
import app.mnemo.ui.components.OcclusionImage
import app.mnemo.ui.theme.MnemoColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The one card, filling the screen. Before the reveal the question sits big in the middle;
 * after it, the question shrinks to a reminder and the answer gets the room.
 * Once revealed, swipe right for Good, left for Again, up for Easy and down for Hard.
 */
@Composable
internal fun FocusCard(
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
internal fun CardFace(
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
internal fun rise(index: Int): Modifier {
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
internal fun CardMeta(state: ReviewUiState) {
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

/** The grade a swipe of ([x], [y]) pixels gives, or null while it is still too short. */
internal fun swipeRating(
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

internal const val SWIPE_PX = 140f

/** Which grade a drag of ([x], [y]) is heading for, from the first few pixels on. */
internal fun swipeDirection(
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
internal fun gradeColors(r: Rating): Pair<Color, Color> =
    when (r) {
        Rating.Again -> MnemoColors.gradeAgain to MnemoColors.gradeAgainBg
        Rating.Hard -> MnemoColors.gradeHard to MnemoColors.gradeHardBg
        Rating.Good -> MnemoColors.gradeGood to MnemoColors.gradeGoodBg
        Rating.Easy -> MnemoColors.gradeEasy to MnemoColors.gradeEasyBg
    }
