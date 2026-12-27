// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.utils.io

import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

actual fun SystemPath.moveTo(target: Path): Unit = SystemFileSystem.atomicMove(path, target)
