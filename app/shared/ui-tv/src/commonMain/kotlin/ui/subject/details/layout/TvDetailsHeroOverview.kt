/*
 * Copyright (C) 2027 OpenAni and contributors.
 *
 * Use of this source code is governed by the GNU AGPLv3 license.
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.subject.details.layout

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.him188.ani.app.ui.foundation.tv.LocalTvTouchInputEnabled

/** A short, non-focusable synopsis keeps the artwork hero useful before opening the episode page. */
@Composable
internal fun TvDetailsHeroOverview(
    summary: String,
    color: Color,
    shadow: Shadow?,
    modifier: Modifier = Modifier,
) {
    if (LocalTvTouchInputEnabled.current || summary.isBlank()) return
    Text(
        text = summary,
        modifier = modifier.widthIn(max = 420.dp).padding(top = 8.dp),
        color = color,
        style = MaterialTheme.typography.bodyMedium.copy(shadow = shadow),
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}
