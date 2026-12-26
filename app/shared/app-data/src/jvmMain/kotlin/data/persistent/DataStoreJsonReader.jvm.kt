/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.data.persistent

import kotlinx.io.asSource
import kotlinx.io.buffered
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.io.decodeFromSource
import me.him188.ani.utils.platform.Platform
import me.him188.ani.utils.platform.currentPlatform
import java.io.InputStream

/**
 * Android 6 的 UTF-8 解码器在 decodeFromStream 跨缓冲区读取时可能提前报 EOF。
 * DataStore 会把有效存档当成损坏文件，用默认值覆盖它。API 23 用 kotlinx.io 按码点读取，
 * 仍然流式解析原有 JSON，输入流由 DataStore 关闭。
 */
internal fun <T> Json.decodeDataStoreValue(
    serializer: KSerializer<T>,
    input: InputStream,
    androidSdk: Int? = (currentPlatform() as? Platform.Android)?.sdkInt,
): T =
    if (androidSdk == 23) {
        decodeFromSource(serializer, input.asSource().buffered())
    } else {
        decodeFromStream(serializer, input)
    }
