/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.player.extension

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import me.him188.ani.app.data.models.episode.EpisodeInfo
import me.him188.ani.app.domain.episode.EpisodeSession
import me.him188.ani.app.domain.episode.MediaFetchSelectBundle
import me.him188.ani.app.domain.media.continuation.PlaybackLineageSelection
import me.him188.ani.app.domain.media.fetch.MediaFetchSession
import me.him188.ani.app.domain.media.fetch.awaitCompletedResults
import me.him188.ani.app.domain.media.selector.AutoSelectTrace
import me.him188.ani.app.domain.media.selector.MaybeExcludedMedia
import me.him188.ani.app.domain.media.selector.MediaSelector
import me.him188.ani.app.domain.media.selector.MediaSelectorAutoSelectUseCase
import me.him188.ani.app.domain.media.selector.ReplayBrowseMemoryUseCase
import me.him188.ani.app.domain.media.selector.UnsafeOriginalMediaAccess
import me.him188.ani.datasources.api.source.MediaSourceKind
import me.him188.ani.utils.logging.logger
import me.him188.ani.utils.logging.warn
import org.koin.core.Koin
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

/**
 * 自动选择数据源. 切集时按「播放线索 → 本地缓存 → 浏览记忆回放 → 自动选择」的顺序在同一协程内串行决定,
 * 前一步没选上才走下一步, 因此不会互相覆盖. 播放线索见 [PlaybackLineageSelection].
 *
 * 本任务挂在 session 的 sessionScope 下. 缓存检查、回放和选源启动阶段的瞬态异常都自行处理,
 * 避免一次失败终止本集后续的自动选择.
 *
 * @see MediaSelector
 * @see ReplayBrowseMemoryUseCase
 */
class AutoSelectExtension(
    private val context: PlayerExtensionContext,
    koin: Koin
) : PlayerExtension("AutoSelect") {
    private val mediaSelectorAutoSelectUseCase: MediaSelectorAutoSelectUseCase by koin.inject()
    private val replayBrowseMemory: ReplayBrowseMemoryUseCase by koin.inject()
    private val lineageSelection: PlaybackLineageSelection by koin.inject()

    override fun onStart(
        episodeSession: EpisodeSession,
        backgroundTaskScope: ExtensionBackgroundTaskScope
    ) {
        backgroundTaskScope.launch("AutoSelect") {
            AutoSelectTrace.probeDefaultDispatcher(this)
            // 任务挂在本 session 的 sessionScope 下, switchEpisode 先取消旧 scope 再换 session, 任务内不可能观察到别的 session;
            // 直接用 onStart 的 episodeSession, 不经 context.sessionFlow.
            episodeSession.fetchSelectFlow.collectLatest { fetchSelect ->
                if (fetchSelect == null) return@collectLatest
                AutoSelectTrace.step("fetch session ready")
                // fetchSelect 由 infoBundleFlow 派生, 拿到非空 bundle 时 replayCache 已有对应的 infoBundle.
                // infoBundleFlow 首值 null, 网络错误后也会回到 null; 用 replayCache 而不是 filterNotNull().first(), 否则会连自动选择一起挂住.
                val episodeInfo = episodeSession.infoBundleFlow.replayCache.lastOrNull()?.episodeInfo
                if (episodeInfo != null && continueLineageOrFalse(episodeInfo, fetchSelect)) return@collectLatest
                AutoSelectTrace.step("lineage not continued")
                val replayed = episodeInfo != null
                        && !hasLocalCacheForEpisode(fetchSelect.mediaFetchSession, fetchSelect.mediaSelector).also { AutoSelectTrace.step("local cache checked") }
                        && replayBrowseMemoryOrFalse(episodeInfo, fetchSelect.mediaSelector)
                AutoSelectTrace.step("browse memory replayed=$replayed")
                if (!replayed) {
                    autoSelectWithStartupRetry(fetchSelect)
                }
            }
        }
    }

    /**
     * 选源阶段抛出非取消异常时重试, 避免本集后续失去自动选择、页面一直停在「正在自动选择数据源」.
     * 任务挂在 session 的 sessionScope 下, 切集时整个块被取消, 重试不会跨到别的集.
     */
    private suspend fun autoSelectWithStartupRetry(fetchSelect: MediaFetchSelectBundle) {
        repeat(AUTO_SELECT_ATTEMPTS) { attempt ->
            try {
                mediaSelectorAutoSelectUseCase(fetchSelect.mediaFetchSession, fetchSelect.mediaSelector)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.warn(e) { "Automatic source selection failed (attempt ${attempt + 1}/$AUTO_SELECT_ATTEMPTS)" }
                if (attempt + 1 < AUTO_SELECT_ATTEMPTS) delay(AUTO_SELECT_RETRY_DELAY)
            }
        }
    }

    private suspend fun continueLineageOrFalse(episodeInfo: EpisodeInfo, fetchSelect: MediaFetchSelectBundle): Boolean {
        return try {
            lineageSelection.select(context.subjectId, episodeInfo, fetchSelect.mediaFetchSession, fetchSelect.mediaSelector)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn(e) { "Continuing the playback lineage failed, selecting as usual" }
            false
        }
    }

    private suspend fun replayBrowseMemoryOrFalse(episodeInfo: EpisodeInfo, mediaSelector: MediaSelector): Boolean {
        return try {
            replayBrowseMemory(context.subjectId, episodeInfo, mediaSelector).isHit
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn(e) { "Replaying browse memory failed, falling back to auto select" }
            false
        }
    }

    /**
     * 本地缓存的优先级高于浏览记忆 (`MediaAutoSelector.decide` 第一步就是 selectCache, 回放不能反转它).
     * 本地源是毫秒级完成的: 等它们完成, 再等 [MediaSelector.filteredCandidates] 反映它们的结果
     * (候选列表经共享流异步传播, 刚完成时可能仍是本地源完成前的快照), 然后看其中有没有本集的缓存候选.
     * 超时 ([CACHE_CHECK_TIMEOUT]) 或异常 (非 Cancellation) → false (照常回放).
     */
    @OptIn(UnsafeOriginalMediaAccess::class)
    private suspend fun hasLocalCacheForEpisode(session: MediaFetchSession, mediaSelector: MediaSelector): Boolean {
        val cacheResults = session.mediaSourceResults.filter { it.kind == MediaSourceKind.LocalCache }
        if (cacheResults.isEmpty()) return false
        return try {
            withTimeoutOrNull(CACHE_CHECK_TIMEOUT) {
                val cachedMediaIds = cacheResults.flatMapTo(HashSet()) { result ->
                    result.awaitCompletedResults().map { it.mediaId }
                }
                if (cachedMediaIds.isEmpty()) return@withTimeoutOrNull false
                mediaSelector.filteredCandidates
                    .first { candidates -> candidates.any { it.original.mediaId in cachedMediaIds } }
                    .any { it is MaybeExcludedMedia.Included && it.result.kind == MediaSourceKind.LocalCache }
            } == true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn(e) { "Checking local cache failed, replaying browse memory as usual" }
            false
        }
    }

    companion object : EpisodePlayerExtensionFactory<AutoSelectExtension> {
        private val CACHE_CHECK_TIMEOUT = 2.seconds
        private const val AUTO_SELECT_ATTEMPTS = 3
        private val AUTO_SELECT_RETRY_DELAY = 1.seconds
        private val logger = logger<AutoSelectExtension>()

        override fun create(context: PlayerExtensionContext, koin: Koin): AutoSelectExtension {
            return AutoSelectExtension(context, koin)
        }
    }
}
