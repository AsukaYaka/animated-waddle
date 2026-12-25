/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.mediasource

import android.os.Build

/**
 * 转换过的结果. 同一批名字 (条目别名、页名、网盘目录名) 在每批搜索结果的筛选里都要再转一遍, 而逐字转换有开销.
 */
private val converted = object : LinkedHashMap<String, String>(256, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > CACHE_SIZE
}

private const val CACHE_SIZE = 4096

internal actual fun String.toSimplifiedChinese(): String {
    // 繁转简只改中日韩字符, 没有的原样返回
    if (none { it.code >= 0x2E80 }) return this
    synchronized(converted) { converted[this] }?.let { return it }
    val result = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            IcuTransliteratorProvider.instance?.transliterate(this) ?: ChineseSimplifier.simplify(this)
        } else {
            // Android 6 (API 23) 没有 android.icu, 用纯 Kotlin 字表转换, 避免 NoClassDefFoundError
            ChineseSimplifier.simplify(this)
        }
    } catch (t: Throwable) {
        ChineseSimplifier.simplify(this)
    }
    synchronized(converted) { converted[this] = result }
    return result
}
