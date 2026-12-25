/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.update

import io.ktor.client.plugins.expectSuccess
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.him188.ani.app.data.network.GitHubDownloadMirrors
import me.him188.ani.app.data.repository.user.SettingsRepository
import me.him188.ani.app.domain.foundation.HttpClientProvider
import me.him188.ani.app.domain.foundation.get
import me.him188.ani.app.platform.currentAniBuildConfig
import me.him188.ani.app.platform.getAniUserAgent
import me.him188.ani.app.tools.update.PARALLEL_DOWNLOAD_CONNECTIONS
import me.him188.ani.app.tools.update.DownloadPackage
import me.him188.ani.app.tools.update.FileDownloader
import me.him188.ani.utils.io.SystemPath
import me.him188.ani.utils.ktor.ScopedHttpClient
import me.him188.ani.utils.platform.Platform
import me.him188.ani.utils.platform.currentPlatform
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject

internal const val CI_WORKFLOW_FILE_NAME = "android-tv-ci.yml"

internal data class CiNamedArtifact(
    val artifact: GitHubCiArtifact,
    val version: String,
    val abi: String,
)

internal fun parseCiArtifact(artifact: GitHubCiArtifact): CiNamedArtifact? {
    val match = CI_ARTIFACT_NAME.matchEntire(artifact.name) ?: return null
    return CiNamedArtifact(artifact, match.groupValues[1], match.groupValues[2])
}

/**
 * CI 上传的 artifact 名为 `animated-release-<版本>-legacy-<abi>`（zip 内为同名 `.apk`），每个 artifact 只含对应架构的一个 APK。
 */
private val CI_ARTIFACT_NAME =
    Regex("""[0-9A-Za-z._-]+-release-(.+)-legacy-(arm64-v8a|armeabi-v7a|x86_64|universal)(?:\.apk)?""")

/** 优先已安装设备支持的专包，找不到时才使用 universal。 */
internal fun selectCiArtifact(
    artifacts: List<GitHubCiArtifact>,
    abis: List<String>,
): CiNamedArtifact? {
    val available = artifacts.filterNot { it.expired }.mapNotNull(::parseCiArtifact)
    for (abi in abis) {
        available.firstOrNull { it.abi == abi }?.let { return it }
    }
    return available.firstOrNull { it.abi == "universal" }
}

/**
 * CI 版本比较与正式版共用同一套规则 ([isAppVersionNewer]):
 * `1.0.3-alpha20261224.0000513540052` 比 `1.0.2` (或 `1.0.2-tv`) 新, 但比 `1.0.3` 正式版旧;
 * 12 位 run ID 超过 Int 上限, 由 [isAppVersionNewer] 按 Long 数字段比较.
 */
internal fun isCiNewer(candidate: String, current: String): Boolean =
    isAppVersionNewer(candidate, current)

/** 该版本是否来自 Actions Artifact，决定下载时需要 token 及 ZIP 解包。 */
fun NewVersion.isCiArtifact(): Boolean =
    downloadUrlAlternatives.singleOrNull()?.let { "/actions/artifacts/" in it && Url(it).parameters["name"] != null } == true

fun NewVersion.detailsUrl(): String = downloadUrlAlternatives.singleOrNull()
    ?.takeIf { "/actions/artifacts/" in it }
    ?.parametersOrNull("run")
    ?: "https://github.com/$FORK_OWNER/$FORK_REPO/releases/tag/v$name"

private fun String.parametersOrNull(name: String): String? = runCatching { Url(this).parameters[name] }.getOrNull()

/**
 * 查询 main 分支最近成功的 Android TV CI，把 artifact 中的 APK 提供给 Alpha 更新通道。
 * 所有查询均依次尝试 GitHub 原地址和下载清单里的镜像。
 */
