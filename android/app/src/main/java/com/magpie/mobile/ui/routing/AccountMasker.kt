package com.magpie.mobile.ui.routing

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.delay

@Immutable
data class MaskedText(
    val shown: String,
    val raw: String,
    val maskable: Boolean,
) {
    companion object {
        fun plain(raw: String) = MaskedText(shown = raw, raw = raw, maskable = false)
    }
}

/**
 * Privacy masker matching desktop Magpie's `账号打码` (`maskAccounts`) toggle:
 * - Masks custom provider display names, account names, emails, key suffixes, and caller-key names.
 * - Never masks agent names, built-in preset display names, model ids (except embedded provider words),
 *   `magpie`, group names, numbers, or kind labels.
 * - Applies boundary-safe whole-word replacement so `weason/deepseek-v4.1` masks `weason`,
 *   while hyphen-joined `deepseek-weason-x` is untouched.
 */
@Immutable
class AccountMasker(
    val on: Boolean,
    private val words: Set<String>,
    private val presetNamesLower: Set<String> = emptySet(),
) {
    private val sortedWords: List<String> = words
        .map { it.trim() }
        .filter { it.isNotEmpty() && it.lowercase() !in presetNamesLower && it.lowercase() !in NEVER_MASK }
        .distinctBy { it.lowercase() }
        .sortedByDescending { it.length }

    fun name(raw: String): MaskedText {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return MaskedText.plain("")
        if (EMAIL_REGEX.containsMatchIn(trimmed)) return email(trimmed)
        if (trimmed.lowercase() in presetNamesLower || trimmed.lowercase() in NEVER_MASK) {
            return MaskedText.plain(trimmed)
        }
        val masked = maskWord(trimmed)
        return MaskedText(
            shown = if (on) masked else trimmed,
            raw = trimmed,
            maskable = true,
        )
    }

    fun email(raw: String): MaskedText {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return MaskedText.plain("")
        if (!trimmed.contains('@')) return name(trimmed)
        val first = firstGrapheme(trimmed)
        val masked = "$first•••@•••"
        return MaskedText(
            shown = if (on) masked else trimmed,
            raw = trimmed,
            maskable = true,
        )
    }

    fun key(raw: String): MaskedText {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return MaskedText.plain("")
        val hasPrefix = trimmed.startsWith("API key ", ignoreCase = true)
        val masked = if (hasPrefix) "API key ••••" else "••••"
        return MaskedText(
            shown = if (on) masked else trimmed,
            raw = trimmed,
            maskable = true,
        )
    }

    /** Replaces only email addresses in text (used inside Context session titles). */
    fun emailsOnly(raw: String): MaskedText {
        if (raw.isEmpty() || !EMAIL_REGEX.containsMatchIn(raw)) return MaskedText.plain(raw)
        if (!on) return MaskedText(shown = raw, raw = raw, maskable = true)
        val replaced = EMAIL_REGEX.replace(raw) { m ->
            val first = firstGrapheme(m.value)
            "$first•••@•••"
        }
        return MaskedText(shown = replaced, raw = raw, maskable = true)
    }

    /**
     * Replaces whole-word occurrences of known maskable words (longest first) and emails in text.
     * Boundary rule: does not match inside a longer word or across `-`/`.`-joined tokens;
     * single-character words match only standalone.
     */
    fun inText(raw: String): MaskedText {
        if (raw.isEmpty()) return MaskedText.plain("")
        var changed = false
        var working = raw

        // 1. Always detect emails first
        if (EMAIL_REGEX.containsMatchIn(working)) {
            changed = true
            if (on) {
                working = EMAIL_REGEX.replace(working) { m ->
                    "${firstGrapheme(m.value)}•••@•••"
                }
            }
        }

        // 2. Replace masked words with boundary checks
        for (word in sortedWords) {
            val found = replaceWholeWord(working, word, if (on) maskWord(word) else null)
            if (found.matched) {
                changed = true
                if (on) working = found.text
            }
        }

        return MaskedText(
            shown = if (on) working else raw,
            raw = raw,
            maskable = changed,
        )
    }

    private data class ReplaceResult(val text: String, val matched: Boolean)

    private fun replaceWholeWord(source: String, word: String, replacement: String?): ReplaceResult {
        if (word.isEmpty() || source.length < word.length) return ReplaceResult(source, false)
        val lowerSrc = source.lowercase()
        val lowerWord = word.lowercase()
        val sb = if (replacement != null) StringBuilder(source.length) else null
        var idx = 0
        var matched = false
        val singleChar = word.length == 1

        while (idx <= source.length - word.length) {
            val hit = lowerSrc.indexOf(lowerWord, idx)
            if (hit < 0) break
            val end = hit + word.length
            val before = if (hit > 0) source[hit - 1] else null
            val after = if (end < source.length) source[end] else null
            val okBoundary = if (singleChar) {
                (before == null || before.isWhitespace()) && (after == null || after.isWhitespace())
            } else {
                !isJoiningChar(before) && !isJoiningChar(after)
            }
            if (okBoundary) {
                matched = true
                if (sb != null && replacement != null) {
                    sb.append(source, idx, hit)
                    sb.append(replacement)
                    idx = end
                } else {
                    return ReplaceResult(source, true)
                }
            } else {
                if (sb != null) sb.append(source, idx, hit + 1)
                idx = hit + 1
            }
        }
        if (!matched) return ReplaceResult(source, false)
        if (sb != null) {
            sb.append(source, idx, source.length)
            return ReplaceResult(sb.toString(), true)
        }
        return ReplaceResult(source, true)
    }

    private fun isJoiningChar(ch: Char?): Boolean {
        if (ch == null) return false
        return ch.isLetterOrDigit() || ch == '_' || ch == '-' || ch == '.'
    }

    companion object {
        private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
        private val NEVER_MASK = setOf(
            "magpie", "openai", "anthropic", "google", "gemini", "deepseek", "claude",
            "openrouter", "groq", "mistral", "cohere", "xai", "grok", "ollama",
            "dsh-go", "rikkahub", "cherrystudio", "kelivo", "chatbox", "botdrop", "termux",
            "default", "auto", "group",
        )

        val Empty = AccountMasker(on = false, words = emptySet())

        fun maskWord(word: String): String {
            val first = firstGrapheme(word)
            val restLen = (word.length - first.length).coerceIn(3, 6)
            return first + "•".repeat(restLen)
        }

        private fun firstGrapheme(s: String): String {
            if (s.isEmpty()) return ""
            val cp = s.codePointAt(0)
            return String(Character.toChars(cp))
        }
    }
}

