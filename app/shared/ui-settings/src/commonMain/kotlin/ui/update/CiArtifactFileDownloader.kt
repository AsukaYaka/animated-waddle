/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束.
 */

package me.him188.ani.app.ui.update

import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import me.him188.ani.utils.coroutines.IO_
import me.him188.ani.app.platform.currentAniBuildConfig
import me.him188.ani.app.tools.update.DownloadPackage
import me.him188.ani.app.tools.update.FileDownloadStage
import me.him188.ani.app.tools.update.FileDownloader
import me.him188.ani.app.tools.update.FileDownloaderState
import me.him188.ani.app.tools.update.downloadToFile
import me.him188.ani.app.tools.update.isSha256
import me.him188.ani.utils.io.DigestAlgorithm
import me.him188.ani.utils.io.SystemPath
import me.him188.ani.utils.io.bufferedSource
import me.him188.ani.utils.io.createDirectories
import me.him188.ani.utils.io.delete
import me.him188.ani.utils.io.exists
import me.him188.ani.utils.io.moveTo
import me.him188.ani.utils.io.readAndDigest
import me.him188.ani.utils.io.resolve
import me.him188.ani.utils.ktor.ScopedHttpClient

/** Actions Artifact 以 ZIP 提供，先按 ZIP 的 digest 校验，再提取唯一的 APK 给安装器。 */
class CiArtifactFileDownloader(
    private val client: ScopedHttpClient,
    private val token: suspend () -> String,
    private val repository: String = currentAniBuildConfig.updateRepository,
) : FileDownloader {
    private val _progress = MutableStateFlow(0f)
    private val _state = MutableStateFlow<FileDownloaderState>(FileDownloaderState.Idle)
    private val _stage = MutableStateFlow<FileDownloadStage?>(null)
    override val progress: Flow<Float> = _progress.asStateFlow()
    override val state: StateFlow<FileDownloaderState> = _state.asStateFlow()
    override val stage: StateFlow<FileDownloadStage?> = _stage.asStateFlow()

    override suspend fun download(packages: List<DownloadPackage>, saveDir: SystemPath): SystemPath? {
        if (!downloadLock.tryLock()) return null
        _state.value = FileDownloaderState.Downloading
        _progress.value = 0f
        try {
            val pkg = packages.single()
            val source = pkg.sources.single()
            val api = Url(source)
            require(api.isCiArchive(repository)) { "CI artifacts require the GitHub API" }
            val name = requireNotNull(api.parameters["name"])
            require(CI_ARTIFACT_NAME.matches(name) && pkg.fileName == "$name.zip") { "Invalid CI artifact name" }
            val digest = requireNotNull(pkg.sha256?.takeIf(::isSha256)) { "Missing trusted CI archive SHA-256" }
            val requestToken = token().trim()
            require(requestToken.isNotEmpty()) { "GitHub token is required to download CI artifacts" }

            // The name/run query parameters are local metadata, not part of the API endpoint.
            val endpoint = "https://api.github.com${api.encodedPath}"
            val stem = name.removeSuffix(".apk")
            val dir = saveDir.resolve(stem)
            val archive = dir.resolve(pkg.fileName)
            val apk = dir.resolve("$stem.apk")
            val partialApk = dir.resolve("$stem.apk.part")
            withContext(Dispatchers.IO_) { dir.createDirectories() }
            try {
                _stage.value = FileDownloadStage.Transferring(1, 1, 0, null, null)
                client.use {
                    downloadToFile(
                        endpoint, archive,
                        configureRequest = {
                            timeout {
                                connectTimeoutMillis = 10_000
                                socketTimeoutMillis = 20_000
                            }
                            val target = url.build()
                            require(target.protocol == URLProtocol.HTTPS) { "Insecure CI artifact redirect" }
                            if (target.isCiArchive(repository) && target.encodedPath == api.encodedPath) {
                                header(HttpHeaders.Authorization, "Bearer $requestToken")
                                header(HttpHeaders.Accept, "application/vnd.github+json")
                            }
                        },
                        onProgress = { downloaded, total ->
                            _progress.value = total?.takeIf { it > 0 }?.let { downloaded.toFloat() / it } ?: 0f
                            _stage.value = FileDownloadStage.Transferring(1, 1, downloaded, total, null)
                        },
                    )
                }
                _stage.value = FileDownloadStage.Verifying
                withContext(Dispatchers.IO_) {
                    val actual = archive.bufferedSource().use { it.readAndDigest(DigestAlgorithm.SHA256).toHexString() }
                    check(actual.equals(digest, ignoreCase = true)) { "CI artifact digest mismatch" }
                }
                // Only the ZIP has a trusted digest. Never reuse an unverified extracted APK.
                extractApkFromArtifact(archive, partialApk)
                withContext(Dispatchers.IO_) {
                    if (apk.exists()) apk.delete()
                    partialApk.moveTo(apk)
                }
                _progress.value = 1f
                _state.value = FileDownloaderState.Succeed(source, apk, true)
                return apk
            } finally {
                withContext(NonCancellable + Dispatchers.IO_) {
                    if (archive.exists()) archive.delete()
                    if (partialApk.exists()) partialApk.delete()
                }
            }
        } catch (e: CancellationException) {
            _state.value = FileDownloaderState.Cancelled(e)
            throw e
        } catch (e: Throwable) {
            _state.value = FileDownloaderState.Failed(e)
            throw e
        } finally {
            _stage.value = null
            downloadLock.unlock()
        }
    }

    private companion object {
        // 电视和网页控制台分别创建下载器，两者共用同一个更新目录。
        val downloadLock = Mutex()
    }
}
