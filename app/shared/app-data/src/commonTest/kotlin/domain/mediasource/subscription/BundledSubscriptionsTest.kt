/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.mediasource.subscription

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.him188.ani.app.data.persistent.MemoryDataStore
import me.him188.ani.app.data.repository.media.MediaSourceSubscriptionRepository
import me.him188.ani.app.data.repository.media.MediaSourceSubscriptionsSaveData
import kotlin.test.Test
import kotlin.test.assertEquals

class BundledSubscriptionsTest {
    private val bt = "https://sub.creamycake.org/v1/bt1.json"
    private val retired = BundledSubscriptions.retiredUrls.single()
    private val bundled = "https://raw.githubusercontent.com/weixianweide/sources/main/subscription.json"
    private val animated = "https://raw.githubusercontent.com/AsukaYaka/Animated-subs/dist/v1/animated.json"
    private val rules = "https://raw.githubusercontent.com/AsukaYaka/Animated-subs/dist/v1/cycani.json"

    private val marks = mutableSetOf<String>()

    private fun repository(vararg urls: String) = MediaSourceSubscriptionRepository(
        MemoryDataStore(
            MediaSourceSubscriptionsSaveData(urls.mapIndexed { i, url -> MediaSourceSubscription("s$i", url) }, version = 1),
        ),
    )

    private suspend fun reconcile(repository: MediaSourceSubscriptionRepository) =
        BundledSubscriptions.reconcile(repository, { it in marks }, { marks += it })

    private suspend fun MediaSourceSubscriptionRepository.urls() = flow.first().map { it.url }

    @Test
    fun `new installs get upstream defaults without the retired subscription - plus bundled feeds`() {
        val upstream = listOf(MediaSourceSubscription("a", bt), MediaSourceSubscription("b", retired))
        assertEquals(listOf(bt, bundled, animated, rules), BundledSubscriptions.withDefaults(upstream).map { it.url })
        assertEquals(listOf(bt, bundled, animated, rules), MediaSourceSubscriptionsSaveData.Default.list.map { it.url })
    }

    /**
     * 升级前就已经添加了 (当时还是默认的) 订阅: 保留它和它带来的全部数据源, 只补上自带的.
     * 删掉它等于把用户正用着的几十个数据源一起删了.
     */
    @Test
    fun `existing users keep the retired subscription and get bundled feeds`() = runTest {
        val repository = repository(bt, retired)
        reconcile(repository)
        assertEquals(listOf(bt, retired, bundled, animated, rules), repository.urls())
    }

    @Test
    fun `a bundled subscription the user deleted is not added back`() = runTest {
        val repository = repository(bt)
        reconcile(repository)
        repository.remove(repository.flow.first().single { it.url == bundled })
        reconcile(repository)
        assertEquals(listOf(bt, animated, rules), repository.urls())
    }

    @Test
    fun `upgrade adds only the new subscription once and respects later removal`() = runTest {
        marks += "bundledSubscription:$bundled"
        val repository = repository(bt)
        reconcile(repository)
        assertEquals(listOf(bt, animated, rules), repository.urls())
        repository.remove(repository.flow.first().single { it.url == animated })
        repository.remove(repository.flow.first().single { it.url == rules })
        reconcile(repository)
        assertEquals(listOf(bt), repository.urls())
    }

    @Test
    fun `existing Animated entries are preserved without duplicates`() = runTest {
        val repository = repository(animated)
        val original = repository.flow.first().single()
        assertEquals(listOf(animated, bundled, rules), BundledSubscriptions.withDefaults(listOf(original)).map { it.url })
        reconcile(repository)
        assertEquals(listOf(animated, bundled, rules), repository.urls())
        assertEquals(original, repository.flow.first().first())
    }

    @Test
    fun `existing rules subscription is kept once and manual removal is respected`() = runTest {
        val repository = repository(bt, rules)
        val original = repository.flow.first().last()
        reconcile(repository)
        assertEquals(listOf(bt, rules, bundled, animated), repository.urls())
        assertEquals(original, repository.flow.first().single { it.url == rules })

        repository.remove(repository.flow.first().single { it.url == rules })
        reconcile(repository)
        assertEquals(listOf(bt, bundled, animated), repository.urls())
    }
}
