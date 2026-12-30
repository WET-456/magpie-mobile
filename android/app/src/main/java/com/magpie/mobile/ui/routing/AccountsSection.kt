package com.magpie.mobile.ui.routing

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.MagpieIcon
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.theme.MagpieTheme

@Composable
fun AccountsHeader(
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "账号与密钥",
            color = c.fg,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = "刷新账号统计",
            tint = c.fg2,
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onRefresh)
                .padding(5.dp),
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "统计自今天的请求",
            color = c.muted,
            fontSize = 12.5.sp,
        )
    }
}

@Composable
fun AccountProviderCardView(
    card: AcctProviderCard,
    shape: Shape = RoundedCornerShape(20.dp),
    showTopDivider: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card),
    ) {
        if (showTopDivider) MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MagpieIcon(icon = card.icon, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                MaskedSpan(
                    text = card.name,
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = c.fg,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                card.seats.forEachIndexed { idx, seat ->
                    if (idx > 0) MagpieCardDivider(indentStart = 14.dp, indentEnd = 14.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(kind = seat.dot, size = 7.dp)
                            Spacer(Modifier.width(8.dp))
                            MaskedSpan(
                                text = seat.label,
                                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                                color = c.fg,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        seat.line2?.let { l2 ->
                            Text(
                                text = l2,
                                color = c.fg2,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(start = 15.dp),
                            )
                        }
                        Text(
                            text = seat.tally,
                            color = c.muted,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(start = 15.dp),
                        )
                        seat.rest?.let { rest ->
                            Text(
                                text = rest,
                                color = c.red,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(start = 15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
