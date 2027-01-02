/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.tvremote

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException
import me.him188.ani.app.domain.media.selector.LanSourceWait
import me.him188.ani.datasources.api.EpisodeSort
import me.him188.ani.datasources.api.source.MediaFetchRequest
import me.him188.ani.utils.io.SystemPaths
import me.him188.ani.utils.io.createTempDirectory
import me.him188.ani.utils.io.deleteRecursively
import me.him188.ani.utils.io.resolve
import me.him188.ani.utils.io.writeBytes
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.concurrent.Volatile

/** 配对一次互相记住 ([TvPeers]): 几台设备各有自己的 [TvRemoteLink] 与答的那一头, 之间的请求走假的局域网 */
class TvPeersTest {
    private val dir = SystemPaths.createTempDirectory("tv-peers-test")
    private val failures = MutableStateFlow<List<Throwable>>(emptyList())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, failure ->
        failures.update { it + failure }
    })
    private val devices = mutableListOf<Device>()
    private val clients = TvRemoteTestClients()

    @AfterTest
    fun cleanup() {
        // 等后台写文件的停下再删目录: 还开着的文件在 Windows 上删不掉
        runBlocking {
            scope.coroutineContext.job.cancelAndJoin()
            clients.close()
        }
        dir.deleteRecursively()
        LanSourceWait.reset()
        assertEquals(emptyList(), failures.value, "Unexpected background device failure")
    }

    /**
     * @param remembers 手机与平板为 true, 电视为 false
     * @param shares 给不给下好的视频: 安卓手机与平板为 true
     */
    private inner class Device(val name: String, private val remembers: Boolean = true, var shares: Boolean = false) {
        val host = "10.0.0.${devices.size + 2}"
        var token = "token-$name"
        val root get() = "http://$host:8792/$token/"
        @Volatile var online = true
        @Volatile var offlineRemovalAttempt: CompletableDeferred<Unit>? = null

        suspend fun offlineUntilRemovalAttempt(remove: suspend () -> Unit) {
            val attempted = CompletableDeferred<Unit>()
            online = false
            offlineRemovalAttempt = attempted
            try {
                remove()
                attempted.await()
            } finally {
                online = true
                offlineRemovalAttempt = null
            }
        }

        /** 回不回答身份查询 (连上后靠它问来编号) */
        var tellsId = true

        /** 给别的设备连的服务起来了没有 */
        var serving = true
        private val me = object : TvRemoteSelf {
            override val id = "id-${this@Device.name}"
            override val name = this@Device.name
            override suspend fun root() = this@Device.root.takeIf { serving }
            override val sharesDownloads get() = shares
        }
        val link = newLink()
        val responder = TvPeerResponder({ link }, { remembers })

        /** 同一台设备上重新打开应用 (存着的文件照旧) */
        fun newLink() = TvRemoteLink(
            dir.resolve("$name.json"), dir.resolve("$name-known.json"), dir.resolve("$name-prefs.json"), scope,
            self = { me.takeIf { remembers } },
            newClient = { clients.create(MockEngine { request -> answer(request) }) },
        )

        init {
            devices += this
        }

        suspend fun respond(request: HttpRequestData): String? = when (request.url.encodedPath.substringAfterLast("/$token/")) {
            "/${TvRemoteDiscoveryProtocol.PATH_WHOAMI}" -> if (tellsId) """{"app":"izuko","id":"$id"}""" else null
            TvRemoteConsole.PATH_NOTICE -> responder.stateOf { request.url.parameters[it] }
                .let { if (it == null) """{"seq":0}""" else """{"seq":0,"peer":"$it"}""" }

            TvPeers.PATH -> responder.answer((request.body as FormDataContent).formData[TV_SYNC_FIELD]).toString()
            TvDownloads.PATH -> if (shares) TvDownloads.json.encodeToString(TvDownloads.serializer(), TvDownloads("files", emptyList())) else null
            else -> null
        }

        /** 能从哪些设备播它们下好的视频: 设备名 → 图标 */
        suspend fun sources() = link.downloadSources().first().associate { it.source.info.displayName to it.source.info.iconResourceId }

        suspend fun fetchFrom(device: Device) = link.downloadSources().first()
            .single { it.source.info.displayName == device.name }.source
            .fetch(MediaFetchRequest("1", "1", subjectNames = listOf("Example"), episodeSort = EpisodeSort(1), episodeName = "")).results.toList()

        fun knows() = link.known.value.associate { it.name to it.syncOnly }
        val id get() = "id-$name"
    }

    private suspend fun MockRequestHandleScope.answer(request: HttpRequestData): HttpResponseData {
        val device = devices.first { it.host == request.url.host }
        if (!device.online) {
            if (request.url.encodedPath.endsWith(TvPeers.PATH)) device.offlineRemovalAttempt?.complete(Unit)
            throw IOException("unreachable")
        }
        val body = device.respond(request)
        return if (body == null) respond("", HttpStatusCode.NotFound) else respond(body)
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(20_000) { block() } }

    private suspend fun Device.untilKnows(expected: Map<String, Boolean>) {
        link.known.first { list -> list.associate { it.name to it.syncOnly } == expected }
    }

    @Test
    fun `saved download sharers can be checked by an immediate startup scope`() = test {
        val root = "http://10.0.0.9:8792/startup-tablet/"
        val prefs = dir.resolve("immediate-prefs.json")
        prefs.writeBytes("""{"sharers":[{"root":"$root","name":"tablet","tvId":"id-tablet","syncOnly":true}]}""".encodeToByteArray())
        val failures = MutableStateFlow<List<Throwable>>(emptyList())
        val checked = CompletableDeferred<Boolean>()
        val job = SupervisorJob()
        val immediate = CoroutineScope(
            job + Dispatchers.Unconfined + CoroutineExceptionHandler { _, failure ->
                failures.update { it + failure }
                checked.complete(false)
            },
        )
        val requests = MutableStateFlow<List<String>>(emptyList())
        val mockClients = TvRemoteTestClients()
        try {
            val link = TvRemoteLink(
                dir.resolve("immediate-target.json"), dir.resolve("immediate-known.json"), prefs, immediate,
                self = { null },
                newClient = {
                    mockClients.create(
                        MockEngine { request ->
                            requests.update { it + request.url.toString() }
                            checked.complete(true)
                            respond("""{"app":"izuko","id":"id-tablet"}""")
                        },
                    )
                },
            )
            withTimeout(10_000) {
                assertTrue(checked.await(), failures.value.joinToString())
                link.loaded.first { it }
                // appState 的 WhileSubscribed 共享协程常驻; 文件读取与存在检查那一支须已全部结束.
                while (job.children.count() > 1) delay(1)
            }
            assertEquals(emptyList(), failures.value)
            assertEquals(listOf("tablet"), link.sharers.value.map { it.name })
            assertEquals(listOf("http://10.0.0.9:8792/${TvRemoteDiscoveryProtocol.PATH_WHOAMI}"), requests.value)
            assertEquals(root, link.console(root).root)
            assertEquals(false, link.localNetworkDenied.value)
        } finally {
            job.cancelAndJoin()
            mockClients.close()
        }
    }

    @Test
    fun `pairing on one side makes both remember each other`() = test {
        val phone = Device("phone")
        val tablet = Device("tablet")
        phone.link.addSyncOnly(tablet.root, "tablet", tablet.id)
        assertEquals(true, phone.link.meet(tablet.root))
        assertEquals(mapOf("phone" to true), tablet.knows())
        assertEquals(phone.root, tablet.link.known.value.single().root)
        // 反过来也认得, 不会再多一条
        assertEquals(true, tablet.link.meet(phone.root))
        assertEquals(true, phone.link.meet(tablet.root))
        assertEquals(mapOf("tablet" to true), phone.knows())
        assertEquals(1, tablet.link.known.value.size)
        assertNull(tablet.link.target.value)
    }

    @Test
    fun `a device that is controlled stays controllable when the other side introduces itself first`() = test {
        val phone = Device("phone")
        val tablet = Device("tablet")
        tablet.tellsId = false
        phone.link.connect(tablet.root, "tablet")
        // 平板先来: 手机还没有它的编号
        tablet.link.addSyncOnly(phone.root, "phone", phone.id)
        assertEquals(true, tablet.link.meet(phone.root))
        assertEquals(mapOf("tablet" to false), phone.knows())
        assertEquals(tablet.id, phone.link.known.value.single().tvId)
        assertEquals(tablet.root, phone.link.target.value?.root)
    }

    @Test
    fun `a device that was not reachable itself yet is remembered while it stays connected`() = test {
        val phone = Device("phone")
        val tablet = Device("tablet")
        phone.serving = false
        phone.link.connect(tablet.root, "tablet")
        assertEquals(true, phone.link.meet(tablet.root))
        assertEquals(emptyMap(), tablet.knows())
        phone.serving = true
        val watching = scope.launch { phone.link.appState.collect {} }
        tablet.untilKnows(mapOf("phone" to true))
        watching.cancel()
    }

    @Test
    fun `a TV plays the downloads of a tablet that connects to it without listing it`() = test {
        val tablet = Device("tablet", shares = true)
        val tv = Device("tv", remembers = false)
        tablet.link.connect(tv.root, tv.name)
        assertEquals(true, tablet.link.meet(tv.root))
        assertEquals(mapOf<String, String?>("tablet" to TvDownloadsMediaSource.TOUCH_ICON_RESOURCE_ID), tv.sources())
        assertEquals(tablet.root, tv.link.downloadsConsole(tablet.id)?.root)
        assertEquals(mapOf<String, String?>("tv" to TvDownloadsMediaSource.ICON_RESOURCE_ID), tablet.sources())
        // 同步与界面看的是绑定过的: 那里没有它
        assertEquals(emptyMap(), tv.knows())
        // 重新打开应用以后还在
        val reopened = tv.newLink()
        assertEquals(listOf("tablet"), reopened.downloadSources().first().map { it.source.info.displayName })
        // 平板上删掉电视, 电视也不再从它那里播
        tablet.link.forget(tv.root)
        tv.link.sharers.first { it.isEmpty() }
        assertEquals(emptyMap(), tv.sources())
    }

    @Test
    fun `devices that already remember each other learn about the downloads later`() = test {
        val phone = Device("phone")
        val tablet = Device("tablet")
        phone.link.addSyncOnly(tablet.root, "tablet", tablet.id)
        phone.link.meet(tablet.root)
        assertEquals(emptyMap(), tablet.sources())
        phone.shares = true
        assertEquals(true, phone.link.meet(tablet.root))
        assertEquals(setOf("phone"), tablet.sources().keys)
        assertEquals(mapOf("phone" to true), tablet.knows())
        // 平板上删掉手机, 数据源跟着没
        tablet.link.forget(phone.root)
        assertEquals(emptyMap(), tablet.sources())
    }

    @Test
    fun `a TV forgets an address that no longer works and gets the new one next time`() = test {
        val tablet = Device("tablet", shares = true)
        val tv = Device("tv", remembers = false)
        tablet.link.connect(tv.root, tv.name)
        tablet.link.meet(tv.root)
        assertEquals(emptyList(), tv.fetchFrom(tablet))
        assertEquals(setOf("tablet"), tv.sources().keys)
        tablet.token = "token-new"
        assertEquals(emptyList(), tv.fetchFrom(tablet))
        assertEquals(emptyMap(), tv.sources())
        assertEquals(true, tablet.link.meet(tv.root))
        assertEquals(tablet.root, tv.link.downloadsConsole(tablet.id)?.root)
    }

    @Test
    fun `resetting the address of a TV forgets the devices that came to it`() = test {
        val tablet = Device("tablet", shares = true)
        val tv = Device("tv", remembers = false)
        tablet.link.connect(tv.root, tv.name)
        tablet.link.meet(tv.root)
        tv.responder.onAddressReset()
        assertEquals(emptyMap(), tv.sources())
        // 平板上列着的设备不受自己换地址影响
        val phone = Device("phone", shares = true)
        phone.link.addSyncOnly(tablet.root, "tablet", tablet.id)
        phone.link.meet(tablet.root)
        tablet.responder.onAddressReset()
        assertEquals(true, "phone" in tablet.sources())
    }

    @Test
    fun `a tablet that went away is not waited for until it comes back`() = test {
        val tablet = Device("tablet", shares = true)
        val tv = Device("tv", remembers = false)
        val source = TvDownloadedMedia.sourceIdOf(tablet.id)
        tablet.link.connect(tv.root, tv.name)
        tablet.link.meet(tv.root)
        assertEquals(false, LanSourceWait.isAway(source))
        tablet.online = false
        // 刚来过: 当它在, 直接问, 问不到就知道不在了
        assertFailsWith<IOException> { tv.fetchFrom(tablet) }
        assertEquals(true, LanSourceWait.isAway(source))
        tablet.online = true
        tablet.link.meet(tv.root)
        assertEquals(false, LanSourceWait.isAway(source))
        assertEquals(emptyList(), tv.fetchFrom(tablet))
    }

    @Test
    fun `TVs neither list phones nor get their address`() = test {
        val phone = Device("phone")
        val tv = Device("tv", remembers = false)
        phone.link.connect(tv.root, tv.name)
        assertEquals(true, phone.link.meet(tv.root))
        assertEquals(emptyMap(), tv.knows())
        assertEquals(emptyMap(), tv.sources())
        phone.link.forget(tv.root)
        assertEquals(emptyMap(), phone.knows())
    }

    @Test
    fun `removing on either side removes both`() = test {
        val phone = Device("phone")
        val tablet = Device("tablet")
        phone.link.connect(tablet.root, "tablet")
        phone.link.known.first { it.single().tvId == tablet.id }
        phone.link.meet(tablet.root)
        tablet.link.forget(phone.root)
        phone.untilKnows(emptyMap())
        assertNull(phone.link.target.value)
    }

    @Test
    fun `a device that was offline is removed the next time it comes`() = test {
        val phone = Device("phone")
        val tablet = Device("tablet")
        phone.link.addSyncOnly(tablet.root, "tablet", tablet.id)
        phone.link.meet(tablet.root)
        phone.offlineUntilRemovalAttempt { tablet.link.forget(phone.root) }
        assertEquals(mapOf("tablet" to true), phone.knows())
        assertEquals(false, phone.link.meet(tablet.root))
        assertEquals(emptyMap(), phone.knows())
        assertEquals(emptyMap(), tablet.knows())
    }

    @Test
    fun `pairing again after a removal works from both sides`() = test {
        val phone = Device("phone")
        val tablet = Device("tablet")
        phone.link.addSyncOnly(tablet.root, "tablet", tablet.id)
        phone.link.meet(tablet.root)
        phone.offlineUntilRemovalAttempt { tablet.link.forget(phone.root) }
        // 手机还没来过, 用户在手机上又连了一次: 平板上删过它的不算数
        phone.link.addSyncOnly(tablet.root, "tablet", tablet.id)
        assertEquals(true, phone.link.meet(tablet.root))
        assertEquals(mapOf("phone" to true), tablet.knows())
        // 删的那一边自己连回去
        tablet.link.forget(phone.root)
        phone.untilKnows(emptyMap())
        tablet.link.addSyncOnly(phone.root, "phone", phone.id)
        assertEquals(true, tablet.link.meet(phone.root))
        assertEquals(mapOf("tablet" to true), phone.knows())
        assertEquals(true, phone.link.meet(tablet.root))
    }

    @Test
    fun `an unreadable or incomplete introduction is refused`() = test {
        val tablet = Device("tablet")
        val responder = TvPeerResponder({ tablet.link }, { true })
        val bad = listOf(null, "{", """{"id":""}""", """{"id":"x","root":"http://10.0.0.9/"}""", """{"id":"x","root":"https://example.com:1/a/b/"}""")
        for (data in bad) assertEquals("""{"ok":false}""", responder.answer(data).toString(), data)
        assertEquals(emptyMap(), tablet.knows())
        assertNull(responder.stateOf { null })
        assertNull(TvPeerResponder({ tablet.link }, { false }).stateOf { if (it == TvPeers.PARAM_PEER) "id-phone" else null })
    }
}
