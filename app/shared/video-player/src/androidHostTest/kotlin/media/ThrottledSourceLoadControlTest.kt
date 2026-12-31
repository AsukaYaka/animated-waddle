/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.videoplayer.media

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SinglePeriodTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import androidx.annotation.OptIn as AndroidxOptIn

/**
 * 被限速的网盘直链: 缓冲上限放宽, 开播前与卡住后多攒一些再播 (同一个媒体越卡攒得越多), 播放跟不上时多开连接;
 * 普通在线源连续卡顿时提高恢复门槛，其余源沿用 ExoPlayer 默认值。
 */
@AndroidxOptIn(UnstableApi::class)
class ThrottledSourceLoadControlTest {
    // DefaultLoadControl 会到时间线里查这个媒体 (看是不是本地播放), 要一个真的时间线
    private val timeline = SinglePeriodTimeline(1_000_000_000L, true, false, false, null, MediaItem.EMPTY)

    private fun parameters(
        bufferedSeconds: Double,
        rebuffering: Boolean = false,
        playWhenReady: Boolean = true,
        stamp: Long = C.TIME_UNSET,
        liveOffset: Long = C.TIME_UNSET,
    ) = LoadControl.Parameters(
        PlayerId.UNSET,
        timeline,
        MediaSource.MediaPeriodId(timeline.getUidOfPeriod(0)),
        0,
        (bufferedSeconds * 1_000_000).toLong(),
        1f,
        playWhenReady,
        rebuffering,
        liveOffset,
        stamp,
    )

    private fun loadControl(throttled: Boolean) = ThrottledSourceLoadControl().apply {
        this.throttled = throttled
        onPrepared(PlayerId.UNSET)
    }

    @Test
    fun `played content is kept 30 seconds, 5 seconds with the disk cache on`() {
        assertEquals(30_000_000L, ThrottledSourceLoadControl().getBackBufferDurationUs(PlayerId.UNSET))
        assertEquals(5_000_000L, ThrottledSourceLoadControl(diskCacheOn = true).getBackBufferDurationUs(PlayerId.UNSET))
        assertTrue(ThrottledSourceLoadControl(diskCacheOn = true).retainBackBufferFromKeyframe(PlayerId.UNSET))
    }

    @Test
    fun `non HTTP sources keep the default 50 second limit`() {
        val control = loadControl(throttled = false)
        assertTrue(control.shouldContinueLoading(parameters(10.0)))
        assertFalse(control.shouldContinueLoading(parameters(50.0)))
    }

    @Test
    fun `online video preloads two minutes only while playing on demand`() {
        val control = loadControl(false).apply { adaptive = true }
        assertTrue(control.shouldContinueLoading(parameters(119.9)))
        assertFalse(control.shouldContinueLoading(parameters(120.0)))
        assertFalse(control.shouldContinueLoading(parameters(50.0, playWhenReady = false)))
        assertFalse(control.shouldContinueLoading(parameters(50.0, liveOffset = 3_000_000)))
        assertTrue(control.shouldContinueLoading(parameters(50.0)))
        assertTrue(control.shouldStartPlayback(parameters(1.0)))
    }

    @Test
    fun `kept content filling the byte limit does not stop loading below 5 seconds ahead`() {
        // 字节上限按选中的轨道算, 本地文件约 33 MB; host 测试里建不出媒体与轨道 (要 android.net.Uri / TextUtils),
        // 没选轨道时的上限是 media3 的最小值 (约 13 MB), 道理一样
        val control = loadControl(throttled = false).apply { adaptive = true }
        // 码率高的段落: 往回保留的 30 秒把字节上限占满了
        val allocator = control.getAllocator(PlayerId.UNSET)
        var segments = 0
        while (control.shouldContinueLoading(parameters(10.0)) && segments < 10_000) {
            allocator.allocate()
            segments++
        }
        assertTrue(allocator.totalBytesAllocated in 10_000_000..20_000_000, "byte limit: ${allocator.totalBytesAllocated}")

        // 往前还有 10 秒: 按字节上限停
        assertFalse(control.shouldContinueLoading(parameters(10.0)))
        // 往前不到 5 秒: 照读, 卡住时也读得进来 (卡住时播放位置不动, 往回保留的释放不掉)
        assertTrue(control.shouldContinueLoading(parameters(0.7)))
        assertTrue(control.shouldContinueLoading(parameters(4.9, rebuffering = true)))
        assertFalse(control.shouldContinueLoading(parameters(5.0)))

        // 已达字节上限时，普通在线源不能等一个无法达到的 10 秒门槛。
        for (stamp in 1L..3L) {
            assertTrue(control.shouldStartPlayback(parameters(5.0, true, stamp = stamp)))
        }
        assertNull(control.bufferWait.value)
    }

