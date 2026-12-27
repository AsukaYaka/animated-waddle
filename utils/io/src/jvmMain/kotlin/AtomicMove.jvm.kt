// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.utils.io

import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import java.io.IOException

actual fun SystemPath.moveTo(target: Path) {
    try {
        SystemFileSystem.atomicMove(path, target)
    } catch (_: UnsupportedOperationException) {
        renameWithoutNio(target)
    }
}

/** Android 6/7 缺少 NIO 时，使用同一文件系统内的重命名。失败时保留源文件和已有存档。 */
internal fun SystemPath.renameWithoutNio(target: Path) {
    if (!toFile().renameTo(target.toFile())) {
        throw IOException("Cannot rename $path to $target")
    }
}
