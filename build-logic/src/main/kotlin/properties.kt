/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

import org.gradle.api.Project
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.kotlin.dsl.of
import java.util.Properties

/**
 * 读取 `local.properties`. 用 ValueSource 让 Gradle 只把返回值登记为配置缓存输入,
 * 而不是配置期直接读文件产生的一堆零散 file-system 输入.
 */
abstract class LocalPropertiesValueSource :
    ValueSource<Map<String, String>, LocalPropertiesValueSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        val localPropertiesFile: RegularFileProperty
    }

    override fun obtain(): Map<String, String> {
        val file = parameters.localPropertiesFile.get().asFile
        // 不存在就返回空. 历史实现在这里 createNewFile(), 那是配置期副作用.
        if (!file.isFile) return emptyMap()
        val properties = Properties()
        file.inputStream().buffered().use(properties::load)
        return properties.entries.associate { (key, value) -> key.toString() to value.toString() }
    }
}

/** `local.properties` 全部内容, 每次构建只解析一次. 用 settingsDirectory 避免跨项目访问. */
val Project.localProperties: Provider<Map<String, String>>
    get() = providers.of(LocalPropertiesValueSource::class) {
        parameters.localPropertiesFile.set(layout.settingsDirectory.file("local.properties"))
    }

/** 按 local.properties -> 系统属性 -> 环境变量 -> Gradle property 查找, 全链路 provider. */
fun Project.aniProperty(name: String): Provider<String> =
    localProperties.map { it[name] }
        .orElse(providers.systemProperty(name))
        .orElse(providers.environmentVariable(name))
        .orElse(providers.gradleProperty(name))

fun Project.getProperty(name: String) =
    getPropertyOrNull(name) ?: error("Property $name not found")

fun Project.getPropertyOrNull(name: String): String? =
    aniProperty(name).orNull
    // extra 是项目本地可变状态, 不是外部输入, 不走 provider.
        ?: extensions.extraProperties.runCatching { get(name).toString() }.getOrNull()

fun Project.getLocalProperty(key: String): String? = localProperties.get()[key]

fun Project.getIntProperty(name: String) = getProperty(name).toInt()

val Project.enableAnitorrent
    get() = (getPropertyOrNull("ani.enable.anitorrent") ?: "false").toBooleanStrict()

val Project.enableIos
    get() = getPropertyOrNull("ani.enable.ios")?.toBooleanStrict() ?: false

val Project.buildIosFramework
    get() = getPropertyOrNull("ani.build.framework")?.toBooleanStrict() ?: false

val Project.enableFirebase
    get() = getPropertyOrNull("ani.enable.firebase")?.toBooleanStrict() ?: false

/**
 * 兼容包 (Android 6.0 / API 23) 的总开关: `-Pani.android.legacy=true`.
 *
 * 默认关闭, 关闭时正式包的构建配置与本开关引入前**完全一致** —— 这是刻意的:
 * core library desugaring 是模块级设置, 无法只对老设备生效, 一旦对正式包开启,
 * 所有用户的 java.time / java.nio.file 都会换成回填实现 (实测踩过: 用错变体会让 27+ 的 BT 播放静默卡死).
 * 因此兼容性下调只在单独构建兼容包时打开, 正式包一行字节码都不受影响.
 *
 * @see androidMinSdk
 */
val Project.buildLegacyAndroidApp
    get() = getPropertyOrNull("ani.android.legacy")?.toBooleanStrict() ?: false

/**
 * 兼容包的 minSdk. 23 = Android 6.0.
 *
 * 系统信任库要到 API 25 (Android 7.1.1) 才包含 ISRG Root X1, 所以 25 以下的设备必须自带
 * ISRG 根证书: Android 6 及以下通过 app 层自定义 TrustManager 注入 (见 utils:ktor-client
 * 的 LegacyTrust), Android 7.0 的 network_security_config 里也会带上.
 */
const val LEGACY_ANDROID_MIN_SDK = 23

/**
 * 所有 Android 模块的 minSdk 都必须读这里而不是直接读 `android.min.sdk` 属性:
 * 开兼容包时要整体下调, 否则库模块仍是 27, manifest 合并会直接失败.
 */
val Project.androidMinSdk: Int
    get() = if (buildLegacyAndroidApp) LEGACY_ANDROID_MIN_SDK else getIntProperty("android.min.sdk")
