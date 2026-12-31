package com.magpie.mobile.ui.hub

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.core.MagpiePeerLink
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.serialization.json.JsonObject

/**
 * Unified compact dialog for linking another Magpie instance (PC or another Phone)
 * as a first-class `remote-magpie` provider.
 * Supports 1-tap clipboard parsing of `magpie-peer://...`, multi-line `URL + Key`, or manual input.
 */
@Composable
fun ConnectPeerMagpieDialog(
    busy: Boolean = false,
    onConnect: (JsonObject) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current

    var peerName by remember { mutableStateOf("") }
    var gatewayUrl by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var revealKey by remember { mutableStateOf(false) }

    val normalizedRoot = remember(gatewayUrl) { MagpiePeerLink.normalizeGatewayRoot(gatewayUrl) }
    val canSubmit = normalizedRoot.isNotBlank() && !busy

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        title = {
            Text(
                text = "连接另一台 Magpie",
                color = c.fg,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(
                    text = "支持手机连电脑或手机互连：连接后自动同步对方的模型、路由组、价格与额度，并支持双向防环。",
                    color = c.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.5.sp,
                )
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        val parsed = MagpiePeerLink.parsePeerInput(clip)
                        if (parsed == null) {
                            Toast.makeText(context, "剪贴板中未识别到 Magpie 地址或互通口令", Toast.LENGTH_SHORT).show()
                        } else {
                            gatewayUrl = parsed.gatewayRoot
                            if (parsed.apiKey.isNotBlank()) apiKey = parsed.apiKey
                            if (parsed.name.isNotBlank() && peerName.isBlank()) peerName = parsed.name
                            Toast.makeText(context, "已自动识别对方网关参数", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = CircleShape,
                    border = BorderStroke(0.7.dp, c.line),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp),
                ) {
                    Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("从剪贴板一键识别互通口令 / 地址", fontSize = 12.sp)
                }
                OutlinedTextField(
                    value = peerName,
                    onValueChange = { peerName = it },
                    label = { Text("设备名称（可选，如 电脑 / 备用机）", fontSize = 11.5.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = gatewayUrl,
                    onValueChange = { input ->
                        val parsed = MagpiePeerLink.parsePeerInput(input)
                        if (parsed != null && input.startsWith("magpie-peer://", ignoreCase = true)) {
                            gatewayUrl = parsed.gatewayRoot
                            if (parsed.apiKey.isNotBlank()) apiKey = parsed.apiKey
                            if (parsed.name.isNotBlank() && peerName.isBlank()) peerName = parsed.name
                        } else {
                            gatewayUrl = input
                        }
                    },
                    label = { Text("对方网关地址（如 http://192.168.1.20:3425）", fontSize = 11.5.sp) },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = MagpieMono, fontSize = 12.5.sp, color = c.fg),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("对方调用方密钥（sk-magpie-...）", fontSize = 11.5.sp) },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = MagpieMono, fontSize = 12.5.sp, color = c.fg),
                    visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { revealKey = !revealKey }) {
                            Icon(
                                imageVector = if (revealKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val payload = MagpiePeerLink.buildRemoteMagpiePayload(
                        name = peerName,
                        gatewayUrl = gatewayUrl,
                        apiKey = apiKey,
                    )
                    onConnect(payload)
                },
                enabled = canSubmit,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = c.primaryBtn, contentColor = c.onPrimaryBtn),
            ) {
                if (busy) {
                    CircularProgressIndicator(strokeWidth = 1.8.dp, color = c.onPrimaryBtn, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text("连接并同步模型", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text("取消", color = c.muted)
            }
        },
    )
}
