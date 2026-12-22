/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.main

import me.him188.ani.app.data.models.preference.ThemeSettings
import me.him188.ani.app.data.models.preference.TvVisualEffectsLevel

/** Applies a device-specific default only while the user has not selected a TV visual-effects level. */
internal fun ThemeSettings.withSmoothVisualEffectsDefault(enabled: Boolean): ThemeSettings =
    if (enabled && tvVisualEffects == null && !tvFullVisualEffects) {
        copy(tvVisualEffects = TvVisualEffectsLevel.Smooth)
    } else {
        this
    }
