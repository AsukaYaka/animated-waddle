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
    fun `modern devices do not select an Android 6 only test release`() {
        assertNull(
            selectUsableRelease(
                releases = listOf(release),
                currentVersion = "1.0.0",
                releaseClass = ReleaseClass.ALPHA,
                assetPrefix = "animated",
                abis = listOf("arm64-v8a"),
                isNewer = { candidate, current -> candidate > current },
            ),
        )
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
}
