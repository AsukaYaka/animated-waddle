/*
 * Copyright (C) 2027 OpenAni and contributors.
 *
 * Use of this source code is governed by the GNU AGPLv3 license.
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.foundation.theme

import androidx.compose.ui.graphics.Color

/** Opaque television surfaces keep poster art and focused controls distinct at a distance. */
internal fun tvLivingRoomDarkTones(): AniSurfaceTones = AniSurfaceTones(
    page = Color(0xFF10141D),
    platter = Color(0xFF1A2130),
    raised = Color(0xFF202A3A),
    bright = Color(0xFF324159),
    pressed = Color(0xFF2A374B),
    sunken = Color(0xFF36465D),
    groupedPage = Color(0xFF10141D),
    groupedRow = Color(0xFF1A2130),
    panel = Color(0xFF171E2B),
    panelBlock = Color(0xFF202A3A),
    panelPressed = Color(0xFF2A374B),
    groupedPanel = Color(0xFF171E2B),
    groupedPanelRow = Color(0xFF202A3A),
)
