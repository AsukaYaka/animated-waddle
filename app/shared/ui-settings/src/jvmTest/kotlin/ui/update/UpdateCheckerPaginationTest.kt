// SPDX-License-Identifier: AGPL-3.0-only
package me.him188.ani.app.ui.update

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import me.him188.ani.app.data.network.protocol.ReleaseClass
import me.him188.ani.utils.ktor.asScopedHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals

class UpdateCheckerPaginationTest {
    @Test
    fun stableReleaseBehindMoreThanTwentyPrereleasesIsStillFound() = runTest {
        val pages = mutableListOf<String>()
        val engine = MockEngine { request ->
            assertEquals("api.github.com", request.url.host)
            assertEquals("100", request.url.parameters["per_page"])
            val page = requireNotNull(request.url.parameters["page"])
            pages += page
            if (page == "1") {
                val releases = (1..21).joinToString(",") {
                    """{"tag_name":"v1.1.0-beta.$it","prerelease":true}"""
                }
                respond("[$releases]", headers = headersOf(HttpHeaders.Link, "<https://api.github.com/releases?page=2>; rel=\"next\""))
            } else {
                val name = "animated-1.0.7-legacy-universal.apk"
                val digest = "a".repeat(64)
                respond("""[{"tag_name":"v1.0.7","body":"<!-- animated-android-version-code: 29980801 -->","assets":[{"name":"$name","browser_download_url":"https://example.test/$name","digest":"sha256:$digest"}]}]""")
            }
        }
        val checker = UpdateChecker(HttpClient(engine) { install(HttpTimeout) }.asScopedHttpClient()) { listOf(it) }
        assertEquals("1.0.7", checker.checkLatestVersion(ReleaseClass.STABLE, "1.0.6")?.name)
        assertEquals(listOf("1", "2"), pages)
    }

    @Test
    fun emptySuccessfulListDoesNotRequestAnotherPage() = runTest {
        var requests = 0
        val checker = UpdateChecker(HttpClient(MockEngine {
            requests++
            respond("[]")
        }) { install(HttpTimeout) }.asScopedHttpClient()) { listOf(it) }
        assertEquals(null, checker.checkLatestVersion(ReleaseClass.STABLE, "1.0.6"))
        assertEquals(1, requests)
    }
}
