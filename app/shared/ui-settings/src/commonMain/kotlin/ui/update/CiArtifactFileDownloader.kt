/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束.
 */

package me.him188.ani.app.ui.update

import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.client.request.header
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import me.him188.ani.utils.coroutines.IO_
import me.him188.ani.app.tools.update.DownloadPackage
import me.him188.ani.app.tools.update.FileDownloadStage
import me.him188.ani.app.tools.update.FileDownloader
import me.him188.ani.app.tools.update.FileDownloaderState
import me.him188.ani.app.tools.update.downloadToFile
import me.him188.ani.utils.io.DigestAlgorithm
import me.him188.ani.utils.io.SystemPath
import me.him188.ani.utils.io.bufferedSource
import me.him188.ani.utils.io.createDirectories
import me.him188.ani.utils.io.delete
import me.him188.ani.utils.io.exists
import me.him188.ani.utils.io.moveTo
import me.him188.ani.utils.io.readAndDigest
import me.him188.ani.utils.io.readBytes
import me.him188.ani.utils.io.resolve
import me.him188.ani.utils.ktor.ScopedHttpClient

/** Actions Artifact 以 ZIP 提供，先按 ZIP 的 digest 校验，再提取唯一的 APK 给安装器。 */
class CiArtifactFileDownloader(
    private val client: ScopedHttpClient,
    private val token: suspend () -> String,
) : FileDownloader {
    private val _progress = MutableStateFlow(0f)
    private val _state = MutableStateFlow<FileDownloaderState>(FileDownloaderState.Idle)
    private val _stage = MutableStateFlow<FileDownloadStage?>(null)
    override val progress: Flow<Float> = _progress.asStateFlow()
    override val state: StateFlow<FileDownloaderState> = _state.asStateFlow()
    override val stage: StateFlow<FileDownloadStage?> = _stage.asStateFlow()

    override suspend fun download(packages: List<DownloadPackage>, saveDir: SystemPath): SystemPath? {
        val pkg = packages.single()
        val artifactName = Url(pkg.sources.single()).parameters["name"] ?: pkg.fileName.removeSuffix(".zip")
        // 系统安装器/文件管理器按 .apk 后缀识别安装包; 落盘文件名始终以 .apk 结尾。
        val apkFileName = artifactName.removeSuffix(".apk") + ".apk"
        val dir = saveDir.resolve(artifactName.removeSuffix(".apk"))
        val archive = dir.resolve("$artifactName.zip")
        val apk = dir.resolve(apkFileName)
        val partialApk = dir.resolve("$apkFileName.part")
        dir.createDirectories()
        val digest = pkg.sha256?.removePrefix("sha256:")?.takeIf { it.isNotEmpty() }
        if (withContext(Dispatchers.IO_) { apk.exists() && apk.readBytes().isNotEmpty() }) {
            _progress.value = 1f
            _state.value = FileDownloaderState.Succeed(pkg.sources.single(), apk, true)
            return apk
        }
        val requestToken = token().trim()
        require(requestToken.isNotEmpty()) { "GitHub token is required to download CI artifacts" }
        var lastError: Throwable? = null
        _state.value = FileDownloaderState.Downloading
        _progress.value = 0f
        try {
            val sources = pkg.sources
            for ((index, source) in sources.withIndex()) {
                try {
                    _stage.value = FileDownloadStage.Transferring(index + 1, sources.size, 0, null, null)
                    client.use {
                        downloadToFile(
                            source, archive,
                            configureRequest = {
                                // token 只发给 API 原地址或其镜像；重定向到临时直链时不附带。
                                val requestUrl = Url(source)
                                if (url.protocol == requestUrl.protocol && url.host == requestUrl.host) {
                                    header(HttpHeaders.Authorization, "Bearer $requestToken")
                                    header(HttpHeaders.Accept, "application/vnd.github+json")
                                }
                            },
                            onProgress = { downloaded, total ->
                                _progress.value = total?.takeIf { it > 0 }?.let { downloaded.toFloat() / it } ?: 0f
                                _stage.value = FileDownloadStage.Transferring(index + 1, sources.size, downloaded, total, null)
                            },
                        )
                    }
                    withContext(Dispatchers.IO_) { verifySha256(archive, digest) }
                    _progress.value = 1f
                    _stage.value = FileDownloadStage.Verifying
                    extractApkFromArtifact(archive, partialApk)
                    withContext(Dispatchers.IO_) {
                        partialApk.moveTo(apk)
                        archive.delete()
                    }
                    _state.value = FileDownloaderState.Succeed(source, apk, true)
                    return apk
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    lastError = e
                }
            }
            throw lastError ?: IllegalStateException("No CI artifact download source")
        } catch (e: CancellationException) {
            _state.value = FileDownloaderState.Cancelled(e)
            throw e
        } catch (e: Throwable) {
            _state.value = FileDownloaderState.Failed(e)
            throw e
        } finally {
            _stage.value = null
        }
    }

    private fun verifySha256(file: SystemPath, expected: String?) {
        if (expected != null) check(sha256(file).equals(expected, ignoreCase = true)) { "CI artifact digest mismatch" }
    }

    private fun sha256(file: SystemPath): String = file.bufferedSource().use {
        it.readAndDigest(DigestAlgorithm.SHA256).toHexString()
    }
}
