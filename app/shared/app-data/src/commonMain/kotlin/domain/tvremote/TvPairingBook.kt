/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.tvremote

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.him188.ani.app.domain.together.platformSecureRandomBytes

/** 一次配对请求走到哪了; [code] 是控制台回包里 `state` 的值 (见 [TvRemoteDiscoveryProtocol]). */
enum class TvPairingState(val code: String) {
    /** 电视上在显示配对码, 等手机输 */
    Waiting("waiting"),

    /** 手机输对了配对码: 回包带控制台的 token */
    Allowed("allowed"),

    /** 取消了 (电视上按了取消或返回, 或手机撤回了) */
    Denied("denied"),

    /** 到点没配上, 收起了 */
    Expired("expired"),

    /** 认不出这个请求 (编号不对, 或结局留得太久已经不留了) */
    Unknown("unknown"),
    ;

    companion object {
        fun ofCode(code: String?): TvPairingState? = entries.firstOrNull { it.code == code }
    }
}

/** [TvPairingBook.ask] 的结果. */
sealed interface TvPairingAsk {
    /** 记下了, 电视上开始显示配对码; 手机拿 [id] 来交码、问结果 */
    data class Asked(val id: String, val isNew: Boolean = true) : TvPairingAsk

    /** 电视上正在跟另一台设备配对 */
    data object Busy : TvPairingAsk
}

/** [TvPairingBook.submit] 的结果. */
sealed interface TvPairingSubmit {
    /** 码对了, 配上了 */
    data object Allowed : TvPairingSubmit

    /** 码不对 (之后 [TvPairingBook.WRONG_COOLDOWN_MILLIS] 内不收) */
    data object Wrong : TvPairingSubmit

    /** 刚输错过, [millis] 毫秒后再交 */
    data class Wait(val millis: Long) : TvPairingSubmit

    /** 这个请求已经没了 (取消了、过期了、认不出), [state] 是它的结局 */
    data class Ended(val state: TvPairingState) : TvPairingSubmit
}

/**
 * 一次只配一台。请求、撤回、交码和结果都绑定 TCP 来源地址，同一请求重试沿用原来的码和截止时间。
 * 配对码每分钟更新，五分钟后请求过期。输错后的等待和请求次数按来源分别计算。
 */
