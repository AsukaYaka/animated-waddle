/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.update

/**
 * 统一的版本比较: 主版本数字段逐段比较, 数字相同时正式版大于预发布版,
 * 两个预发布版再按预发布段 (alpha / beta / rc 等标识 + 日期 / 序号数字) 比较.
 *
 * 末尾 `-tv` 是 Android TV flavor 的 `versionNameSuffix` (例如安装包里看到的 `1.0.2-tv`),
 * 属于形态后缀而不是预发布标识, 比较前先剥掉.
 */
internal fun compareAppVersions(candidate: String, current: String): Int {
    val c = parseAppVersion(candidate)
    val v = parseAppVersion(current)
    for (i in 0 until maxOf(c.numbers.size, v.numbers.size)) {
        val left = c.numbers.getOrElse(i) { 0 }
        val right = v.numbers.getOrElse(i) { 0 }
        if (left != right) return if (left > right) 1 else -1
    }
    if (c.pre == null && v.pre == null) return 0
    if (c.pre == null) return 1
    if (v.pre == null) return -1
    return comparePreRelease(c.pre, v.pre)
}

internal fun isAppVersionNewer(candidate: String, current: String): Boolean =
    compareAppVersions(candidate, current) > 0

private class ParsedAppVersion(val numbers: List<Int>, val pre: String?)

private fun parseAppVersion(raw: String): ParsedAppVersion {
    val clean = raw.trim().removePrefix("v").substringBefore('+')
    val base = clean.substringBefore('-')
        .split('.')
        .map { it.toIntOrNull() ?: 0 }
    val pre = clean.substringAfter('-', "")
        .takeIf { it.isNotEmpty() && it != "tv" }
        ?.removeSuffix("-tv")
    return ParsedAppVersion(base, pre)
}

/**
 * 比较两个预发布后缀: 依次按「文字标识」和「数字段」交替比较, 数字按数值大小比较,
 * 避免字典序里 `alpha20261219.999` 大于 `alpha20261223.052` 之类的问题.
 */
private fun comparePreRelease(candidate: String, current: String): Int {
    val left = PRE_PART_REGEX.findAll(candidate).map { it.value }.toList()
    val right = PRE_PART_REGEX.findAll(current).map { it.value }.toList()
    for (i in 0 until maxOf(left.size, right.size)) {
        val l = left.getOrNull(i)
        val r = right.getOrNull(i)
        if (l == null) return -1
        if (r == null) return 1
        val ln = l.toLongOrNull()
        val rn = r.toLongOrNull()
        val cmp = if (ln != null && rn != null) ln.compareTo(rn) else l.compareTo(r)
        if (cmp != 0) return if (cmp > 0) 1 else -1
    }
    return 0
}

private val PRE_PART_REGEX = Regex("""[A-Za-z]+|\d+""")
