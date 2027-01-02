// SPDX-License-Identifier: AGPL-3.0-only
package me.him188.ani.app.ui.update

import me.him188.ani.app.data.network.protocol.ReleaseClass
import me.him188.ani.app.domain.foundation.LoadError
import me.him188.ani.app.tools.update.canReplaceAndroidVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AndroidReleaseVersionTest {
    private fun release(version: String, code: Long?) = GitHubRelease(
        tagName = "v$version",
        prerelease = '-' in version,
        body = code?.let { "<!-- animated-android-version-code: $it -->" }.orEmpty(),
        assets = releaseApkAssets(version),
    )

    private fun select(vararg releases: GitHubRelease, installed: Long = 200) = selectUsableRelease(
        releases = releases.toList(), currentVersion = "1.0.6-tv", releaseClass = ReleaseClass.BETA,
        assetPrefix = "animated", abis = listOf("arm64-v8a"), currentVersionCode = installed,
        isNewer = ::isAppVersionNewer,
    )?.first?.tagName

    @Test
    fun olderBetaCannotReplaceLaterStablePatch() {
        assertNull(select(release("1.1.0-beta.1", 100)))
    }

    @Test
    fun newerBetaBuildCanReplaceStablePatch() {
        assertEquals("v1.1.0-beta.2", select(release("1.1.0-beta.1", 100), release("1.1.0-beta.2", 201)))
    }

    @Test
    fun incompatibleHigherSeriesDoesNotHideInstallableStableUpdate() {
        assertEquals("v1.0.7", select(release("1.1.0-beta.1", 100), release("1.0.7", 201)))
    }

    @Test
    fun sameMinuteVersionCodeAllowsSemanticallyNewerBuild() {
        assertEquals("v1.1.0-beta.1", select(release("1.1.0-beta.1", 200)))
    }

    @Test
    fun missingMetadataReportsUncertaintyUnlessAnotherCandidateIsInstallable() {
        val unknown = release("1.1.0-beta.1", null)
        assertFailsWith<AndroidReleaseMetadataException> { select(unknown) }
        assertEquals("v1.0.7", select(unknown, release("1.0.7", 201)))
    }

    @Test
    fun metadataRequiresOneCompletePositiveIntLine() {
        for (code in listOf(1L, 29980800L, Int.MAX_VALUE.toLong())) {
            assertEquals(code, androidReleaseVersionCode("notes\n<!-- animated-android-version-code: $code -->\r\nmore notes"))
        }
        for (code in listOf("0", "-1", "01", "2147483648", "1e8", "100 trailing", "999999999999999999999")) {
            assertNull(androidReleaseVersionCode("<!-- animated-android-version-code: $code -->"))
        }
        val valid = "<!-- animated-android-version-code: 200 -->"
        assertNull(androidReleaseVersionCode("$valid\n$valid"))
        assertNull(androidReleaseVersionCode("$valid\n<!-- animated-android-version-code: invalid -->"))
        assertNull(androidReleaseVersionCode("prefix $valid"))
        assertNull(androidReleaseVersionCode("$valid suffix"))
        assertNull(androidReleaseVersionCode(""))
    }

    @Test
    fun nonAndroidSelectionKeepsSemanticVersionOrdering() {
        assertEquals("v1.1.0-beta.1", selectUsableRelease(
            releases = listOf(release("1.1.0-beta.1", null)), currentVersion = "1.0.6",
            releaseClass = ReleaseClass.BETA, assetPrefix = "animated", abis = null,
            isNewer = ::isAppVersionNewer,
        )?.first?.tagName)
    }

    @Test
    fun installGuardAcceptsEqualAndRejectsLowerOrInvalidCodes() {
        assertTrue(canReplaceAndroidVersion(200, 200))
        assertTrue(canReplaceAndroidVersion(200, 201))
        assertFalse(canReplaceAndroidVersion(200, 199))
        assertFalse(canReplaceAndroidVersion(0, 201))
        assertFalse(canReplaceAndroidVersion(200, 0))
    }

    @Test
    fun metadataIsHiddenFromUpdateHighlightsAndDetails() {
        val changelog = Changelog("1.0.7", "", "<!-- animated-android-version-code: 201 -->\n\n## 本次更新\n修复")
        assertFalse(changelog.detailedChanges.contains("animated-android-version-code"))
        assertFalse(changelog.changes.contains("animated-android-version-code"))
    }

    @Test
    fun missingMetadataHasSpecificUserFeedback() {
        val error = AndroidReleaseMetadataException()
        assertEquals(error.message, LoadError.fromException(error).androidReleaseMetadataMessage())
        assertNull(LoadError.UnknownError(IllegalStateException("private diagnostic")).androidReleaseMetadataMessage())
    }
}
