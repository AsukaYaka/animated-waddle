/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.remote

import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.him188.ani.app.data.models.danmaku.DanmakuRegexFilter
import me.him188.ani.app.data.models.preference.MediaSourceProxySettings
import me.him188.ani.app.data.models.preference.PikPakConfig
import me.him188.ani.app.data.models.preference.ProxyAuthorization
import me.him188.ani.app.data.models.preference.ProxyConfig
import me.him188.ani.app.data.models.preference.ProxySettings
import me.him188.ani.app.data.persistent.MemoryDataStore
import me.him188.ani.app.data.repository.player.DanmakuRegexFilterRepository
import me.him188.ani.app.data.repository.player.DanmakuRegexFilterRepositoryImpl
import me.him188.ani.app.data.repository.user.PreferencesRepositoryImpl
import me.him188.ani.app.data.repository.user.SettingsBackupCodec
import me.him188.ani.app.data.repository.user.SettingsRepository
import me.him188.ani.app.data.repository.user.TokenRepository
import me.him188.ani.app.data.repository.user.TokenSave
import me.him188.ani.app.ui.foundation.lan.LanHttpRequest
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 普通备份和 Web 导入导出的设备凭据边界。 */
class RemoteSettingsBackupTest {
    private class Repos {
        val settings: SettingsRepository = PreferencesRepositoryImpl(MemoryDataStore(mutablePreferencesOf()))
        val filters: DanmakuRegexFilterRepository = DanmakuRegexFilterRepositoryImpl(MemoryDataStore(emptyList()))
        val tokens = TokenRepository(MemoryDataStore(TokenSave.Initial))
        val codec = SettingsBackupCodec(settings, filters)
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val token = json.decodeFromString(
        TokenSave.serializer(),
        """{"refreshToken":"r-token","accessTokens":{"bangumiAccessToken":"b-token","aniAccessToken":"","expiresAtMillis":1790000000000},"loginFlowVersion":1}""",
    )

    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun `old backups cannot replace local credentials`() = runBlocking {
        val repos = Repos()
        repos.settings.debugSettings.update { copy(devBuildGitHubToken = "local-token") }
        val fields = json.parseToJsonElement(repos.codec.export()).jsonObject
        val old = JsonObject(
            fields + mapOf(
                "tokenStore" to json.encodeToJsonElement(TokenSave.serializer(), token),
                "debugSettings" to JsonObject(mapOf("enabled" to JsonPrimitive(true), "devBuildGitHubToken" to JsonPrimitive("old-token"))),
            ),
        )
        repos.codec.restore(old.toString())
        assertTrue(repos.settings.debugSettings.flow.first().enabled)
        assertEquals("local-token", repos.settings.debugSettings.flow.first().devBuildGitHubToken)
        assertEquals(TokenSave.Initial, repos.tokens.getTokenSaveSnapshot())
    }

    @Test
    fun `export then restore brings the settings back`() = runBlocking {
        val source = Repos()
        source.settings.danmakuEnabled.set(false)
        source.settings.anitorrentConfig.update { copy(extraTrackers = "udp://a.example:1337/announce") }
        source.settings.torrentPeerConfig.update { copy(ipBlackList = listOf("1.2.3.4")) }
        source.settings.pikpakConfig.set(PikPakConfig(enabled = true, username = "me@example.com", password = "secret"))
        source.filters.add(DanmakuRegexFilter(id = "1", name = "", regex = "剧透", enabled = true))
        source.tokens.restoreFromTokenSave(token)
        source.settings.debugSettings.update { copy(devBuildGitHubToken = "github-token") }
        source.settings.proxySettings.set(
            ProxySettings(MediaSourceProxySettings(customConfig = ProxyConfig(authorization = ProxyAuthorization("user", "proxy-password")))),
        )
        val exported = source.codec.export()
        for (value in listOf("github-token", "r-token", "b-token", "proxy-password")) {
            assertFalse(value in exported)
        }
        // PikPak 账号不出备份
        assertFalse(exported.contains("secret"))
        assertFalse(exported.contains("me@example.com"))

        val target = Repos()
        target.tokens.restoreFromTokenSave(token)
        target.settings.pikpakConfig.set(PikPakConfig(username = "kept"))
        target.codec.restore(exported)

        assertFalse(target.settings.danmakuEnabled.flow.first())
        assertEquals("udp://a.example:1337/announce", target.settings.anitorrentConfig.flow.first().extraTrackers)
        assertEquals(listOf("1.2.3.4"), target.settings.torrentPeerConfig.flow.first().ipBlackList)
        assertEquals(listOf("剧透"), target.filters.flow.first().map { it.regex })
        assertEquals(token, target.tokens.getTokenSaveSnapshot())
        // 导入不动 PikPak 账号
        assertEquals("kept", target.settings.pikpakConfig.flow.first().username)
    }

    @Test
    fun `content that is not a backup writes nothing`() = runBlocking {
        val repos = Repos()
        for (bad in listOf("", "not json", "[]", """{"format":"izuko-tv-profile","collections":[]}""")) {
            assertFailsWith<IllegalArgumentException> { repos.codec.restore(bad) }
        }
        assertTrue(repos.settings.danmakuEnabled.flow.first())
    }

    @Test
    fun `console exports a file and imports it back`() {
        val repos = Repos()
        startKoin {
            modules(
                module {
                    single { repos.settings }
                    single { repos.filters }
                    single { repos.tokens }
                },
            )
        }
        runBlocking { repos.settings.danmakuEnabled.set(false) }

        val exported = RemoteSettingsBackup.handle(LanHttpRequest("GET", RemoteSettingsBackup.EXPORT_PATH, "", ByteArray(0)))!!
        assertTrue(exported["ok"]!!.jsonPrimitive.boolean)
        val content = exported["content"]!!.jsonPrimitive.content

        runBlocking { repos.settings.danmakuEnabled.set(true) }
        // 记事本存的文件可能带 BOM
        val imported = RemoteSettingsBackup.handle(
            LanHttpRequest("POST", RemoteSettingsBackup.IMPORT_PATH, "", ("\uFEFF" + content + "\n").encodeToByteArray()),
        )!!
        assertTrue(imported["ok"]!!.jsonPrimitive.boolean, imported.toString())
        assertFalse(runBlocking { repos.settings.danmakuEnabled.flow.first() })

        val rejected = RemoteSettingsBackup.handle(
            LanHttpRequest("POST", RemoteSettingsBackup.IMPORT_PATH, "", "{}".encodeToByteArray()),
        )!!
        assertFalse(rejected["ok"]!!.jsonPrimitive.boolean)

        // 只有导入接口放宽请求体上限
        assertEquals(4L * 1024 * 1024, RemoteSettingsBackup.maxBodyBytes(RemoteSettingsBackup.IMPORT_PATH))
        assertNull(RemoteSettingsBackup.maxBodyBytes(RemoteSettingsBackup.EXPORT_PATH))
        assertNull(RemoteSettingsBackup.maxBodyBytes("api/settings/form/save"))
    }
}
