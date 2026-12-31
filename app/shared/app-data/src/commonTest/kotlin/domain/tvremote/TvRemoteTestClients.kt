/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package me.him188.ani.app.domain.tvremote

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job

/** Mock engines own request jobs independently of the scope of the device under test. */
internal class TvRemoteTestClients {
    private val clients = MutableStateFlow<List<HttpClient>>(emptyList())

    fun create(engine: MockEngine): HttpClient = HttpClient(engine) { install(HttpTimeout) }.also { client ->
        clients.update { it + client }
    }

    suspend fun close() {
        for (client in clients.value) {
            client.coroutineContext.cancel()
            client.engine.coroutineContext.cancel()
            client.close()
            client.engine.close()
        }
        for (client in clients.value) {
            client.coroutineContext.job.join()
            client.engine.coroutineContext.job.join()
        }
    }
}
