// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.app.ui.update

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import me.him188.ani.app.tools.update.DefaultFileDownloader
import me.him188.ani.app.tools.update.DownloadPackage
import me.him188.ani.app.tools.update.FileDownloaderState
import me.him188.ani.utils.io.SystemPaths
import me.him188.ani.utils.io.createDirectories
import me.him188.ani.utils.io.createTempDirectory
import me.him188.ani.utils.io.deleteRecursively
import me.him188.ani.utils.io.exists
import me.him188.ani.utils.io.readBytes
import me.him188.ani.utils.io.resolve
import me.him188.ani.utils.io.writeBytes
import me.him188.ani.utils.ktor.asScopedHttpClient
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class UpdateIntegrityTest {
    private val repository = "AsukaYaka/animated-waddle"
    private val name = "animated-release-1.0.4-alpha20261225.005134425295-legacy-arm64-v8a"
    private val api = "https://api.github.com/repos/$repository/actions/artifacts/42/zip"
    private val bytes = byteArrayOf(80, 75, 3, 4, 42)
    private val zip = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use {
            it.putNextEntry(ZipEntry("$name.apk"))
            it.write(bytes)
            it.closeEntry()
        }
    }.toByteArray()

    private fun digest(data: ByteArray) = MessageDigest.getInstance("SHA-256").digest(data).toHexString()

    @Test
    fun `APK without a trusted digest never probes mirrors or reuses a cache`() = runTest {
        var requests = 0
        val client = HttpClient(MockEngine { requests++; respond(bytes) }) { install(HttpTimeout) }
        val dir = SystemPaths.createTempDirectory("apk-integrity")
        try {
            dir.resolve("file.apk").writeBytes(bytes)
            for (value in listOf(null, "abc", "z".repeat(64))) {
                val pkg = DownloadPackage("file.apk", listOf("https://example.org/file.apk"), value)
                val downloader = DefaultFileDownloader(client.asScopedHttpClient())
                assertFails { downloader.download(listOf(pkg), dir) }
                assertIs<FileDownloaderState.Failed>(downloader.state.value)
            }
            assertEquals(0, requests)
        } finally {
            client.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `CI authenticates the API only and replaces a stale extracted APK`() = runTest {
        var calls = 0
        val client = HttpClient(MockEngine { request ->
            calls++
            when (request.url.host) {
                "api.github.com" -> {
                    assertEquals(api, request.url.toString())
                    assertEquals("Bearer test", request.headers[HttpHeaders.Authorization])
                    respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://storage.example/temporary"))
                }
                "storage.example" -> {
                    assertNull(request.headers[HttpHeaders.Authorization])
                    respond(zip)
                }
                else -> error("Unexpected request")
            }
        }) {
            install(HttpTimeout)
            followRedirects = false
        }
        val dir = SystemPaths.createTempDirectory("ci-integrity")
        try {
            val folder = dir.resolve(name)
            folder.createDirectories()
            folder.resolve("$name.apk").writeBytes(byteArrayOf(1))
            val downloader = CiArtifactFileDownloader(client.asScopedHttpClient(), { "test" }, repository)
            val source = listOf("$api?name=$name")
            val apk = downloader.download(listOf(DownloadPackage("$name.zip", source, digest(zip))), dir)
            assertContentEquals(bytes, assertNotNull(apk).readBytes())
            assertEquals(2, calls)
            assertFails { downloader.download(listOf(DownloadPackage("$name.zip", source, digest(bytes))), dir) }
            assertIs<FileDownloaderState.Failed>(downloader.state.value)
            assertFalse(folder.resolve("$name.zip").exists())
            assertFalse(folder.resolve("$name.apk.part").exists())
            assertEquals(4, calls)
        } finally {
            client.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `untrusted initial sources are rejected before reading a token`() = runTest {
        var reads = 0
        val client = HttpClient(MockEngine { error("Unexpected network access") })
        val dir = SystemPaths.createTempDirectory("ci-sources")
        try {
            val downloader = CiArtifactFileDownloader(client.asScopedHttpClient(), { reads++; "test" }, repository)
            for (url in listOf("https://example.org/$api", api.replace("github.com", "github.com.evil"), api.replace("com/", "com:8443/"))) {
                val pkg = DownloadPackage("$name.zip", listOf("$url?name=$name"), digest(zip))
                assertFails { downloader.download(listOf(pkg), dir) }
            }
            assertEquals(0, reads)
        } finally {
            client.close()
            dir.deleteRecursively()
        }
    }
}