class TvPairingBook(
    private val now: () -> Long,
    private val newCode: () -> String = ::randomPairingCode,
) {
    /**
     * 一次请求: [client] 是手机给的发起方编号, [device] 是手机报的名字 (配对码上面写), [accountId] / [accountName] 是手机报的 Bangumi 账号
     * (没登录的不报; 只拿来在电视上提示是不是同一个账号, 不作为放行的依据); [code] 是此刻显示的配对码, [codeIssuedAt] 是它出来的时刻.
     */
    data class Request(
        val id: String,
        val client: String,
        val source: String,
        val device: String,
        val accountId: Int?,
        val accountName: String?,
        val askedAt: Long,
        val code: String,
        val codeIssuedAt: Long,
    )

    private val lock = SynchronizedObject()
    private val _pending = MutableStateFlow<Request?>(null)

    /** 电视上正在显示配对码的那一个; null = 没有 */
    val pending: StateFlow<Request?> = _pending.asStateFlow()

    private class Attempts {
        val starts = ArrayDeque<Long>()
        var wrongUntil = 0L
        var blockedUntil = 0L
        var failures = 0
    }

    private class Ended(val state: TvPairingState, val source: String, val at: Long)

    private val attempts = mutableMapOf<String, Attempts>()
    private val ended = mutableMapOf<String, Ended>()

    fun ask(
        client: String,
        device: String,
        accountId: Int?,
        accountName: String?,
        source: String,
        newId: () -> String,
    ): TvPairingAsk = synchronized(lock) {
        tickLocked()
        val current = _pending.value
        if (current != null) {
            if (current.source == source && current.client == client) return TvPairingAsk.Asked(current.id, isNew = false)
            return TvPairingAsk.Busy
        }
        val at = now()
        if (source.isBlank() || (source !in attempts && attempts.size >= MAX_SOURCES)) return TvPairingAsk.Busy
        val recent = attempts.getOrPut(source) { Attempts() }
        if (at < recent.blockedUntil || recent.starts.size >= MAX_STARTS) return TvPairingAsk.Busy
        val request = Request(newId(), client, source, device, accountId, accountName, at, newCode(), at)
        recent.starts.addLast(at)
        _pending.value = request
        TvPairingAsk.Asked(request.id)
    }

    fun cancel(client: String, source: String) {
        synchronized(lock) {
            val current = _pending.value ?: return
            if (current.client != client || current.source != source) return
            endLocked(current, TvPairingState.Denied)
        }
    }

    fun cancelOnTv(id: String) {
        synchronized(lock) {
            val current = _pending.value ?: return
            if (current.id != id) return
            attempts.getValue(current.source).blockedUntil = now() + CODE_MILLIS
            endLocked(current, TvPairingState.Denied)
        }
    }

    fun submit(id: String, code: String, source: String): TvPairingSubmit = synchronized(lock) {
        tickLocked()
        val current = _pending.value?.takeIf { it.id == id && it.source == source }
            ?: return TvPairingSubmit.Ended(endedState(id, source))
        val recent = attempts.getValue(source)
        val wait = recent.wrongUntil - now()
        if (wait > 0) return TvPairingSubmit.Wait(wait)
        if (code != current.code) {
            recent.failures++
            recent.wrongUntil = now() + WRONG_COOLDOWN_MILLIS * (1L shl (recent.failures - 1))
            if (recent.failures >= MAX_FAILURES) {
                recent.blockedUntil = now() + TIMEOUT_MILLIS
                recent.failures = 0
                endLocked(current, TvPairingState.Denied)
                return TvPairingSubmit.Ended(TvPairingState.Denied)
            }
            return TvPairingSubmit.Wrong
        }
        recent.failures = 0
        endLocked(current, TvPairingState.Allowed)
        TvPairingSubmit.Allowed
    }

    private fun endedState(id: String, source: String): TvPairingState =
        ended[id]?.takeIf { it.source == source }?.state ?: TvPairingState.Unknown

    fun result(id: String, source: String): TvPairingState = synchronized(lock) {
        tickLocked()
        if (_pending.value?.let { it.id == id && it.source == source } == true) return TvPairingState.Waiting
        endedState(id, source)
    }

    /** A new console token invalidates all prior pairing receipts. */
    fun reset() = synchronized(lock) {
        _pending.value = null
        ended.clear()
        attempts.clear()
    }

    /**
     * 到点的事做掉: 发起后满 [TIMEOUT_MILLIS] 收起 (算过期), 码满 [CODE_MILLIS] 换一个.
     * 返回离下一件要做的事还有多久 (毫秒), 没有在配的为 null (电视上的配对码弹窗据此定时).
     */
    fun tick(): Long? = synchronized(lock) {
        tickLocked()
        _pending.value?.let { minOf(TIMEOUT_MILLIS - (now() - it.askedAt), CODE_MILLIS - (now() - it.codeIssuedAt)) }
    }

    private fun tickLocked() {
        val current = _pending.value
        if (current != null) {
            if (now() - current.askedAt >= TIMEOUT_MILLIS) {
                attempts.getValue(current.source).blockedUntil = now() + CODE_MILLIS
                endLocked(current, TvPairingState.Expired)
            } else if (now() - current.codeIssuedAt >= CODE_MILLIS) {
                var code = newCode()
                // 换出来的跟原来一样就再出一个, 不然电视上看着没换
                while (code == current.code) code = newCode()
                _pending.value = current.copy(code = code, codeIssuedAt = now())
            }
        }
        val at = now()
        ended.entries.removeAll { it.value.at < at - KEEP_MILLIS }
        attempts.entries.removeAll { (source, recent) ->
            while (recent.starts.isNotEmpty() && recent.starts.first() <= at - CODE_MILLIS) recent.starts.removeFirst()
            source != _pending.value?.source && recent.starts.isEmpty() && recent.blockedUntil <= at && recent.wrongUntil <= at
        }
    }

    private fun endLocked(request: Request, state: TvPairingState) {
        _pending.value = null
        ended[request.id] = Ended(state, request.source, now())
    }

    companion object {
        private const val MAX_SOURCES = 128
        private const val MAX_STARTS = 3
        private const val MAX_FAILURES = 5

        /** 发起后多久还没配上就收起 */
        const val TIMEOUT_MILLIS: Long = 5 * 60_000

        /** 配对码多久换一个 */
        const val CODE_MILLIS: Long = 60_000

        /** 输错一次之后多久内不收 */
        const val WRONG_COOLDOWN_MILLIS: Long = 2_000

        /** 结局留多久给手机来问 */
        const val KEEP_MILLIS: Long = 120_000
    }
}

/** 取均匀分布的六位数字，保留前导零。 */
fun randomPairingCode(): String = buildString {
    while (length < TvRemoteDiscoveryProtocol.CODE_LENGTH) {
        for (byte in platformSecureRandomBytes(8)) {
            val value = byte.toInt() and 0xff
            if (value < 250) append(value % 10)
            if (length == TvRemoteDiscoveryProtocol.CODE_LENGTH) break
        }
    }
}