    @Test
    fun `throttled sources keep loading up to the larger limit`() {
        val control = loadControl(throttled = true).apply { adaptive = true }
        assertTrue(control.shouldContinueLoading(parameters(60.0)))
        assertTrue(control.shouldContinueLoading(parameters(179.9)))
        assertFalse(control.shouldContinueLoading(parameters(180.0)))
    }

    @Test
    fun `paused throttled sources stop loading at 60 seconds`() {
        val throttled = loadControl(throttled = true)
        assertTrue(throttled.shouldContinueLoading(parameters(59.0, playWhenReady = false)))
        assertFalse(throttled.shouldContinueLoading(parameters(60.0, playWhenReady = false)))
        // 恢复播放后照旧攒到大的上限
        assertTrue(throttled.shouldContinueLoading(parameters(60.0)))

        // 普通源暂停时照默认
        val ordinary = loadControl(throttled = false)
        assertTrue(ordinary.shouldContinueLoading(parameters(45.0, playWhenReady = false)))
        assertFalse(ordinary.shouldContinueLoading(parameters(50.0, playWhenReady = false)))
    }

    @Test
    fun `seek preview only loads what the frame needs and counts as ready at once`() {
        val control = loadControl(throttled = true)
        control.previewing = true
        assertTrue(control.shouldContinueLoading(parameters(0.5, playWhenReady = false)))
        assertFalse(control.shouldContinueLoading(parameters(1.0, playWhenReady = false)))
        assertTrue(control.shouldStartPlayback(parameters(0.0, playWhenReady = false)))

        // 预览结束后照旧
        control.previewing = false
        assertTrue(control.shouldContinueLoading(parameters(1.0, playWhenReady = false)))
        assertFalse(control.shouldStartPlayback(parameters(3.0, rebuffering = true)))
    }

    @Test
    fun `seek preview parked on a position buffers like a paused player`() {
        val throttled = loadControl(throttled = true)
        throttled.previewing = true
        throttled.previewParked = true
        assertTrue(throttled.shouldContinueLoading(parameters(30.0, playWhenReady = false)))
        assertFalse(throttled.shouldContinueLoading(parameters(61.0, playWhenReady = false)))
        assertTrue(throttled.shouldStartPlayback(parameters(0.0, playWhenReady = false)))

        val ordinary = loadControl(throttled = false)
        ordinary.previewing = true
        ordinary.previewParked = true
        assertTrue(ordinary.shouldContinueLoading(parameters(30.0, playWhenReady = false)))
        assertFalse(ordinary.shouldContinueLoading(parameters(51.0, playWhenReady = false)))

        // 又挪了一步: 回到只读出画面所需
        ordinary.previewParked = false
        assertFalse(ordinary.shouldContinueLoading(parameters(1.0, playWhenReady = false)))
    }

    @Test
    fun `throttled sources buffer 5 seconds before starting, ordinary ones start at once`() {
        val throttled = loadControl(throttled = true)
        assertFalse(throttled.shouldStartPlayback(parameters(1.5)))
        assertEquals(ThrottledBufferWait(targetMillis = 5_000, stall = 0), throttled.bufferWait.value)
        assertTrue(throttled.shouldStartPlayback(parameters(5.0)))
        assertNull(throttled.bufferWait.value)

        val ordinary = loadControl(throttled = false)
        assertTrue(ordinary.shouldStartPlayback(parameters(1.5)))
        assertNull(ordinary.bufferWait.value)
    }

    @Test
    fun `each stall of the same media waits twice as long, up to 60 seconds`() {
        val throttled = loadControl(throttled = true)
        val waits = mutableListOf<Long>()
        repeat(5) {
            // 一次卡住期间会问很多次, 只算一次
            assertFalse(throttled.shouldStartPlayback(parameters(1.0, rebuffering = true)))
            assertFalse(throttled.shouldStartPlayback(parameters(2.0, rebuffering = true)))
            val wait = throttled.bufferWait.value!!
            assertEquals(it + 1, wait.stall)
            waits += wait.targetMillis
            assertTrue(throttled.shouldStartPlayback(parameters(wait.targetMillis / 1000.0, rebuffering = true)))
        }
        assertEquals(listOf(10_000L, 20_000L, 40_000L, 60_000L, 60_000L), waits)

        // 卡住后照默认 2 秒就播
        val ordinary = loadControl(throttled = false)
        assertTrue(ordinary.shouldStartPlayback(parameters(3.0, rebuffering = true)))
    }

