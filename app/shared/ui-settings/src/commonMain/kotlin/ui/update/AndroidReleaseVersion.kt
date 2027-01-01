// SPDX-License-Identifier: AGPL-3.0-only
package me.him188.ani.app.ui.update

private const val VERSION_CODE_MARKER = "<!-- animated-android-version-code:"
private val VERSION_CODE_LINE = Regex("""(?m)^<!-- animated-android-version-code: ([1-9][0-9]{0,9}) -->\r?$""")

/** GitHub Release 正文中的构建元数据，四个经发布流程核对的 APK 共用一个版本码。 */
internal fun androidReleaseVersionCode(body: String): Long? {
    if (body.split(VERSION_CODE_MARKER).size != 2) return null
    return VERSION_CODE_LINE.find(body)?.groupValues?.get(1)?.toLongOrNull()
        ?.takeIf { it in 1..Int.MAX_VALUE.toLong() }
}
