/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.danmaku

import me.him188.ani.app.data.network.SealedAppConfig
import me.him188.ani.app.platform.RemoteAppConfig
import me.him188.ani.app.platform.currentAniBuildConfig

/** 同一份配置里的应用 ID 和密钥。凭据仅用于弹弹play官方接口。 */
internal class DandanplayCredentials private constructor(val appId: String, val appSecret: String) {
    companion object {
        fun current(): DandanplayCredentials? {
            val remote = RemoteAppConfig.remote.value
            val builtIn = currentAniBuildConfig
            return from(remote["dandanplay.app.id"], remote["dandanplay.app.secret"])
                ?: fromBundle(builtIn.dandanplayBundle)
                ?: from(builtIn.dandanplayAppId, builtIn.dandanplayAppSecret)
        }

        private fun from(id: String?, secret: String?): DandanplayCredentials? {
            if (id.isNullOrBlank() || secret.isNullOrBlank()) return null
            return DandanplayCredentials(id, secret)
        }

        /** scripts/dandanplay-ci.py 使用每次构建独立的钥匙，随包提供两部分只能防止明文出现在 DEX 中。 */
        internal fun fromBundle(bundle: String): DandanplayCredentials? {
            if (':' !in bundle) return null
            val config = SealedAppConfig.open(bundle.substringAfter(':'), bundle.substringBefore(':')) ?: return null
            return from(config["dandanplay.app.id"], config["dandanplay.app.secret"])
        }
    }
}
