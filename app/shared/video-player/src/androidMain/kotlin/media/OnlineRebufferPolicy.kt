/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.videoplayer.media

/**
 * Media3 对同一次卡顿反复查询，只有新时间戳才计数。首播、跳转和孤立卡顿沿用原门槛。
 * 目标以媒体时长计，始终低于普通在线源播放和暂停时的预读上限。
 */
internal class OnlineRebufferPolicy {
    private var lastStamp: Long? = null
    private var count = 0
    private var wait: ThrottledBufferWait? = null

    fun reset() {
        lastStamp = null
        count = 0
        wait = null
    }

    fun target(stampMs: Long?): ThrottledBufferWait? {
        if (stampMs == null) {
            reset()
            return null
        }
        val previous = lastStamp
        if (stampMs == previous) return wait
        lastStamp = stampMs
        count = if (previous == null || stampMs - previous !in 1L..90_000L) 1 else count + 1
        wait = if (count == 1) null else ThrottledBufferWait(
            targetMillis = (5_000L shl (count - 2).coerceAtMost(3)).coerceAtMost(30_000L),
            stall = count,
        )
        return wait
    }
}
