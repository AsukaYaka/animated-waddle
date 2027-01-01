// SPDX-License-Identifier: AGPL-3.0-only
package me.him188.ani.app.ui.remote

/** 收藏和评分提交绑定表单里的作品，缺少标识的旧网页需要刷新。 */
internal object RemoteReviewSubject {
    fun parse(value: String?, currentSubjectId: Int): Int? =
        value?.toIntOrNull()?.takeIf { it > 0 && it == currentSubjectId }
}
