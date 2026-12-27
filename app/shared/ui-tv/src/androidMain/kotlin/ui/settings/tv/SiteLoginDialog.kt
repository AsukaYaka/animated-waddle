/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.settings.tv

import android.widget.FrameLayout
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import me.him188.ani.app.domain.mediasource.rule.AndroidSiteLogins
import me.him188.ani.app.domain.mediasource.rule.SiteLoginBrowser
import me.him188.ani.app.domain.mediasource.rule.SiteLogin
import me.him188.ani.app.domain.mediasource.rule.SiteLoginState
import me.him188.ani.app.ui.lang.Lang
import me.him188.ani.app.ui.lang.settings_mediasource_close
import me.him188.ani.app.ui.lang.settings_mediasource_retry
import me.him188.ani.app.ui.lang.settings_update_checking
import me.him188.ani.app.ui.lang.tv_site_login_error
import me.him188.ani.app.ui.lang.tv_site_login_hint
import me.him188.ani.app.ui.lang.tv_site_login_temporary
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SiteLoginDialog(site: SiteLogin, dismiss: () -> Unit) {
    val context = LocalContext.current
    var attempt by remember(site) { mutableIntStateOf(0) }
    var current by remember(site) { mutableStateOf<SiteLoginBrowser?>(null) }
    var message by remember(site) { mutableStateOf(Lang.settings_update_checking) }

    LaunchedEffect(site, attempt) {
        message = Lang.settings_update_checking
        try {
            val browser = AndroidSiteLogins.open(context, site)
            val result = try {
                current = browser
                val first = withTimeoutOrNull(20_000L) { browser.awaitResult() }
                if (first == SiteLoginState.SignedOut) {
                    AndroidSiteLogins.signedOut(context, site)
                    message = site.hint ?: Lang.tv_site_login_hint
                    // A user entering credentials or solving a challenge needs as much time as necessary.
                    browser.awaitResult(waitForLogin = true)
                } else {
                    first
                }
            } finally {
                current = null
                browser.close()
            }
            if (result != SiteLoginState.Ready) {
                message = Lang.tv_site_login_error
                return@LaunchedEffect
            }
            // A tab-local sign-in cannot be reused by the playback WebView.
            message = Lang.settings_update_checking
            when (site.verify(interactive = true)) {
                SiteLoginState.Ready -> dismiss()
                SiteLoginState.SignedOut -> message = Lang.tv_site_login_temporary
                else -> message = Lang.tv_site_login_error
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            message = Lang.tv_site_login_error
        }
    }

    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val text = if (message == Lang.tv_site_login_hint) stringResource(message, site.host) else stringResource(message)
                    Text(text, Modifier.weight(1f))
                    Button(onClick = { attempt++ }) { Text(stringResource(Lang.settings_mediasource_retry)) }
                    Button(onClick = dismiss) { Text(stringResource(Lang.settings_mediasource_close)) }
                }
                current?.let { browser ->
                    key(browser) {
                        AndroidView(
                            factory = { FrameLayout(it).apply { addView(browser.view) } },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}
