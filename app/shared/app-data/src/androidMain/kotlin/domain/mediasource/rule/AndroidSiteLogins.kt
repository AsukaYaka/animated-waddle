/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.mediasource.rule

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.him188.ani.app.domain.media.resolver.WebViewProxy
import me.him188.ani.app.domain.settings.ProxyProvider
import me.him188.ani.app.domain.usecase.GlobalKoin

object AndroidSiteLogins {
    // Low-memory TVs should only create one background WebView at a time, even across sites.
    private val probes = Mutex()

    fun install(context: Context) {
        val app = context.applicationContext
        for (site in SiteLogins.all) {
            val prefs = app.getSharedPreferences(site.id, Context.MODE_PRIVATE)
            site.install(prefs.getBoolean("verified", false)) {
                val result = probes.withLock { probe(app, site) }
                if (result == SiteLoginState.SignedOut || result == SiteLoginState.Ready) {
                    prefs.edit().putBoolean("verified", result == SiteLoginState.Ready).apply()
                }
                result
            }
        }
    }

    private suspend fun probe(context: Context, site: SiteLogin): SiteLoginState = withContext(Dispatchers.Main) {
        withTimeoutOrNull(15_000L) {
            val browser = open(context, site)
            try {
                browser.awaitResult()
            } finally {
                browser.close()
            }
        } ?: SiteLoginState.Unavailable
    }

    suspend fun signedOut(context: Context, site: SiteLogin) {
        site.signedOut()
        context.getSharedPreferences(site.id, Context.MODE_PRIVATE).edit().remove("verified").apply()
    }

    /** Called on Main. Use the same WebView storage and proxy as playback. */
    suspend fun open(context: Context, site: SiteLogin): SiteLoginBrowser {
        WebViewProxy.apply(GlobalKoin.get<ProxyProvider>().proxy.first())
        return SiteLoginBrowser(context, site)
    }
}

class SiteLoginBrowser internal constructor(context: Context, private val site: SiteLogin) {
    val view = WebView(context)
    private var failed = false

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure() {
        with(view.settings) {
            site.userAgent?.let {
                userAgentString = it
                useWideViewPort = true
                loadWithOverviewMode = true
            }
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        view.webViewClient = if (Build.VERSION.SDK_INT >= 26) {
            ModernLoginClient(site) { failed = true }
        } else {
            LoginClient(site) { failed = true }
        }
        view.loadUrl(site.profileUrl)
    }

    init {
        try {
            configure()
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    // The site changes routes without a full page load, including after the sign-in form.
    suspend fun awaitResult(waitForLogin: Boolean = false): SiteLoginState {
        while (!failed) {
            delay(350)
            when (val result = site.classify(view.url, view.title)) {
                SiteLoginState.Unchecked -> continue
                SiteLoginState.SignedOut -> if (!waitForLogin) return result
                else -> return result
            }
        }
        return SiteLoginState.Unavailable
    }

    fun close() {
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }
}

private open class LoginClient(private val site: SiteLogin, protected val fail: () -> Unit) : WebViewClient() {
    @Suppress("OVERRIDE_DEPRECATION")
    override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = !site.trusted(url)

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onReceivedError(view: WebView, errorCode: Int, description: String?, failingUrl: String?) {
        fail()
    }

    override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
        if (!site.trusted(url)) {
            view.stopLoading()
            fail()
        }
    }
}

@RequiresApi(26)
private class ModernLoginClient(site: SiteLogin, fail: () -> Unit) : LoginClient(site, fail) {
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        fail()
        return true
    }
}