val LocalAccountMasker = staticCompositionLocalOf { AccountMasker.Empty }

/**
 * Renders [MaskedText] with desktop affordance:
 * - When masking is OFF and the value is maskable, draws a subtle 1dp dashed underline (`c.faint`).
 * - When masking is ON, displays the masked dots and supports long-press to peek raw text for 1.5s.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MaskedSpan(
    text: MaskedText,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    onClick: (() -> Unit)? = null,
) {
    val masker = LocalAccountMasker.current
    val c = MagpieTheme.colors
    var peeking by remember(text.raw, masker.on) { mutableStateOf(false) }

    LaunchedEffect(peeking) {
        if (peeking) {
            delay(1500)
            peeking = false
        }
    }

    val showUnderline = !masker.on && text.maskable
    val canPeek = masker.on && text.maskable && text.raw != text.shown
    val dashColor = c.faint

    Box(modifier = modifier) {
        Text(
            text = text.shown,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            modifier = Modifier
                .then(
                    if (canPeek || onClick != null) {
                        Modifier.combinedClickable(
                            onClick = { onClick?.invoke() },
                            onLongClick = if (canPeek) {
                                { peeking = true }
                            } else null,
                        )
                    } else Modifier,
                )
                .then(
                    if (showUnderline) {
                        Modifier.drawBehind {
                            val y = size.height - 1.dp.toPx()
                            drawLine(
                                color = dashColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(
                                    floatArrayOf(2.dp.toPx(), 2.dp.toPx()),
                                    0f,
                                ),
                            )
                        }
                    } else Modifier,
                ),
        )

        if (peeking) {
            Popup(
                offset = IntOffset(0, -44),
                onDismissRequest = { peeking = false },
            ) {
                Text(
                    text = text.raw,
                    color = c.fg,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .background(c.card2, RoundedCornerShape(8.dp))
                        .border(0.6.dp, c.line, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}
