package com.magpie.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.plugins.PluginKind
import com.magpie.mobile.ui.icons.MagpieIconResolver
import com.magpie.mobile.ui.icons.MagpieIconSource
import com.magpie.mobile.ui.theme.MagpieTheme

/** The glyph a plugin of [kind] falls back to, as plugins.js's `logo()` picks it. */
fun pluginKindGlyph(kind: PluginKind?): ImageVector = when (kind) {
    PluginKind.MIDDLEWARE, PluginKind.HOOK -> Icons.Outlined.Bolt
    PluginKind.PRIVACY -> Icons.Outlined.Shield
    PluginKind.AGENT -> Icons.Outlined.Terminal
    PluginKind.TOOLS -> Icons.Outlined.Build
    PluginKind.PAGE -> Icons.Outlined.Web
    else -> Icons.Outlined.Extension
}

/**
 * Reactive web UI base URL + daemon readiness epoch, or `"" to 0L` outside the app (previews).
 * Keying retry state on [epoch] ensures any icon requested while the embedded Go daemon is still
 * booting automatically reloads the moment [DaemonPhase.RUNNING] is reached.
 */
@Composable
private fun rememberMagpieWebState(): Pair<String, Long> {
    val app = LocalContext.current.applicationContext as? MagpieApplication ?: return "" to 0L
    val status by app.daemon.status.collectAsState()
    val base = status.webUrl.trimEnd('/').ifBlank {
        runCatching { app.api.webBaseUrl() }.getOrNull().orEmpty()
    }
    val epoch = if (status.phase == DaemonPhase.RUNNING) status.startedAtMillis.coerceAtLeast(1L) else 0L
    return base to epoch
}

/**
 * A Magpie `icon` drawn the way desktop Magpie draws it (see [MagpieIconResolver]): full-colour
 * pictures as they are, one-colour bundled marks tinted [tint] so they stay crisp in light and
 * dark mode, and [fallback] for a blank icon, a URL, or a picture that fails to load (never a
 * broken image box).
 */
@Composable
fun MagpieIcon(
    icon: String?,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    fallback: ImageVector = Icons.Outlined.ViewInAr,
    tint: Color = MagpieTheme.colors.fg,
    fallbackTint: Color = MagpieTheme.colors.fg2,
    fallbackContent: (@Composable () -> Unit)? = null,
) {
    val (base, epoch) = rememberMagpieWebState()
    val source = remember(icon, base) { MagpieIconResolver.resolve(icon, base) }
    var failed by remember(source, epoch) { mutableStateOf(false) }
    when {
        source is MagpieIconSource.Remote && !failed -> {
            val context = LocalContext.current
            val request = remember(source.url, epoch) {
                ImageRequest.Builder(context)
                    .data(source.url)
                    .memoryCacheKey(source.url)
                    .diskCacheKey(source.url)
                    .size(128)
                    .crossfade(120)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = if (source.tint) ColorFilter.tint(tint) else null,
                onError = { failed = true },
                modifier = modifier.size(size),
            )
        }
        fallbackContent != null -> fallbackContent()
        else -> Icon(
            imageVector = fallback,
            contentDescription = null,
            tint = fallbackTint,
            modifier = modifier.size(size * 0.92f),
        )
    }
}

/**
 * Desktop's `pm-logo`: a rounded tile on the pill colour holding a [MagpieIcon]. Used for
 * plugins, providers, presets and subscription quota cards alike.
 */
@Composable
fun MagpieLogoTile(
    icon: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    cornerRadius: Dp = (size.value * 0.30f).dp,
    fallback: ImageVector = Icons.Outlined.Extension,
    container: Color = MagpieTheme.colors.pill,
    dimmed: Boolean = false,
    /** Letters drawn instead of [fallback] when there is no picture (providers, presets). */
    monogram: String? = null,
) {
    val c = MagpieTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(container)
            .border(0.5.dp, c.line.copy(alpha = if (c.isDark) 0.42f else 0.50f), shape)
            .alpha(if (dimmed) 0.55f else 1f),
        contentAlignment = Alignment.Center,
    ) {
        MagpieIcon(
            icon = icon,
            size = (size.value * 0.53f).dp,
            fallback = fallback,
            tint = c.fg,
            fallbackTint = c.fg2,
            fallbackContent = monogram?.takeIf { it.isNotBlank() }?.let { text ->
                {
                    Text(
                        text = text.take(2).uppercase(),
                        color = c.fg2,
                        fontSize = (size.value * 0.32f).sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                        maxLines = 1,
                    )
                }
            },
        )
    }
}