class CiUpdateChecker(
    private val client: ScopedHttpClient,
    private val mirrorSources: suspend (String) -> List<String>,
    private val token: suspend () -> String,
    private val repository: String = currentAniBuildConfig.updateRepository,
    private val supportedAbis: List<String> = (currentPlatform() as? Platform.Android)?.supportedAbis.orEmpty(),
) {
    suspend fun checkLatestVersion(
        currentVersion: String = currentAniBuildConfig.versionName,
        onProgress: (UpdateCheckProgress) -> Unit = {},
    ): NewVersion? {
        if (supportedAbis.isEmpty()) return null
        val sources = apiSources("actions/workflows/$CI_WORKFLOW_FILE_NAME/runs?branch=main&status=success&per_page=1")
        var lastError: Throwable? = null
        for ((index, source) in sources.withIndex()) {
            onProgress(if (index == 0) UpdateCheckProgress.GitHub else UpdateCheckProgress.Mirror(index, sources.size - 1))
            try {
                val run = getJson<CiWorkflowRuns>(source).workflowRuns.firstOrNull() ?: return null
                val artifactPath = "actions/runs/${run.id}/artifacts?per_page=100"
                val artifacts = getJson<CiArtifacts>(apiSources(artifactPath)[index])
                val selected = selectCiArtifact(artifacts.artifacts, supportedAbis) ?: return null
                if (!isCiNewer(selected.version, currentVersion)) return null
                val commit = runCatching { getJson<CiCommit>(apiSources("commits/${run.headSha}")[index]) }.getOrNull()
                val runUrl = "https://github.com/$repository/actions/runs/${run.id}"
                // 带「## 本次更新」标题, 电视通知右栏 (fullChanges) 与应用内详情弹窗都能直接显示正文.
                val summary = commit?.commit?.message?.lineSequence()?.firstOrNull().orEmpty().ifBlank { "CI 测试构建" }
                val body = "## 本次更新\n\n" +
                    "- $summary\n" +
                    "- 这是每日构建测试包（CI Actions Artifact），安装后与正式版同包名、同签名，可直接覆盖安装\n\n" +
                    "运行 [#${run.id}]($runUrl) · `${run.headSha.take(8)}`"
                return NewVersion(
                    name = selected.version,
                    changelogs = listOf(Changelog(selected.version, run.createdAt.orEmpty(), body)),
                    downloadUrlAlternatives = listOf(ciArtifactUrl(selected.artifact, runUrl)),
                    publishedAt = run.createdAt.orEmpty(),
                    sha256ByFileName = selected.artifact.digest?.let { mapOf("${selected.artifact.name}.zip" to it) }.orEmpty(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("No CI update source")
    }

    private suspend inline fun <reified T> getJson(url: String): T = client.use {
        get(url) {
            expectSuccess = true
            header(HttpHeaders.Accept, "application/vnd.github+json")
            header(HttpHeaders.UserAgent, getAniUserAgent())
            header("X-GitHub-Api-Version", "2022-11-28")
            token().trim().takeIf { it.isNotEmpty() }?.let { header(HttpHeaders.Authorization, "Bearer $it") }
            timeout {
                connectTimeoutMillis = 5_000
                requestTimeoutMillis = 20_000
            }
        }.bodyAsText()
    }.let { json.decodeFromString<T>(it) }

    private suspend fun apiSources(path: String): List<String> =
        mirrorSources("https://api.github.com/repos/$repository/$path").distinct()

    private companion object {
        private val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable private data class CiWorkflowRuns(
    @SerialName("workflow_runs") val workflowRuns: List<CiWorkflowRun> = emptyList(),
)

@Serializable private data class CiWorkflowRun(
    val id: Long,
    @SerialName("head_sha") val headSha: String,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable private data class CiArtifacts(val artifacts: List<GitHubCiArtifact> = emptyList())

@Serializable
internal data class GitHubCiArtifact(
    val name: String,
    @SerialName("archive_download_url") val archiveDownloadUrl: String,
    val expired: Boolean = false,
    val digest: String? = null,
)

@Serializable private data class CiCommit(val commit: CiCommitDetail)
@Serializable private data class CiCommitDetail(val message: String = "")

internal fun ciArtifactUrl(artifact: GitHubCiArtifact, runUrl: String): String = URLBuilder(artifact.archiveDownloadUrl).apply {
    parameters["name"] = artifact.name
    parameters["run"] = runUrl
}.buildString()

class AppCiUpdateSupport : KoinComponent {
    private val settingsRepository: SettingsRepository by inject()
    private val clientProvider: HttpClientProvider by inject()
    private val mirrors: GitHubDownloadMirrors by inject()

    fun checker(): CiUpdateChecker = CiUpdateChecker(
        clientProvider.get(), mirrors::sourcesOf,
        token = { settingsRepository.debugSettings.flow.first().devBuildGitHubToken },
    )

    fun downloader(): FileDownloader = CiArtifactFileDownloader(
        clientProvider.get(maxRequestsPerHost = PARALLEL_DOWNLOAD_CONNECTIONS),
        token = { settingsRepository.debugSettings.flow.first().devBuildGitHubToken },
    )

    /** Actions Artifact 只能带 token 从 GitHub API 下载; 公共 release 镜像 (gh-proxy 等) 不支持 `/actions/artifacts/` 接口, 直接连原地址. */
    suspend fun downloadSources(version: NewVersion): List<String> =
        version.downloadUrlAlternatives

    fun downloadPackage(version: NewVersion, sources: List<String>): DownloadPackage {
        val url = version.downloadUrlAlternatives.single()
        return DownloadPackage("${Url(url).parameters["name"]}.zip", sources, version.sha256ByFileName.entries.singleOrNull()?.value)
    }

    suspend fun token(): String = settingsRepository.debugSettings.flow.first().devBuildGitHubToken

    suspend fun saveToken(token: String) {
        settingsRepository.debugSettings.update { copy(devBuildGitHubToken = token.trim()) }
    }
}

internal expect suspend fun extractApkFromArtifact(archive: SystemPath, target: SystemPath)
