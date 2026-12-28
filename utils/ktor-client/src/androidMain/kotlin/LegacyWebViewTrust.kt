// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 AsukaYaka and contributors.

package me.him188.ani.utils.ktor

import java.security.KeyStore
import java.security.Provider
import java.security.Security
import java.security.cert.X509Certificate
import javax.net.ssl.ManagerFactoryParameters
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.TrustManagerFactorySpi
import javax.net.ssl.X509TrustManager

/**
 * Android 6 WebView obtains a platform TrustManagerImpl via the default factory.
 * X509TrustManagerExtensions on this API rejects application-defined managers.
 * Supply the platform factory with the same CA set as LegacyTrust. Keep explicit
 * stores (including WebView's empty test store) and manager parameters untouched.
 */
internal class LegacyWebViewTrust(
    algorithm: String,
    platform: Provider,
    roots: List<X509Certificate>,
) : Provider(NAME, 1.0, "Android 6 application trust anchors") {
    init {
        putService(object : Service(
            this, "TrustManagerFactory", algorithm, Factory::class.java.name, emptyList(), emptyMap(),
        ) {
            override fun newInstance(constructorParameter: Any?): Any =
                Factory(TrustManagerFactory.getInstance(algorithm, platform), roots)
        })
    }

    private class Factory(
        private val delegate: TrustManagerFactory,
        private val roots: List<X509Certificate>,
    ) : TrustManagerFactorySpi() {
        override fun engineInit(store: KeyStore?) {
            delegate.init(store)
            if (store != null) return
            val system = delegate.trustManagers.filterIsInstance<X509TrustManager>().single()
            val combined = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                load(null, null)
                system.acceptedIssuers.forEachIndexed { i, cert -> setCertificateEntry("system-$i", cert) }
                roots.forEachIndexed { i, cert -> setCertificateEntry("bundled-$i", cert) }
            }
            delegate.init(combined)
        }

        override fun engineInit(parameters: ManagerFactoryParameters) = delegate.init(parameters)
        override fun engineGetTrustManagers() = delegate.trustManagers
    }

    companion object {
        private const val NAME = "AnimatedLegacyRoots"

        @Synchronized
        fun install(roots: List<X509Certificate>) {
            if (Security.getProvider(NAME) != null) return
            val algorithm = TrustManagerFactory.getDefaultAlgorithm()
            val platform = TrustManagerFactory.getInstance(algorithm).provider
            Security.insertProviderAt(LegacyWebViewTrust(algorithm, platform, roots), 1)
        }
    }
}
