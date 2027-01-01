// SPDX-License-Identifier: AGPL-3.0-only
package me.him188.ani.app.domain.devicemigration

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.first

/** 写入前保留各存储的快照；回滚尽量完成全部恢复，恢复失败附在原始异常上。 */
internal class DeviceMigrationRollback {
    private val actions = mutableListOf<suspend () -> Unit>()

    suspend fun <T> remember(store: DataStore<T>) {
        val value = store.data.first()
        actions += { store.updateData { value }; Unit }
    }

    suspend fun restore(cause: Throwable) {
        for (action in actions.asReversed()) {
            try {
                action()
            } catch (failure: Throwable) {
                if (failure !== cause) cause.addSuppressed(failure)
            }
        }
    }
}
