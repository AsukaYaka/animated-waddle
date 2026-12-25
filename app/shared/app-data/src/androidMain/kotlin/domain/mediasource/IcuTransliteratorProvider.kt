/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束.
 */

package me.him188.ani.app.domain.mediasource

import android.os.Build
import androidx.annotation.RequiresApi

/**
 * 独立类隔离 `android.icu.text.Transliterator` 引用, 防止 Android 6 (API 23) 的 ART 在校验调用方类时解析该类.
 */
@RequiresApi(Build.VERSION_CODES.N)
internal object IcuTransliteratorProvider {
    val instance: android.icu.text.Transliterator? by lazy {
        try {
            android.icu.text.Transliterator.getInstance("Traditional-Simplified")
        } catch (t: Throwable) {
            null
        }
    }
}
