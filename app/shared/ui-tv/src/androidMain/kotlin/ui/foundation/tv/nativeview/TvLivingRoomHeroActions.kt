/*
 * Copyright (C) 2027 OpenAni and contributors.
 *
 * Use of this source code is governed by the GNU AGPLv3 license.
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.foundation.tv.nativeview

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb

/** A primary action remains recognisable before the remote moves focus onto it. */
internal fun TvNativeHeroButtonStyle.tvLivingRoomActions(colors: ColorScheme, touch: Boolean): TvNativeHeroButtonStyle =
    if (touch) this else copy(
        filledColor = colors.onSurface.toArgb(),
        filledContentColor = colors.surface.toArgb(),
    )
