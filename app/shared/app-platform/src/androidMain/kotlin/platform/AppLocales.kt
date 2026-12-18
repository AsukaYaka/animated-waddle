/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.platform

import android.app.LocaleManager
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 应用内语言 (独立于系统语言). 空串表示跟随系统.
 *
 * - Android 13+: 交给系统 [LocaleManager]. 系统负责保存, 变更时重建 Activity 并切换整个进程的语言.
 * - Android 12L 及以下: 系统没有应用内语言. 这里用 SharedPreferences 保存 (`attachBaseContext` 时要同步读),
 *   每个窗口创建时经 [wrap] 覆盖 Configuration 的语言, 并设置进程默认语言 ——
 *   Compose 资源按 `Locale.current` / `Locale.getDefault()` 选文案, 不看 Configuration.
 *
 * Android 6 (API 23) 没有 `android.os.LocaleList`: 12L 及以下只取第一个 language tag, 用 API 17 就有的
 * single-Locale API (`Configuration.setLocale` / `Locale.setDefault`) 应用; 只有 13+ 的 [Api33] 才碰 LocaleList.
 *
 * 不经 `AppCompatDelegate.setApplicationLocales`: 它在 13+ 从 AppCompatActivity 的 delegate 取 [LocaleManager],
 * 在 12L 及以下由 delegate 保存与应用, 而应用的 Activity 是 ComponentActivity, 两条路都是空操作.
 */
object AppLocales {
    private const val PREFERENCES_NAME = "ani_app_locales"
    private const val KEY_LANGUAGE_TAGS = "languageTags"

    private val defaultLocalesKeeperRegistered = AtomicBoolean(false)

    /**
     * 当前应用内语言的 BCP 47 标签, 多个时按逗号分隔; 空串表示跟随系统.
     */
    fun languageTags(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return Api33.languageTags(context)
        }
        return readStoredTags(context)
    }

    /**
     * 设置应用内语言. 12L 及以下会重建 [context] 所在的 Activity 使其生效 (13+ 由系统重建).
     */
    fun setLanguageTags(context: Context, tags: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33.setLanguageTags(context, tags)
            return
        }
        // 同步落盘: 紧接着重建的 Activity 要在 attachBaseContext 里读到新值
        preferences(context).edit().putString(KEY_LANGUAGE_TAGS, tags).commit()
        Locale.setDefault(tagToLocale(tags) ?: systemLocale())
        context.findActivity()?.recreate()
    }

    /**
     * 让 [base] 按应用内语言取资源, 并把进程默认语言设为应用内语言.
     * 在 Activity 的 `attachBaseContext`, 以及不经 Activity 自建界面的窗口 (如屏保) 里调用.
     * 13+ 或跟随系统时原样返回.
     */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        keepDefaultLocales(base)
        val locale = tagToLocale(readStoredTags(base)) ?: return base
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config)
    }

    /**
     * 进程配置变化 (系统语言、深色模式、分辨率等) 时, 系统会把进程默认语言重置为系统语言.
     * Activity 重建时 [wrap] 会再设一次, 但在那之前 (以及 Activity 在后台、推迟重建时)
     * 界面之外的代码 (如网页控制台) 也在读它, 所以在进程级回调里立即改回.
     */
    private fun keepDefaultLocales(context: Context) {
        if (!defaultLocalesKeeperRegistered.compareAndSet(false, true)) return
        val app = context.applicationContext ?: context
        app.registerComponentCallbacks(
            object : ComponentCallbacks {
                override fun onConfigurationChanged(newConfig: Configuration) {
                    tagToLocale(readStoredTags(app))?.let { Locale.setDefault(it) }
                }

                @Deprecated("Deprecated in Java")
                override fun onLowMemory() = Unit
            },
        )
    }

    private fun readStoredTags(context: Context): String =
        runCatching {
            preferences(context).getString(KEY_LANGUAGE_TAGS, null)
        }.getOrNull().orEmpty()

    /** 12L 及以下只取列表里的第一个语言. */
    private fun tagToLocale(tags: String): Locale? {
        val first = tags.substringBefore(',').trim()
        if (first.isEmpty()) return null
        return Locale.forLanguageTag(first).takeIf { it.language.isNotEmpty() }
    }

    /**
     * 跟随系统时恢复进程默认语言. 用系统资源而不是当前 Context 的 Configuration:
     * 后者在应用内语言生效后已经被覆盖成应用语言.
     */
    private fun systemLocale(): Locale =
        Resources.getSystem().configuration.locale

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    /**
     * Android 13+ 才加载: 这个类引用 LocaleManager / LocaleList, 低版本不能碰.
     */
    private object Api33 {
        fun languageTags(context: Context): String =
            context.getSystemService(LocaleManager::class.java)?.applicationLocales?.toLanguageTags().orEmpty()

        fun setLanguageTags(context: Context, tags: String) {
            val manager = context.getSystemService(LocaleManager::class.java) ?: return
            manager.applicationLocales = if (tags.isBlank()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(tags)
            }
        }
    }
}
