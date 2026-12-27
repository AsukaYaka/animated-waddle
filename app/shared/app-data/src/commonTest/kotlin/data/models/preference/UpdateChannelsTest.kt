// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.app.data.models.preference

import me.him188.ani.app.data.network.protocol.ReleaseClass
import kotlin.test.Test
import kotlin.test.assertEquals

class UpdateChannelsTest {
    @Test
    fun `CI only accepts Actions even after restoring stable settings`() {
        val ci = UpdateChannels(android = true, ci = true, version = "1.0.4-alpha20261227.052123456789")
        assertEquals(listOf(ReleaseClass.ALPHA), ci.available)
        assertEquals(ReleaseClass.ALPHA, ci.default)
        for (saved in ReleaseClass.entries) assertEquals(ReleaseClass.ALPHA, ci.resolve(saved))
    }

    @Test
    fun `stable and preview share settings but exclude Actions`() {
        val stable = UpdateChannels(android = true, ci = false, version = "1.0.4-tv")
        val preview = UpdateChannels(android = true, ci = false, version = "1.0.4-beta.2-tv")
        assertEquals(listOf(ReleaseClass.STABLE, ReleaseClass.BETA), stable.available)
        assertEquals(stable.available, preview.available)
        assertEquals(ReleaseClass.STABLE, stable.default)
        assertEquals(ReleaseClass.STABLE, stable.resolve(ReleaseClass.ALPHA))
        assertEquals(ReleaseClass.BETA, preview.default)
        assertEquals(ReleaseClass.STABLE, preview.resolve(ReleaseClass.STABLE))
        assertEquals(ReleaseClass.BETA, stable.resolve(ReleaseClass.BETA))
    }
}
