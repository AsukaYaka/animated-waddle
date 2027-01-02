/*
 * Copyright (C) 2027 OpenAni and contributors.
 *
 * Use of this source code is governed by the GNU AGPLv3 license.
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.foundation.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 电视侧栏的品牌区; 菜单与头像浮出动作须避开这段高度. */
internal val TV_RAIL_IDENTITY_RESERVE = 56.dp

/** 图标列下方的窄遮罩保证剧照明暗变化时入口依然可读. */
@Composable
internal fun TvRailRestingScrim() {
    val surface = MaterialTheme.colorScheme.surface
    Box(
        Modifier.fillMaxHeight().width(80.dp).background(
            Brush.horizontalGradient(
                0f to surface.copy(alpha = 0.92f),
                0.55f to surface.copy(alpha = 0.72f),
                1f to surface.copy(alpha = 0f),
            ),
        ),
    )
}

@Composable
internal fun TvRailIdentity() {
    Text(
        text = "ANIMATED",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 2.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 20.dp, top = 24.dp).clearAndSetSemantics {},
    )
}

/** 当前页用细侧标表示, 反色整行只表示遥控器焦点. */
@Composable
internal fun Modifier.tvRailNavigationSurface(
    focused: Boolean,
    selected: Boolean,
    expanded: Boolean,
    touchInput: Boolean,
): Modifier {
    if (touchInput) return this
    val colors = MaterialTheme.colorScheme
    val fill = when {
        focused -> colors.onSurface
        selected -> colors.primary.copy(alpha = 0.12f)
        else -> Color.Transparent
    }
    val accent = colors.primary
    return width(if (expanded) 176.dp else TV_RAIL_ITEM_SIZE)
        .drawBehind {
            drawRoundRect(fill, cornerRadius = CornerRadius(8.dp.toPx()))
            if (selected) {
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(-8.dp.toPx(), (size.height - 14.dp.toPx()) / 2f),
                    size = Size(2.dp.toPx(), 14.dp.toPx()),
                    cornerRadius = CornerRadius(1.dp.toPx()),
                )
            }
        }
        .padding(end = if (expanded) 12.dp else 0.dp)
}

@Composable
internal fun tvRailNavigationContentColor(focused: Boolean, selected: Boolean): Color {
    val colors = MaterialTheme.colorScheme
    return when {
        focused -> colors.surface
        selected -> colors.onSurface
        else -> colors.onSurfaceVariant
    }
}

@Composable
internal fun TvRailNavigationGlyph(
    focused: Boolean,
    selected: Boolean,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    iconContent: (@Composable (focused: Boolean) -> Unit)? = null,
) {
    val color = if (selected && !focused) MaterialTheme.colorScheme.primary else tvRailNavigationContentColor(focused, selected)
    CompositionLocalProvider(LocalContentColor provides color) {
        Box(modifier.size(TV_RAIL_ITEM_SIZE), contentAlignment = Alignment.Center) {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                if (iconContent != null) iconContent(focused) else Icon(icon, null)
            }
        }
    }
}
