package com.magpie.mobile.ui.hub

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.magpie.mobile.BuildConfig
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.AppDownloadState
import com.magpie.mobile.core.AppReleaseInfo
import com.magpie.mobile.ui.theme.MagpieAccentEngine
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme

/**
 * Desktop-Magpie faithful custom accent color dialog:
 * 13×4 HSL tone grid + 13-step grayscale strip + direct `#RRGGBB` hex field.
 */
@Composable
fun CustomAccentColorDialog(
    currentHex: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    var hexInput by remember(currentHex) { mutableStateOf(currentHex.ifBlank { "#" }) }
    val normalized = MagpieAccentEngine.normalizeHex(hexInput)
    val previewColor = MagpieAccentEngine.parseColorOrNull(normalized)
    val cols = MagpieAccentEngine.CUSTOM_HUES.size
    val gridColors = remember { MagpieAccentEngine.CUSTOM_GRID_HEXES }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        title = { Text("自定义强调色", color = c.fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    gridColors.chunked(cols).forEach { rowHexes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            rowHexes.forEach { hex ->
                                val swColor = MagpieAccentEngine.parseColorOrNull(hex) ?: c.accent
                                val selected = hex.equals(normalized, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(CircleShape)
                                        .background(swColor)
                                        .border(
                                            width = if (selected) 2.dp else 0.5.dp,
                                            color = if (selected) c.fg else c.line.copy(alpha = 0.5f),
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            hexInput = hex
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = null,
                                            tint = if (swColor.red * 0.299f + swColor.green * 0.587f + swColor.blue * 0.114f > 0.62f) {
                                                Color(0xFF141417)
                                            } else {
                                                Color.White
                                            },
                                            modifier = Modifier.size(11.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(previewColor ?: c.pill)
                            .border(1.dp, c.line, CircleShape),
                    )
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it == '#' || it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }.take(7)
                            hexInput = filtered
                        },
                        placeholder = { Text("#4f46e5", fontSize = 13.sp, fontFamily = MagpieMono) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = MagpieMono, fontSize = 13.5.sp, color = c.fg),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (normalized.isNotBlank()) {
                        onSelect(normalized)
                        onDismiss()
                    }
                },
                enabled = normalized.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
            ) { Text("应用") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = c.muted) }
        },
    )
}

/**
 * In-app Release Update dialog for Magpie Mobile (`WET-456/magpie-mobile`):
 * shows version diff, release notes, live download progress + SHA-256 verification, and installer launch.
 */
@Composable
fun AppUpdateDialog(
    app: MagpieApplication,
    release: AppReleaseInfo,
    downloadState: AppDownloadState,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = c.sheet,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("发现新版本 v${release.version}", color = c.fg, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} → v${release.version}" +
                                if (release.apkSizeBytes > 0L) " · ${"%.1f".format(release.apkSizeBytes / (1024.0 * 1024.0))} MB" else "",
                            color = c.muted,
                            fontSize = 11.5.sp,
                            fontFamily = MagpieMono,
                        )
                    }
                    IconButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                            }
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = "在 GitHub 查看",
                            tint = c.muted,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }

                if (release.notes.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.card2)
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                    ) {
                        Text(
                            text = release.notes,
                            color = c.fg2,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }

                when (downloadState) {
                    is AppDownloadState.Downloading -> {
                        val mbDone = downloadState.bytesRead / (1024.0 * 1024.0)
                        val mbTotal = downloadState.totalBytes / (1024.0 * 1024.0)
                        val pct = (downloadState.progress * 100f).toInt()
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = { downloadState.progress },
                                color = c.accent,
                                trackColor = c.pill,
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            )
                            Text(
                                text = if (downloadState.totalBytes > 0L) {
                                    "下载中 $pct% (${"%.1f".format(mbDone)} / ${"%.1f".format(mbTotal)} MB)"
                                } else {
                                    "下载中 ${"%.1f".format(mbDone)} MB"
                                },
                                color = c.muted,
                                fontSize = 11.sp,
                                fontFamily = MagpieMono,
                            )
                        }
                    }
                    AppDownloadState.Verifying -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                color = c.accent,
                                trackColor = c.pill,
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            )
                            Text("正在校验 SHA-256 完整性…", color = c.muted, fontSize = 11.5.sp)
                        }
                    }
                    is AppDownloadState.Ready -> {
                        Text("安装包已通过完整性校验，点击立即覆盖安装。", color = c.green, fontSize = 12.sp)
                    }
                    is AppDownloadState.Failed -> {
                        Text(downloadState.message, color = c.red, fontSize = 12.sp)
                    }
                    AppDownloadState.Idle -> Unit
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (downloadState !is AppDownloadState.Downloading) {
                        TextButton(
                            onClick = {
                                app.updates.skipVersion(release.version)
                                onDismiss()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp),
                        ) { Text("忽略", color = c.muted, fontSize = 12.5.sp) }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp),
                    ) { Text("稍后", color = c.muted, fontSize = 12.5.sp) }
                    Spacer(Modifier.width(4.dp))
                    when (downloadState) {
                        is AppDownloadState.Ready -> {
                            Button(
                                onClick = {
                                    app.updates.launchApkInstall(context, downloadState.apkFile)
                                        .onFailure { Toast.makeText(context, it.message ?: "无法拉起安装器", Toast.LENGTH_LONG).show() }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.primaryBtn, contentColor = c.onPrimaryBtn),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp),
                            ) {
                                Icon(Icons.Outlined.InstallMobile, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("安装", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        is AppDownloadState.Downloading, AppDownloadState.Verifying -> {
                            Button(
                                onClick = {},
                                enabled = false,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp),
                            ) { Text("下载中…", fontSize = 12.5.sp) }
                        }
                        else -> {
                            Button(
                                onClick = { app.updates.downloadAndPrepareApk(release) },
                                enabled = release.apkUrl.isNotBlank(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.primaryBtn, contentColor = c.onPrimaryBtn),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp),
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("下载更新", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
