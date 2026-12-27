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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.him188.ani.app.domain.media.resolver.WebViewProxy
import me.him188.ani.app.domain.settings.ProxyProvider
import me.him188.ani.app.domain.usecase.GlobalKoin

object AndroidCycaniLogin {
    fun install(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("cycani", Context.MODE_PRIVATE)
        CycaniLogin.install(prefs.getBoolean("verified", false)) {
            val result = withContext(Dispatchers.Main) {
                withTimeoutOrNull(15_000L) {
                    val browser = open(app)
                    try {
                        browser.awaitResult()
                    } finally {
                        browser.close()
                    }
                } ?: SiteLoginState.Unavailable
            }
            if (result == SiteLoginState.SignedOut || result == SiteLoginState.Ready) {
                prefs.edit().putBoolean("verified", result == SiteLoginState.Ready).apply()
            }
            result
        }
    }

    suspend fun signedOut(context: Context) {
        CycaniLogin.signedOut()
        context.getSharedPreferences("cycani", Context.MODE_PRIVATE).edit().remove("verified").apply()
    }

    /** Called on Main. Use the same WebView storage and proxy as playback. */
    suspend fun open(context: Context): CycaniBrowser {
        WebViewProxy.apply(GlobalKoin.get<ProxyProvider>().proxy.first())
        return CycaniBrowser(context)
    }
}

class CycaniBrowser internal constructor(context: Context) {
    val view = WebView(context)
    private var failed = false

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure() {
        with(view.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        view.webViewClient = if (Build.VERSION.SDK_INT >= 26) {
            ModernLoginClient { failed = true }
        } else {
            LoginClient { failed = true }
        }
        view.loadUrl(CycaniLogin.PROFILE)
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
            when (val result = CycaniLogin.classify(view.url, view.title)) {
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

private open class LoginClient(protected val fail: () -> Unit) : WebViewClient() {
    @Suppress("OVERRIDE_DEPRECATION")
    override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = !CycaniLogin.trusted(url)

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onReceivedError(view: WebView, errorCode: Int, description: String?, failingUrl: String?) {
        fail()
    }

    override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
        if (!CycaniLogin.trusted(url)) {
            view.stopLoading()
            fail()
        }
    }
}

@RequiresApi(26)
private class ModernLoginClient(fail: () -> Unit) : LoginClient(fail) {
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        fail()
        return true
    }
}
