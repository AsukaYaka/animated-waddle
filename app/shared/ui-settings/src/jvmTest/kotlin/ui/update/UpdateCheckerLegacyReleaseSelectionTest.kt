/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * Use of this source code is governed by the GNU AGPLv3 license.
 */

package me.him188.ani.app.ui.update

import me.him188.ani.app.data.network.protocol.ReleaseClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateCheckerLegacyReleaseSelectionTest {
    private val release = GitHubRelease(
        tagName = "v1.0.1-alpha20261219.000000000001",
        prerelease = true,
        assets = listOf(
            GitHubAsset(
                name = "animated-1.0.1-alpha20261219.000000000001-legacy-universal.apk",
                browserDownloadUrl = "https://example.test/legacy-universal.apk",
            ),
        ),
    )

    @Test
    fun allAndroidVersionsReceiveLegacyOnlyUpdates() {
        for (version in listOf("1.0.6-beta.1", "1.0.6")) {
            val published = GitHubRelease(
                tagName = "v$version",
                prerelease = '-' in version,
                assets = releaseApkAssets(version),
            )
            val selected = selectUsableRelease(
                releases = listOf(published), currentVersion = "1.0.5-tv",
                releaseClass = if (published.prerelease) ReleaseClass.BETA else ReleaseClass.STABLE,
                assetPrefix = "animated", abis = listOf("arm64-v8a"),
                isNewer = ::isAppVersionNewer,
            )
            assertEquals(
                listOf("animated-$version-legacy-arm64-v8a.apk", "animated-$version-legacy-universal.apk"),
                selected?.second?.map { it.name },
            )
        }
    }

    @Test
    fun `Android 6 devices select the legacy test package`() {
        val selected = selectUsableRelease(
            releases = listOf(release),
            currentVersion = "1.0.0",
            releaseClass = ReleaseClass.ALPHA,
            assetPrefix = "animated",
            abis = listOf("armeabi-v7a"),
            legacy = true,
            isNewer = { candidate, current -> candidate > current },
        )

        assertEquals(listOf(release.assets.single()), selected?.second)
    }

    @Test
    fun `stable devices ignore the prerelease test package`() {
        assertNull(
            selectUsableRelease(
                releases = listOf(release),
                currentVersion = "1.0.0",
                releaseClass = ReleaseClass.STABLE,
                assetPrefix = "animated",
                abis = listOf("arm64-v8a"),
                isNewer = { candidate, current -> candidate > current },
            ),
        )
    }

    @Test
    fun `modern armv7 device selects the regular armeabi package`() {
        val assets = listOf(
            GitHubAsset("animated-1.0.2-legacy-armeabi-v7a.apk", "legacy"),
            GitHubAsset("animated-1.0.2-arm64-v8a.apk", "arm64"),
            GitHubAsset("animated-1.0.2-armeabi-v7a.apk", "armv7"),
            GitHubAsset("animated-1.0.2-universal.apk", "universal"),
        )
        val selected = assets.pickInstallableApks(listOf("armeabi-v7a"), legacy = false)
        assertEquals(listOf("armv7", "universal"), selected.map { it.browserDownloadUrl })
    }

    @Test
    fun `legacy armv7 device never falls back to arm64`() {
        val assets = listOf(
            GitHubAsset("animated-1.0.2-legacy-arm64-v8a.apk", "arm64"),
            GitHubAsset("animated-1.0.2-legacy-universal.apk", "universal"),
        )
        assertEquals(listOf("universal"), assets.pickInstallableApks(listOf("armeabi-v7a"), legacy = true).map { it.browserDownloadUrl })
        assertTrue(assets.filter { "universal" !in it.name }.pickInstallableApks(listOf("armeabi-v7a"), legacy = true).isEmpty())
    }

    @Test
    fun `modern device with unmatched ABI uses only universal`() {
        val assets = listOf(
            GitHubAsset("animated-1.0.2-arm64-v8a.apk", "arm64"),
            GitHubAsset("animated-1.0.2-universal.apk", "universal"),
        )
        assertEquals(listOf("universal"), assets.pickInstallableApks(listOf("armeabi-v7a")).map { it.browserDownloadUrl })
    }

    @Test
    fun `modern armv8a device selects arm64 release`() {
        val assets = listOf(
            GitHubAsset("animated-1.0.2-legacy-arm64-v8a.apk", "legacy"),
            GitHubAsset("animated-1.0.2-armeabi-v7a.apk", "armv7"),
            GitHubAsset("animated-1.0.2-arm64-v8a.apk", "arm64"),
        )
        assertEquals(listOf("arm64"), assets.pickInstallableApks(listOf("arm64-v8a", "armeabi-v7a")).map { it.browserDownloadUrl })
    }

    @Test
    fun `legacy armv8a device selects arm64 compatibility release`() {
        val assets = listOf(
            GitHubAsset("animated-1.0.2-arm64-v8a.apk", "regular"),
            GitHubAsset("animated-1.0.2-legacy-arm64-v8a.apk", "legacy"),
        )
        assertEquals(listOf("legacy"), assets.pickInstallableApks(listOf("arm64-v8a", "armeabi-v7a"), legacy = true).map { it.browserDownloadUrl })
    }

    @Test
    fun `release assets cover all four architectures in the compatibility build`() {
        val abis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "universal")
        assertEquals(abis.map { "legacy-$it" }, RELEASE_APK_SUFFIXES)
        val legacy = releaseApkAssets("1.0.4").pickInstallableApks(listOf("x86_64"), legacy = true)
        assertEquals(2, legacy.size)
        assertTrue(legacy.first().name.endsWith("-legacy-x86_64.apk"))
    }

    @Test
    fun `only complete GitHub SHA256 digests are trusted`() {
        val asset = release.assets.single()
        assertNull(asset.sha256)
        assertNull(asset.copy(digest = "sha256:abcd").sha256)
        assertNull(asset.copy(digest = "sha256:" + "x".repeat(64)).sha256)
        assertEquals("ab".repeat(32), asset.copy(digest = "sha256:" + "AB".repeat(32)).sha256)
    }

    @Test
    fun `beta selects the highest preview and then the matching stable release`() {
        fun published(version: String) = GitHubRelease(
            tagName = "v$version",
            prerelease = '-' in version,
            assets = releaseApkAssets(version),
        )
        fun select(releases: List<GitHubRelease>, channel: ReleaseClass, current: String = "1.0.3-tv") =
            selectUsableRelease(
                releases, current, channel, "animated", listOf("armeabi-v7a"),
                legacy = true, isNewer = ::isAppVersionNewer,
            )?.first?.tagName

        val previews = listOf(
            published("1.0.4-beta.2"), published("1.0.5-alpha20261224.000000000001"),
            published("1.0.4-beta.11").copy(draft = true), published("1.0.4-beta.10"),
        )
        assertNull(select(previews, ReleaseClass.STABLE))
        assertEquals("v1.0.4-beta.10", select(previews, ReleaseClass.BETA))
        val released = previews + published("1.0.4")
        for (channel in listOf(ReleaseClass.STABLE, ReleaseClass.BETA)) {
            assertEquals("v1.0.4", select(released, channel, "1.0.4-beta.10-tv"))
            assertNull(select(released, channel, "1.0.4-tv"))
        }
    }
}
