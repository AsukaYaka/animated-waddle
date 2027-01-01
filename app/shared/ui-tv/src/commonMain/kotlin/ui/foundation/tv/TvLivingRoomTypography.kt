/*
 * Copyright (C) 2027 OpenAni and contributors.
 *
 * Use of this source code is governed by the GNU AGPLv3 license.
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.foundation.tv

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** TV labels reserve the same two-line block, with larger type for couch viewing. */
internal fun TextStyle.tvLivingRoomTitle(touch: Boolean): TextStyle = if (touch) this else copy(
    fontSize = 14.sp,
    lineHeight = 20.sp,
    fontWeight = FontWeight.Medium,
)

internal fun TextStyle.tvLivingRoomSubtitle(touch: Boolean): TextStyle = if (touch) this else copy(
    fontSize = 12.sp,
    lineHeight = 20.sp,
    fontWeight = FontWeight.Normal,
)

internal fun TextStyle.tvLivingRoomHeader(touch: Boolean): TextStyle = if (touch) this else copy(
    fontSize = 18.sp,
    lineHeight = 25.sp,
    fontWeight = FontWeight.Bold,
)
