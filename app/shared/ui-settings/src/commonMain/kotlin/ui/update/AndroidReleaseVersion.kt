// SPDX-License-Identifier: AGPL-3.0-only
package me.him188.ani.app.ui.update

import me.him188.ani.app.domain.foundation.LoadError

class AndroidReleaseMetadataException : IllegalStateException(
    "暂时无法确认更新包能覆盖当前版本，请稍后重试",
)

/** 只有已知的版本元数据错误可以直接向用户展示，其他错误保持通用提示。 */
fun LoadError?.androidReleaseMetadataMessage(): String? =
    ((this as? LoadError.UnknownError)?.throwable as? AndroidReleaseMetadataException)?.message

private const val VERSION_CODE_MARKER = "<!-- animated-android-version-code:"
private val VERSION_CODE_LINE = Regex("""(?m)^<!-- animated-android-version-code: ([1-9][0-9]{0,9}) -->\r?$""")

/** GitHub Release 正文中的构建元数据，四个经发布流程核对的 APK 共用一个版本码。 */
internal fun androidReleaseVersionCode(body: String): Long? {
    if (body.split(VERSION_CODE_MARKER).size != 2) return null
    return VERSION_CODE_LINE.find(body)?.groupValues?.get(1)?.toLongOrNull()
        ?.takeIf { it in 1..Int.MAX_VALUE.toLong() }
}
