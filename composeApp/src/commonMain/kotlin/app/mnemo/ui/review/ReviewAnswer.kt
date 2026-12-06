package app.mnemo.ui.review

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mnemo.domain.cards.RenderedCard
import app.mnemo.domain.review.AnswerMatcher
import app.mnemo.platform.Speech
import app.mnemo.platform.SpeechInput
import app.mnemo.platform.rememberSpeechInput
import app.mnemo.ui.components.MarkdownText
import app.mnemo.ui.components.MnemoButton
import app.mnemo.ui.components.MnemoIcons
import app.mnemo.ui.components.MnemoTextField
import app.mnemo.ui.theme.MnemoColors

/**
 * The answer: a short first line (a word, a name, a number) is shown big in the accent colour,
 * the rest as normal reading text underneath.
 */
@Composable
internal fun AnswerText(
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
internal fun AnswerTools(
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
internal fun ChoiceButtons(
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
internal fun glossTerms(rendered: RenderedCard?): List<String> {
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
internal fun CardText(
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
internal fun ListenButton(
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
internal fun SpokenAnswer(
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
internal fun TypedFeedback(state: ReviewUiState) {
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
internal fun diffText(diff: List<AnswerMatcher.Segment>): AnnotatedString =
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

internal val blockMarkdown =
    Regex("""!\[|\[sound:|```|^\s*[-+] |^\s*\* |^\s*\d+\. |^\s*#|^\s*>|\||\$|<[a-zA-Z/]|\[[^\]]*]\(""", RegexOption.MULTILINE)

/**
 * Short card text with only **bold**, *italics* and line breaks, as styled text; null when it
 * has anything more (images, lists, code, maths, links, HTML), which the Markdown renderer handles.
 */
internal fun inlineMarkdown(text: String): AnnotatedString? {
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
internal fun plainCardText(text: String?): String =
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
