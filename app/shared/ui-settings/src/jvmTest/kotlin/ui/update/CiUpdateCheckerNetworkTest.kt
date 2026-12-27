// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.app.ui.update

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import me.him188.ani.utils.ktor.asScopedHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CiUpdateCheckerNetworkTest {
    private val runId = 51344252951L
    private val version = "1.0.1-alpha20261224.0051344252951"
    private val name = "animated-release-$version-legacy-arm64-v8a.apk"
    private val sha = "04bd5b7682a63386bad343eb314af3e66eeea044"
    private val digest = "ab".repeat(32)
    private val repo = "AsukaYaka/animated-waddle"
    private val archive = "https://api.github.com/repos/$repo/actions/artifacts/10/zip"
    private val requested = mutableListOf<String>()

    private fun checker(
        source: String = archive,
        checksum: String = "sha256:$digest",
        unavailable: Boolean = false,
    ): CiUpdateChecker {
        val engine = MockEngine { request ->
            requested += request.url.toString()
            assertEquals("api.github.com", request.url.host)
            assertEquals("Bearer token", request.headers[HttpHeaders.Authorization])
            when {
                unavailable -> respondError(HttpStatusCode.ServiceUnavailable)
                request.url.encodedPath.endsWith("/runs") -> {
                    assertEquals("main", request.url.parameters["branch"])
                    assertEquals("push", request.url.parameters["event"])
                    assertEquals("success", request.url.parameters["status"])
                    respond("""{"workflow_runs":[{"id":$runId,"head_sha":"$sha","created_at":"2026-12-23T13:30:10Z"}]}""")
                }
                request.url.encodedPath.endsWith("/artifacts") -> respond(
                    """{"artifacts":[{"name":"$name","archive_download_url":"$source","expired":false,"digest":"$checksum"}]}""",
                )
                request.url.encodedPath.endsWith("/commits/$sha") -> respond("""{"commit":{"message":"Fix CI"}}""")
                else -> respondError(HttpStatusCode.NotFound)
            }
        }
        return CiUpdateChecker(
            HttpClient(engine) { install(HttpTimeout) }.asScopedHttpClient(),
            token = { "token" }, repository = repo, supportedAbis = listOf("arm64-v8a"),
        )
    }

    @Test
    fun `successful workflow query selects the supported artifact directly`() = runTest {
        val result = checker().checkLatestVersion("1.0.1-alpha20261223.000000000051")!!
        assertEquals(version, result.name)
        assertEquals(digest, result.sha256ByFileName["$name.zip"])
        assertTrue(result.downloadUrlAlternatives.single().startsWith("$archive?"))
        assertEquals(3, requested.size)
        assertTrue(requested.all { it.startsWith("https://api.github.com/repos/$repo/") })
    }

    @Test
    fun `API failure never falls back to a mirror`() = runTest {
        assertFails { checker(unavailable = true).checkLatestVersion("1.0.0") }
        assertEquals(1, requested.size)
        assertTrue(requested.single().startsWith("https://api.github.com/"))
    }

    @Test
    fun `foreign archives or invalid digests are rejected`() = runTest {
        for (url in listOf("https://mirror.test/$archive", archive.replace("https:", "http:"), archive.replace(repo, "other/repo"))) {
            assertFails { checker(source = url).checkLatestVersion("1.0.0") }
        }
        for (value in listOf("", "sha256:abc", "sha1:$digest", "sha256:${"z".repeat(64)}")) {
            assertFails { checker(checksum = value).checkLatestVersion("1.0.0") }
        }
    }

    @Test
    fun `latest CI equal to installed version is not offered`() = runTest {
        assertNull(checker().checkLatestVersion(version))
        assertEquals(2, requested.size)
    }
}
