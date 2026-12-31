package com.magpie.mobile.ui.routing

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.data.GroupModelRef
import com.magpie.mobile.data.RoutingGroupItem
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.magpieSwitchColors
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Composable
fun RoutingGroupRow(
    g: RoutingGroupItem,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = MagpieTheme.colors
    val strategyLabel = routingStrategyZh(g.routing)
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = g.name,
                    color = if (g.disabled) c.muted else c.fg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "$strategyLabel · ${g.members.size} 个成员 · ${g.ref.ifBlank { "group/${g.id}" }}",
                    color = c.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = !g.disabled,
                onCheckedChange = onToggle,
                colors = magpieSwitchColors(),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("编辑", fontSize = 12.5.sp)
            }
            TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = c.red, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("删除", color = c.red, fontSize = 12.5.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditGroupSheet(
    initial: RoutingGroupItem?,
    availableModels: List<GroupModelRef>,
    onSave: (JsonObject) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var routing by remember { mutableStateOf(initial?.routing ?: "smart") }
    var picked by remember { mutableStateOf(initial?.members?.toSet().orEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheet,
        contentColor = c.fg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (initial == null) "新建路由组" else "编辑路由组",
                color = c.fg,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("组名", fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            SegmentedControl(
                options = listOf("smart" to "智能", "order" to "顺序", "rotate" to "轮询", "usage" to "用量"),
                selected = routing,
                onSelect = { routing = it },
                compact = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("选择成员模型 (${picked.size})", color = c.muted, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            LazyColumn(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 260.dp),
            ) {
                items(availableModels, key = { it.id }) { m ->
                    val checked = m.id in picked
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { picked = if (checked) picked - m.id else picked + m.id }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { picked = if (checked) picked - m.id else picked + m.id },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.name.ifBlank { m.id }, color = c.fg, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(m.id, color = c.muted, fontSize = 11.sp, fontFamily = MagpieMono, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Button(
                onClick = {
                    val slug = initial?.id ?: name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank {
                        "group-${System.currentTimeMillis() % 10000}"
                    }
                    val payload = buildJsonObject {
                        put("id", slug)
                        put("name", name.trim().ifBlank { slug })
                        put("routing", routing)
                        put("members", buildJsonArray { picked.forEach { add(it) } })
                    }
                    onSave(payload)
                },
                enabled = name.isNotBlank() && picked.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.primaryBtn, contentColor = c.onPrimaryBtn),
            ) {
                Text("保存路由组")
            }
        }
    }
}
