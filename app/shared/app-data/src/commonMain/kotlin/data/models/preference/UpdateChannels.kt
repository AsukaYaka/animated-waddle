// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.app.data.models.preference

import me.him188.ani.app.data.network.protocol.ReleaseClass
import me.him188.ani.app.platform.currentAniBuildConfig
import me.him188.ani.utils.platform.currentPlatform
import me.him188.ani.utils.platform.isAndroid

/** 安卓按安装身份限制更新来源，导入其他版本的设置也不能跨包更新。 */
class UpdateChannels internal constructor(android: Boolean, ci: Boolean, version: String) {
    val available = when {
        !android -> ReleaseClass.enabledEntries
        ci -> listOf(ReleaseClass.ALPHA)
        else -> listOf(ReleaseClass.STABLE, ReleaseClass.BETA)
    }

    val default = when {
        android && ci -> ReleaseClass.ALPHA
        android && "-beta." in version -> ReleaseClass.BETA
        else -> ReleaseClass.STABLE
    }

    fun resolve(saved: ReleaseClass): ReleaseClass = saved.takeIf { it in available } ?: default

    companion object {
        val current by lazy {
            UpdateChannels(currentPlatform().isAndroid(), currentAniBuildConfig.isCiBuild, currentAniBuildConfig.versionName)
        }
    }
}

val UpdateSettings.effectiveReleaseClass: ReleaseClass
    get() = UpdateChannels.current.resolve(releaseClass)
