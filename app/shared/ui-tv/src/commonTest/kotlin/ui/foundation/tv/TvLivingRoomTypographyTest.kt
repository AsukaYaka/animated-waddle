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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TvLivingRoomTypographyTest {
    @Test
    fun `touch styles retain their original metrics and weight`() {
        val original = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal)
        assertEquals(original, original.tvLivingRoomTitle(touch = true))
        assertEquals(original, original.tvLivingRoomSubtitle(touch = true))
        assertEquals(original, original.tvLivingRoomHeader(touch = true))
    }

    @Test
    fun `tv title and progress use the same line height without shrinking titles`() {
        val original = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
        val title = original.tvLivingRoomTitle(touch = false)
        val subtitle = original.tvLivingRoomSubtitle(touch = false)
        assertTrue(title.fontSize.value > original.fontSize.value)
        assertTrue(title.lineHeight.value > original.lineHeight.value)
        assertTrue(title.fontSize.value > subtitle.fontSize.value)
        assertEquals(title.lineHeight, subtitle.lineHeight)
        assertEquals(FontWeight.Medium, title.fontWeight)
    }
}
