// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.utils.ktor

import java.security.KeyStore
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LegacyWebViewTrustTest {
    private val algorithm = TrustManagerFactory.getDefaultAlgorithm()
    private val platform = TrustManagerFactory.getInstance(algorithm)

    private fun TrustManagerFactory.issuers(store: KeyStore?) = run {
        init(store)
        trustManagers.filterIsInstance<X509TrustManager>().single().acceptedIssuers.toSet()
    }

    @Test
    fun defaultRootsArePreservedAndExplicitStoresRemainIsolated() {
        val system = platform.issuers(null)
        val provider = LegacyWebViewTrust(algorithm, platform.provider, listOf(system.first()))
        val factory = TrustManagerFactory.getInstance(algorithm, provider)
        assertEquals(system, factory.issuers(null))

        val explicit = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
        assertTrue(factory.issuers(explicit).isEmpty())
        explicit.setCertificateEntry("only", system.last())
        assertEquals(setOf(system.last()), factory.issuers(explicit))
    }
}
