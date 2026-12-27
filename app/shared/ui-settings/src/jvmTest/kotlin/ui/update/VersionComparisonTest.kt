// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.app.ui.update

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VersionComparisonTest {
    @Test
    fun `CI alpha after release 1_0_2 is newer than installed release including tv suffix`() {
        val ci = "1.0.3-alpha20261224.0000513540052"
        assertTrue(isAppVersionNewer(ci, "1.0.2"))
        assertTrue(isAppVersionNewer(ci, "1.0.2-tv"))
        assertTrue(isCiNewer(ci, "1.0.2"))
        assertTrue(isCiNewer(ci, "1.0.2-tv"))
    }

    @Test
    fun `stable release covers its alpha pre-releases`() {
        assertFalse(isAppVersionNewer("1.0.3-alpha20261224.0000513540052", "1.0.3"))
        assertFalse(isAppVersionNewer("1.0.3-alpha20261225.0000513999999", "1.0.3-tv"))
        assertTrue(isAppVersionNewer("1.0.3", "1.0.3-alpha20261224.0000513540052"))
        assertTrue(isAppVersionNewer("1.0.3", "1.0.3-alpha20261224.0000513540052-tv"))
        assertTrue(isAppVersionNewer("1.0.3", "1.0.2"))
    }

    @Test
    fun `12 digit run ids compare numerically without Int overflow`() {
        val older = "1.0.3-alpha20261223.0051344252951"
        val newer = "1.0.3-alpha20261224.0051354005206"
        assertTrue(isAppVersionNewer(newer, older))
        assertFalse(isAppVersionNewer(older, newer))
        assertFalse(isAppVersionNewer(newer, newer))
        // Same day, larger run id beyond Int.MAX_VALUE still compares as a number
        assertTrue(isAppVersionNewer("1.0.3-alpha20261224.999999999999", "1.0.3-alpha20261224.1000000000"))
    }

    @Test
    fun `old hardcoded 1_0_1 CI is never newer than release 1_0_2`() {
        assertFalse(isAppVersionNewer("1.0.1-alpha20261223.051354005206", "1.0.2"))
        assertFalse(isAppVersionNewer("1.0.1-alpha20261223.051354005206", "1.0.2-tv"))
        assertFalse(isCiNewer("1.0.1-alpha20261223.051354005206", "1.0.2"))
    }
}
