/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.tvremote

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TvPairingBookTest {
    private var clock = 1_000L
    private var nextId = 0

    private val phone = "192.168.1.5"
    private val otherPhone = "192.168.1.6"
    private var nextCode = 0
    private val book = TvPairingBook(now = { clock }, newCode = { (++nextCode % 10).toString().repeat(6) })
    private fun ask(client: String, source: String = phone): TvPairingAsk =
        book.ask(client, "Phone", accountId = 7, accountName = "sai", source = source) { "r${++nextId}" }

    @Test
    fun `the right code pairs and the request is no longer pending`() {
        val id = assertIs<TvPairingAsk.Asked>(ask("a")).id
        assertEquals(TvPairingState.Waiting, book.result(id, phone))
        val shown = book.pending.value!!
        assertEquals("Phone", shown.device)
        assertEquals(7, shown.accountId)
        assertEquals("sai", shown.accountName)
        assertEquals(TvPairingSubmit.Allowed, book.submit(id, shown.code, phone))
        assertNull(book.pending.value)
        assertEquals(TvPairingState.Allowed, book.result(id, phone))
    }

    @Test
    fun `a wrong code delays further attempts exponentially`() {
        val id = assertIs<TvPairingAsk.Asked>(ask("a")).id
        val code = book.pending.value!!.code
        assertEquals(TvPairingSubmit.Wrong, book.submit(id, "000000", phone))
        // 刚输错: 这一下不比对, 照对的码也不收
        assertEquals(TvPairingSubmit.Wait(TvPairingBook.WRONG_COOLDOWN_MILLIS), book.submit(id, code, phone))
        clock += TvPairingBook.WRONG_COOLDOWN_MILLIS
        assertEquals(TvPairingSubmit.Wrong, book.submit(id, "000001", phone))
        assertEquals(TvPairingSubmit.Wait(4_000), book.submit(id, code, phone))
        clock += 4_000
        assertEquals(TvPairingSubmit.Allowed, book.submit(id, code, phone))
    }

    @Test
    fun `the code changes every minute and the old one no longer works`() {
        val id = assertIs<TvPairingAsk.Asked>(ask("a")).id
        val first = book.pending.value!!.code
        clock += TvPairingBook.CODE_MILLIS - 1
        assertEquals(1L, book.tick())
        clock += 1
        book.tick()
        val second = book.pending.value!!.code
        assertNotEquals(first, second)
        assertEquals(TvPairingSubmit.Wrong, book.submit(id, first, phone))
        clock += TvPairingBook.WRONG_COOLDOWN_MILLIS
        assertEquals(TvPairingSubmit.Allowed, book.submit(id, second, phone))
    }

    @Test
    fun `another device is busy while one is pairing`() {
        val id = assertIs<TvPairingAsk.Asked>(ask("a")).id
        assertEquals(TvPairingAsk.Busy, ask("b"))
        assertEquals(id, book.pending.value?.id)
    }

    @Test
    fun `repeat requests do not extend the deadline or change the code`() {
        val first = assertIs<TvPairingAsk.Asked>(ask("a"))
        val original = book.pending.value
        clock += 5_000
        assertEquals(TvPairingAsk.Asked(first.id, isNew = false), ask("a"))
        assertEquals(original, book.pending.value)
        clock += TvPairingBook.TIMEOUT_MILLIS - 5_000
        assertEquals(TvPairingState.Expired, book.result(first.id, phone))
        assertEquals(TvPairingAsk.Busy, ask("b"))
        assertIs<TvPairingAsk.Asked>(ask("b", otherPhone))
    }

    @Test
    fun `only the requesting address can cancel submit or read the receipt`() {
        val id = assertIs<TvPairingAsk.Asked>(ask("a")).id
        val code = book.pending.value!!.code
        assertEquals(TvPairingAsk.Busy, ask("a", otherPhone))
        book.cancel("a", otherPhone)
        assertEquals(TvPairingSubmit.Ended(TvPairingState.Unknown), book.submit(id, code, otherPhone))
        assertEquals(TvPairingSubmit.Allowed, book.submit(id, code, phone))
        assertEquals(TvPairingState.Unknown, book.result(id, otherPhone))
        assertEquals(TvPairingState.Allowed, book.result(id, phone))
        book.reset()
        assertEquals(TvPairingState.Unknown, book.result(id, phone))
    }

    @Test
    fun `five wrong codes block only the originating address`() {
        val id = assertIs<TvPairingAsk.Asked>(ask("a")).id
        repeat(4) { index ->
            assertEquals(TvPairingSubmit.Wrong, book.submit(id, "000000", phone))
            clock += TvPairingBook.WRONG_COOLDOWN_MILLIS shl index
        }
        assertEquals(TvPairingSubmit.Ended(TvPairingState.Denied), book.submit(id, "000000", phone))
        assertEquals(TvPairingAsk.Busy, ask("b"))
        val other = assertIs<TvPairingAsk.Asked>(ask("b", otherPhone)).id
        assertEquals(TvPairingSubmit.Allowed, book.submit(other, book.pending.value!!.code, otherPhone))
        clock += TvPairingBook.TIMEOUT_MILLIS
        assertIs<TvPairingAsk.Asked>(ask("c"))
    }

    @Test
    fun `starts are limited per address within a minute`() {
        repeat(3) {
            assertIs<TvPairingAsk.Asked>(ask("a"))
            book.cancel("a", phone)
        }
        assertEquals(TvPairingAsk.Busy, ask("a"))
        clock += TvPairingBook.CODE_MILLIS
        assertIs<TvPairingAsk.Asked>(ask("a"))
    }

    @Test
    fun `asking again does not skip the wait after a wrong code`() {
        val first = assertIs<TvPairingAsk.Asked>(ask("a")).id
        assertEquals(TvPairingSubmit.Wrong, book.submit(first, "000000", phone))
        // 重复请求和撤回后换个编号都要等完这 2 秒
        val second = assertIs<TvPairingAsk.Asked>(ask("a")).id
        assertEquals(TvPairingSubmit.Wait(TvPairingBook.WRONG_COOLDOWN_MILLIS), book.submit(second, book.pending.value!!.code, phone))
        book.cancel("a", phone)
        val third = assertIs<TvPairingAsk.Asked>(ask("c")).id
        assertEquals(TvPairingSubmit.Wait(TvPairingBook.WRONG_COOLDOWN_MILLIS), book.submit(third, book.pending.value!!.code, phone))
        clock += TvPairingBook.WRONG_COOLDOWN_MILLIS
        assertEquals(TvPairingSubmit.Allowed, book.submit(third, book.pending.value!!.code, phone))
    }

    @Test
    fun `a request not paired within five minutes expires and frees the dialog for others`() {
        val id = assertIs<TvPairingAsk.Asked>(ask("a")).id
        repeat(4) {
            clock += TvPairingBook.CODE_MILLIS
            book.tick()
        }
        clock += TvPairingBook.CODE_MILLIS - 1
        assertEquals(1L, book.tick())
        clock += 1
        assertNull(book.tick())
        assertNull(book.pending.value)
        assertEquals(TvPairingState.Expired, book.result(id, phone))
        assertEquals(TvPairingSubmit.Ended(TvPairingState.Expired), book.submit(id, "111111", phone))
        assertIs<TvPairingAsk.Asked>(ask("b", otherPhone))
    }

    @Test
    fun `cancelling on either side ends the request and only its own client can withdraw`() {
        val id = assertIs<TvPairingAsk.Asked>(ask("a")).id
        book.cancel("b", phone)
        assertEquals(TvPairingState.Waiting, book.result(id, phone))
        book.cancel("a", phone)
        assertNull(book.pending.value)
        assertEquals(TvPairingState.Denied, book.result(id, phone))

        val other = assertIs<TvPairingAsk.Asked>(ask("c")).id
        book.cancelOnTv(other)
        assertEquals(TvPairingState.Denied, book.result(other, phone))
    }

    @Test
    fun `endings are kept for a while then forgotten`() {
        val id = assertIs<TvPairingAsk.Asked>(ask("a")).id
        book.cancelOnTv(id)
        clock += TvPairingBook.KEEP_MILLIS
        assertEquals(TvPairingState.Denied, book.result(id, phone))
        clock += 1
        assertEquals(TvPairingState.Unknown, book.result(id, phone))
    }

    @Test
    fun `random codes are six digits`() {
        repeat(50) { assertTrue(randomPairingCode().matches(Regex("[0-9]{6}"))) }
    }
}
