// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.app.ui.update

import io.ktor.http.Url
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CiUpdateCheckerTest {
    private fun artifact(abi: String, name: String? = null) = GitHubCiArtifact(
        name = name ?: "animated-release-1.0.1-alpha20261224.0051344252951-legacy-$abi.apk",
        archiveDownloadUrl = "https://api.github.com/repos/AsukaYaka/animated-waddle/actions/artifacts/10/zip",
        digest = "sha256:abc",
    )

    @Test
    fun `armv7 device selects only its supported artifact`() {
        val selected = selectCiArtifact(
            listOf(artifact("arm64-v8a"), artifact("armeabi-v7a"), artifact("universal")),
            listOf("armeabi-v7a"),
        )
        assertEquals("armeabi-v7a", selected?.abi)
    }

    @Test
    fun `universal is the only fallback for an unmatched ABI`() {
        val selected = selectCiArtifact(listOf(artifact("arm64-v8a"), artifact("universal")), listOf("armeabi-v7a"))
        assertEquals("universal", selected?.abi)
        assertNull(selectCiArtifact(listOf(artifact("arm64-v8a")), listOf("armeabi-v7a")))
    }

    @Test
    fun `armv8a device prefers arm64 before its 32 bit fallback`() {
        val selected = selectCiArtifact(
            listOf(artifact("armeabi-v7a"), artifact("arm64-v8a"), artifact("universal")),
            listOf("arm64-v8a", "armeabi-v7a"),
        )
        assertEquals("arm64-v8a", selected?.abi)
    }

    @Test
    fun `expired and wrong form factor artifacts are ignored`() {
        val debug = artifact("armeabi-v7a").let { it.copy(name = it.name.replace("-release-", "-debug-")) }
        assertNull(parseCiArtifact(debug))
        assertNull(selectCiArtifact(listOf(artifact("armeabi-v7a").copy(expired = true)), listOf("armeabi-v7a")))
        assertNull(selectCiArtifact(listOf(artifact("armeabi-v7a", "ani-android-armeabi-v7a-release.apk")), listOf("armeabi-v7a")))
    }

    @Test
    fun `CI version uses numeric fields and run id`() {
        assertTrue(isCiNewer("1.0.1-alpha20261224.000000000052", "1.0.1-alpha20261223.000000000051"))
        assertFalse(isCiNewer("1.0.1-alpha20261224.000000000052", "1.0.1-alpha20261224.000000000052"))
        assertFalse(isCiNewer("1.0.1-alpha20261224.000000000051", "1.0.1-alpha20261224.000000000052"))
    }

    @Test
    fun `per ABI artifact names without apk extension also match`() {
        val art = GitHubCiArtifact(
            name = "animated-release-1.0.3-alpha20261224.0000513540052-legacy-arm64-v8a",
            archiveDownloadUrl = "https://api.github.com/repos/AsukaYaka/animated-waddle/actions/artifacts/11/zip",
        )
        val parsed = parseCiArtifact(art)
        assertEquals("1.0.3-alpha20261224.0000513540052", parsed?.version)
        assertEquals("arm64-v8a", parsed?.abi)
    }

    @Test
    fun `CI newer than release 1_0_2 but not newer than next stable`() {
        val ci = "1.0.3-alpha20261224.0000513540052"
        assertTrue(isCiNewer(ci, "1.0.2"))
        assertTrue(isCiNewer(ci, "1.0.2-tv"))
        assertFalse(isCiNewer(ci, "1.0.3"))
        assertFalse(isCiNewer(ci, "1.0.3-tv"))
    }

    @Test
    fun `artifact metadata identifies download and details URL`() {
        val runUrl = "https://github.com/AsukaYaka/animated-waddle/actions/runs/51344252951"
        val url = ciArtifactUrl(artifact("armeabi-v7a"), runUrl)
        assertEquals("animated-release-1.0.1-alpha20261224.0051344252951-legacy-armeabi-v7a.apk", Url(url).parameters["name"])
        val version = NewVersion("1.0.1-alpha20261224.0051344252951", emptyList(), listOf(url), "")
        assertTrue(version.isCiArtifact())
        assertEquals(runUrl, version.detailsUrl())
        assertFalse(TestNewVersion.isCiArtifact())
        assertTrue(TestNewVersion.detailsUrl().contains("/releases/tag/v1.0.0"))
    }
}
