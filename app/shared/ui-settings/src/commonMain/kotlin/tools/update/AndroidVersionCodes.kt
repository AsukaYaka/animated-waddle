// SPDX-License-Identifier: AGPL-3.0-only
package me.him188.ani.app.tools.update

/** Android 允许相同版本码覆盖安装；候选必须是有效的非降级版本。 */
fun canReplaceAndroidVersion(installed: Long, candidate: Long): Boolean =
    installed > 0 && candidate >= installed
