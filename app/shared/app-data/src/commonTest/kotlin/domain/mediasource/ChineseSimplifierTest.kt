/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束.
 */

package me.him188.ani.app.domain.mediasource

import kotlin.test.Test
import kotlin.test.assertEquals

class ChineseSimplifierTest {
    @Test
    fun `traditional titles are converted to simplified`() {
        assertEquals("台湾", ChineseSimplifier.simplify("臺灣"))
        assertEquals("繁体中文", ChineseSimplifier.simplify("繁體中文"))
        assertEquals("轻音少女", ChineseSimplifier.simplify("輕音少女"))
        assertEquals("魔法少女小圆", ChineseSimplifier.simplify("魔法少女小圓"))
        assertEquals("物语", ChineseSimplifier.simplify("物語"))
        assertEquals("命运石之门", ChineseSimplifier.simplify("命運石之門"))
        assertEquals("第二季", ChineseSimplifier.simplify("第二季"))
        assertEquals("第1话", ChineseSimplifier.simplify("第1話"))
    }

    @Test
    fun `supplementary characters keep both lookup tables aligned`() {
        assertEquals("𫝈台𠀾湾🍿", ChineseSimplifier.simplify("㑮臺𠁞灣🍿"))
    }

    @Test
    fun `simplified and ascii text are unchanged`() {
        assertEquals("进击的巨人 Season 2", ChineseSimplifier.simplify("进击的巨人 Season 2"))
        assertEquals("", ChineseSimplifier.simplify(""))
        assertEquals("SPY×FAMILY", ChineseSimplifier.simplify("SPY×FAMILY"))
    }
}