    @Test
    fun `seeking away during a stall ends it, and a new media starts counting again`() {
        val throttled = loadControl(throttled = true)
        assertFalse(throttled.shouldStartPlayback(parameters(1.0, rebuffering = true)))
        // 卡住时拖走了: 按开播的门槛等, 下一次卡住才是第 2 次
        assertFalse(throttled.shouldStartPlayback(parameters(1.0)))
        assertEquals(ThrottledBufferWait(5_000, 0), throttled.bufferWait.value)
        assertTrue(throttled.shouldStartPlayback(parameters(5.0)))
        assertFalse(throttled.shouldStartPlayback(parameters(15.0, rebuffering = true)))
        assertEquals(ThrottledBufferWait(20_000, 2), throttled.bufferWait.value)

        // 换媒体 (准备新媒体时会重设 throttled): 从第 1 次算, 等待提示也清掉
        throttled.throttled = true
        assertNull(throttled.bufferWait.value)
        assertTrue(throttled.shouldStartPlayback(parameters(10.0, rebuffering = true)))

        // 停止后同样从头算
        assertFalse(throttled.shouldStartPlayback(parameters(1.0, rebuffering = true)))
        throttled.onStopped(PlayerId.UNSET)
        assertNull(throttled.bufferWait.value)
        assertTrue(throttled.shouldStartPlayback(parameters(10.0, rebuffering = true)))
    }

    @Test
    fun `playing faster needs fewer seconds of buffer`() {
        val throttled = loadControl(throttled = true)
        val fast = LoadControl.Parameters(
            PlayerId.UNSET, timeline, MediaSource.MediaPeriodId(timeline.getUidOfPeriod(0)),
            0, 2_600_000, 2f, true, false, 0, 0,
        )
        assertTrue(throttled.shouldStartPlayback(fast))
    }

    @Test
    fun `throttled sources get more connections while the buffer is low`() {
        val control = loadControl(throttled = true)
        // 开播 / 跳转后缓冲从零攒起, 一开始就多开
        control.shouldContinueLoading(parameters(0.5))
        assertTrue(control.boosted)
        assertTrue(control.shouldStartPlayback(parameters(5.0)))

        control.shouldContinueLoading(parameters(20.0))
        assertTrue(control.boosted)
        // 回到 60 秒才收回
        control.shouldContinueLoading(parameters(45.0))
        assertTrue(control.boosted)
        control.shouldContinueLoading(parameters(61.0))
        assertFalse(control.boosted)
        control.shouldContinueLoading(parameters(45.0))
        assertFalse(control.boosted)
        // 卡住了
        control.shouldStartPlayback(parameters(40.0, rebuffering = true))
        assertTrue(control.boosted)

        // 换媒体从头算
        control.onStopped(PlayerId.UNSET)
        assertFalse(control.boosted)
        control.onPrepared(PlayerId.UNSET)
        control.shouldContinueLoading(parameters(5.0))
        assertTrue(control.boosted)
    }

    @Test
    fun `ordinary sources never get more connections`() {
        val control = loadControl(throttled = false)
        assertTrue(control.shouldStartPlayback(parameters(1.5)))
        control.shouldContinueLoading(parameters(5.0))
        assertFalse(control.boosted)
    }

    @Test
    fun `ordinary online playback increases recovery only for distinct repeated stalls`() {
        val control = loadControl(false).apply { adaptive = true }
        fun ready(seconds: Double, stamp: Long) = control.shouldStartPlayback(parameters(seconds, true, stamp = stamp))
        assertTrue(control.shouldStartPlayback(parameters(1.0)))
        assertFalse(ready(1.0, 100))
        assertTrue(ready(2.0, 100))
        for ((i, seconds) in listOf(5, 10, 20, 30, 30).withIndex()) {
            val stamp = 1000L * (i + 1)
            repeat(3) { assertFalse(ready(seconds - 0.1, stamp)) }
            assertEquals(ThrottledBufferWait(seconds * 1000L, i + 2), control.bufferWait.value)
            assertTrue(ready(seconds.toDouble(), stamp))
            assertNull(control.bufferWait.value)
        }
        assertTrue(ready(2.0, 100_000))
        assertFalse(ready(2.0, 110_000))
        assertTrue(control.shouldStartPlayback(parameters(1.0)))
        assertNull(control.bufferWait.value)
        assertTrue(ready(2.0, 120_000))
        control.throttled = false
        assertTrue(ready(2.0, 130_000))
        assertTrue(control.shouldStartPlayback(parameters(2.0, true, stamp = 140_000, liveOffset = 5_000_000)))
        assertFalse(control.boosted)
    }
}
