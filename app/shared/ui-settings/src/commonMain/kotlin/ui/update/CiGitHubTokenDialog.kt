/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束.
 */

package me.him188.ani.app.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.him188.ani.app.ui.foundation.lan.QrCodeImage
import me.him188.ani.app.ui.foundation.tv.AniOutlinedTextField
import me.him188.ani.app.ui.foundation.widgets.AniAlertDialog
import me.him188.ani.app.ui.foundation.widgets.AniTextButton
import me.him188.ani.app.ui.lang.Lang
import me.him188.ani.app.ui.lang.ci_token_auto_resume
import me.him188.ani.app.ui.lang.ci_token_back_to_qr
import me.him188.ani.app.ui.lang.ci_token_dialog_title
import me.him188.ani.app.ui.lang.ci_token_manual_on_tv
import me.him188.ani.app.ui.lang.ci_token_scan_hint
import me.him188.ani.app.ui.lang.ci_token_step1
import me.him188.ani.app.ui.lang.ci_token_step2
import me.him188.ani.app.ui.lang.settings_debug_dev_builds_cancel
import me.him188.ani.app.ui.lang.settings_debug_dev_builds_token_description
import me.him188.ani.app.ui.lang.settings_debug_dev_builds_token_placeholder
import me.him188.ani.app.ui.lang.settings_debug_dev_builds_token_save
import org.jetbrains.compose.resources.stringResource

/**
 * 配置下载 GitHub Actions CI 包用的 Token.
 * 有 Web 控制台地址时优先展示二维码与网址 (直达「设置 → 维护」应用更新卡片), 手机填好后弹窗自动关闭并继续下载;
 * 也可点「在电视上输入」用遥控器填. 保存后由 [AppUpdateViewModel] 监听设置变化自动续下.
 */
@Composable
fun CiGitHubTokenDialog(
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    consoleUrl: String? = null,
) {
    val urlFlow = remember(consoleUrl) {
        when {
            consoleUrl != null -> kotlinx.coroutines.flow.MutableStateFlow(consoleUrl)
            UpdatePromptState.consoleUrlFlow != null -> UpdatePromptState.consoleUrlFlow!!
            else -> kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
        }
    }
    val resolvedUrl by urlFlow.collectAsStateWithLifecycle(initialValue = consoleUrl)
    val base = resolvedUrl?.trimEnd('/')?.takeIf { it.isNotBlank() }

    var showManualInput by remember { mutableStateOf(base == null) }
    LaunchedEffect(base != null) {
        if (base == null) showManualInput = true
    }

    AniAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Lang.ci_token_dialog_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (base != null && !showManualInput) {
                    Text(stringResource(Lang.ci_token_scan_hint), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        QrCodeImage(
                            content = "$base#settings/maintain",
                            modifier = Modifier.size(150.dp),
                            quietZone = 12.dp,
                            background = Color.White,
                            foreground = Color.Black,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                            Text(stringResource(Lang.ci_token_step1), style = MaterialTheme.typography.bodySmall)
                            Text("$base#settings/maintain", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(stringResource(Lang.ci_token_step2), style = MaterialTheme.typography.bodySmall)
                            Text(stringResource(Lang.ci_token_auto_resume), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                        AniTextButton(onClick = { showManualInput = true }) { Text(stringResource(Lang.ci_token_manual_on_tv)) }
                    }
                } else {
                    ManualTokenInput(onSave = onSave)
                    if (base != null) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                            AniTextButton(onClick = { showManualInput = false }) { Text(stringResource(Lang.ci_token_back_to_qr)) }
                        }
                    }
                }
                Text(
                    stringResource(Lang.settings_debug_dev_builds_token_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {},
        dismissButton = { AniTextButton(onDismiss) { Text(stringResource(Lang.settings_debug_dev_builds_cancel)) } },
    )
}

@Composable
private fun ManualTokenInput(onSave: (String) -> Unit) {
    var draft by remember { mutableStateOf("") }
    AniOutlinedTextField(
        value = draft,
        onValueChange = { draft = it },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(Lang.settings_debug_dev_builds_token_placeholder)) },
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true,
    )
    AniTextButton(
        onClick = { onSave(draft) },
        enabled = draft.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(Lang.settings_debug_dev_builds_token_save))
    }
}
