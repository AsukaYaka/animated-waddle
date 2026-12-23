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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CiUpdateCheckerNetworkTest {
    private val runId = 51344252951L
    private val version = "1.0.1-alpha20261224.0051344252951"
    private val name = "animated-release-$version-legacy-arm64-v8a.apk"
    private val sha = "04bd5b7682a63386bad343eb314af3e66eeea044"

    @Test
    fun `successful workflow query selects supported artifact through the mirror`() = runTest {
        val requested = mutableListOf<String>()
        val engine = MockEngine { request ->
            requested += request.url.toString()
            when {
                request.url.host == "api.github.com" -> respondError(HttpStatusCode.ServiceUnavailable)
                request.url.encodedPath.endsWith("/runs") -> {
                    assertEquals("main", request.url.parameters["branch"])
                    assertEquals("success", request.url.parameters["status"])
                    assertEquals("Bearer token", request.headers[HttpHeaders.Authorization])
                    respond("""{"workflow_runs":[{"id":$runId,"head_sha":"$sha","created_at":"2026-12-23T13:30:10Z"}]}""")
                }
                request.url.encodedPath.endsWith("/artifacts") -> respond(
                    """{"artifacts":[{"name":"$name","archive_download_url":"https://api.github.com/repos/AsukaYaka/animated-waddle/actions/artifacts/10/zip","expired":false,"digest":"sha256:abc"}]}"""
                )
                request.url.encodedPath.endsWith("/commits/$sha") -> respond("""{"commit":{"message":"Fix CI"}}""")
                else -> respondError(HttpStatusCode.NotFound)
            }
        }
        val checker = CiUpdateChecker(
            HttpClient(engine) { install(HttpTimeout) }.asScopedHttpClient(),
            mirrorSources = { listOf(it, "https://gh-proxy.org/$it") },
            token = { "token" },
            repository = "AsukaYaka/animated-waddle",
            supportedAbis = listOf("arm64-v8a"),
        )
        val result = checker.checkLatestVersion("1.0.1-alpha20261223.000000000051")!!
        assertEquals(version, result.name)
        assertEquals("sha256:abc", result.sha256ByFileName["$name.zip"])
        assertTrue(result.downloadUrlAlternatives.single().contains("actions/artifacts/10/zip"))
        assertEquals(4, requested.size)
        assertTrue(requested.all { it.startsWith("https://gh-proxy.org/") })
    }

    @Test
    fun `latest CI equal to installed version is not offered`() = runTest {
        val engine = MockEngine { request ->
            when {
                request.url.encodedPath.endsWith("/runs") -> respond("""{"workflow_runs":[{"id":$runId,"head_sha":"$sha"}]}""")
                else -> respond("""{"artifacts":[{"name":"$name","archive_download_url":"https://api.github.com/a/10/zip","digest":null}]}""")
            }
        }
        val checker = CiUpdateChecker(
            HttpClient(engine).asScopedHttpClient(), { listOf(it) }, { "" },
            supportedAbis = listOf("arm64-v8a"),
        )
        assertNull(checker.checkLatestVersion(version))
    }
}
