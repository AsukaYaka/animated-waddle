/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.mediasource.rule

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.him188.ani.datasources.api.source.MediaSource

enum class SiteLoginState { Unchecked, SignedOut, Ready, Unavailable }

/** Only the official protected page can confirm login. The subscription cannot choose a login URL. */
object CycaniLogin {
    private const val ORIGIN = "https://www.cycani.org"
    internal const val PROFILE = "$ORIGIN/user"
    private val gate = SiteLoginGate()
    val state: StateFlow<SiteLoginState> get() = gate.state

    internal fun install(previouslyVerified: Boolean, check: suspend () -> SiteLoginState) {
        gate.install(previouslyVerified, check)
    }

    fun required(source: MediaSource): Boolean =
        source is RuleMediaSource && source.info.websiteUrl?.trimEnd('/').equals(ORIGIN, ignoreCase = true)

    internal fun trusted(url: String?): Boolean = url == ORIGIN || url?.startsWith("$ORIGIN/") == true

    internal fun classify(url: String?, title: String?): SiteLoginState {
        val page = url?.substringBefore('?')?.substringBefore('#')?.trimEnd('/')
        return when {
            page == "$ORIGIN/login" -> SiteLoginState.SignedOut
            page == PROFILE && title == "个人主页 - 次元城动画" -> SiteLoginState.Ready
            else -> SiteLoginState.Unchecked
        }
    }

    internal suspend fun signedOut() = gate.signedOut()

    suspend fun verify(interactive: Boolean = false): SiteLoginState = gate.verify(interactive)
}

/** Serialize probes on low-memory TVs. A previous login only allows a probe, never access by itself. */
internal class SiteLoginGate {
    private val lock = Mutex()
    private val current = MutableStateFlow(SiteLoginState.SignedOut)
    val state: StateFlow<SiteLoginState> get() = current
    private var probe: suspend () -> SiteLoginState = { SiteLoginState.Unavailable }

    fun install(previouslyVerified: Boolean, check: suspend () -> SiteLoginState) {
        probe = check
        current.value = if (previouslyVerified) SiteLoginState.Unchecked else SiteLoginState.SignedOut
    }

    suspend fun signedOut() = lock.withLock {
        current.value = SiteLoginState.SignedOut
    }

    suspend fun verify(interactive: Boolean = false): SiteLoginState = lock.withLock {
        if (!interactive && current.value == SiteLoginState.SignedOut) return@withLock SiteLoginState.SignedOut
        val result = try {
            probe()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SiteLoginState.Unavailable
        }
        current.value = if (result == SiteLoginState.Unchecked) SiteLoginState.Unavailable else result
        current.value
    }
}
