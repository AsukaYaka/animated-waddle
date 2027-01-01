// SPDX-License-Identifier: AGPL-3.0-only
package me.him188.ani.app.tools.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

@Suppress("DEPRECATION")
private fun PackageInfo.androidVersionCode(): Long =
    if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()

/** 在拉起安装器或创建安装会话前，从 APK 清单复核覆盖安装的版本码。 */
@Suppress("DEPRECATION")
fun requireCompatibleAndroidUpdate(context: Context, archive: PackageInfo) {
    val installed = try {
        context.packageManager.getPackageInfo(archive.packageName, 0)
    } catch (_: PackageManager.NameNotFoundException) {
        return
    }
    require(canReplaceAndroidVersion(installed.androidVersionCode(), archive.androidVersionCode())) {
        "安装包版本码 ${archive.androidVersionCode()} 低于已安装版本 ${installed.androidVersionCode()}，请选择较新构建"
    }
}

@Suppress("DEPRECATION")
fun requireCompatibleAndroidUpdate(context: Context, apk: File) {
    val archive = requireNotNull(context.packageManager.getPackageArchiveInfo(apk.path, 0)) { "无法读取安装包信息" }
    require(archive.packageName == context.packageName) { "安装包属于其他应用" }
    requireCompatibleAndroidUpdate(context, archive)
}
