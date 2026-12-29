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
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private const val WINDOWS_CHROME =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"

enum class SiteLoginState { Unchecked, SignedOut, Ready, Unavailable }

internal class SiteLoginException(val host: String, val status: SiteLoginState) :
    Exception("Site sign-in for $host: $status")

/** A registered site owns its own state. Subscription data can only select a known site. */
class SiteLogin internal constructor(
    val id: String,
    val host: String,
    private val loginPath: String,
    private val profilePath: String,
    private val profileTitle: String,
    val title: StringResource? = null,
    val hint: StringResource? = null,
    val userAgent: String? = null,
) {
    init {
        require(id.matches(Regex("[a-z][a-z0-9_-]*")))
        require(host.matches(Regex("[a-z0-9-]+(?:[.][a-z0-9-]+)+")))
        require(loginPath.startsWith('/') && profilePath.startsWith('/') && loginPath != profilePath)
        require(profileTitle.isNotBlank())
    }

    private val spacing = Regex("""\s+""")
    private fun normalizedTitle(value: String) = value.trim().replace(spacing, " ")
    private val origin = "https://$host"
    internal val profileUrl = origin + profilePath
    private val gate = SiteLoginGate()
    val state: StateFlow<SiteLoginState> get() = gate.state

    internal fun install(previouslyVerified: Boolean, check: suspend () -> SiteLoginState) {
        gate.install(previouslyVerified, check)
    }

    internal fun matches(baseUrl: String?): Boolean =
        baseUrl?.trim()?.trimEnd('/').equals(origin, ignoreCase = true)

    internal fun trusted(url: String?): Boolean = url == origin || url?.startsWith("$origin/") == true

    internal fun classify(url: String?, title: String?): SiteLoginState {
        if (!trusted(url)) return SiteLoginState.Unchecked
        val page = url?.substringBefore('?')?.substringBefore('#')?.trimEnd('/')
        return when {
            page == origin + loginPath -> SiteLoginState.SignedOut
            page == profileUrl && title != null && normalizedTitle(title) == normalizedTitle(profileTitle) -> SiteLoginState.Ready
            else -> SiteLoginState.Unchecked
        }
    }

    internal suspend fun signedOut() = gate.signedOut()

    suspend fun verify(interactive: Boolean = false): SiteLoginState = gate.verify(interactive)
}

/** Register trusted HTTPS sites here. Stable ids also identify their local verification preferences. */
object SiteLogins {
    internal val all = listOf(
        SiteLogin(
            id = "cycani",
            host = "www.cycani.org",
            loginPath = "/login",
            profilePath = "/user",
            profileTitle = "\u4e2a\u4eba\u4e3b\u9875 - \u6b21\u5143\u57ce\u52a8\u753b",
            userAgent = WINDOWS_CHROME,
        ),
    ).also { sites ->
        require(sites.distinctBy { it.id }.size == sites.size)
        require(sites.distinctBy { it.host }.size == sites.size)
    }

    fun forSource(source: MediaSource): SiteLogin? =
        if (source is RuleMediaSource) source.siteLogin else null

    internal fun forBaseUrl(baseUrl: String): SiteLogin? = all.firstOrNull { it.matches(baseUrl) }
}

/** Serialize probes on low-memory TVs. A previous login only allows a probe, never access by itself. */
internal class SiteLoginGate(private val clock: TimeSource = TimeSource.Monotonic) {
    private var verifiedAt: TimeMark? = null
    private val revision = MutableStateFlow(0L)
    private val lock = Mutex()
    private val current = MutableStateFlow(SiteLoginState.SignedOut)
    val state: StateFlow<SiteLoginState> get() = current
    private var probe: suspend () -> SiteLoginState = { SiteLoginState.Unavailable }

    fun install(previouslyVerified: Boolean, check: suspend () -> SiteLoginState) {
        verifiedAt = null
        probe = check
        current.value = if (previouslyVerified) SiteLoginState.Unchecked else SiteLoginState.SignedOut
    }

    suspend fun signedOut() = lock.withLock {
        verifiedAt = null
        current.value = SiteLoginState.SignedOut
        revision.value += 1
    }

    suspend fun verify(interactive: Boolean = false): SiteLoginState {
        val before = revision.value
        return lock.withLock {
            if (!interactive) {
                // Calls queued behind one probe share its result, including a temporary failure.
                if (before != revision.value || current.value == SiteLoginState.SignedOut) return@withLock current.value
                if (verifiedAt?.elapsedNow()?.let { it < 30.seconds } == true) return@withLock SiteLoginState.Ready
            }
            val result = try {
                probe()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                SiteLoginState.Unavailable
            }
            verifiedAt = if (result == SiteLoginState.Ready) clock.markNow() else null
            current.value = if (result == SiteLoginState.Unchecked) SiteLoginState.Unavailable else result
            revision.value += 1
            current.value
        }
    }
}
