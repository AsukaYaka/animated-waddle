// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.app.domain.tvremote

import kotlinx.serialization.json.jsonPrimitive
import me.him188.ani.app.domain.tvremote.sync.TvSyncItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class TvPairingResponderTest {
    @Test
    fun `the six digit pairing request survives a retry and keeps the source address`() {
        var shown = 0
        val responder = TvPairingResponder(
            TvPairingBook(now = { 1000L }, newCode = { "012345" }),
            token = { "test-token" },
            inForeground = { true },
            onAsked = { shown++ },
        )
        val phone = "192.168.1.2"
        val params = mapOf("client" to "phone", "device" to "Phone")
        val start = requireNotNull(responder.ask(phone, params::get))
        assertEquals(start, responder.ask(phone, params::get))
        assertEquals(1, shown)
        assertEquals(phone, responder.book.pending.value?.source)
        assertEquals("6", start.getValue("codeLength").jsonPrimitive.content)
        val request = mapOf("request" to start.getValue("request").jsonPrimitive.content, "code" to "012345")
        val waiting = requireNotNull(responder.result(phone, request::get))
        assertEquals("6", waiting.getValue("codeLength").jsonPrimitive.content)
        val allowed = requireNotNull(responder.code(phone, request::get))
        assertEquals("test-token", allowed.getValue("token").jsonPrimitive.content)
    }

    @Test
    fun `syncing source and drive sign ins requires a choice`() {
        assertFalse(TvSyncItem.MEDIA_SOURCES in TvSyncItem.defaults)
        assertFalse(TvSyncItem.DRIVE_ACCOUNTS in TvSyncItem.defaults)
    }
}
