/*
 * Copyright (C) 2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束.
 */

package me.him188.ani.app.ui.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import me.him188.ani.app.ui.foundation.tv.AniOutlinedTextField
import me.him188.ani.app.ui.foundation.widgets.AniAlertDialog
import me.him188.ani.app.ui.foundation.widgets.AniButton
import me.him188.ani.app.ui.foundation.widgets.AniTextButton
import me.him188.ani.app.ui.lang.Lang
import me.him188.ani.app.ui.lang.settings_debug_dev_builds_cancel
import me.him188.ani.app.ui.lang.settings_debug_dev_builds_failure_token_required
import me.him188.ani.app.ui.lang.settings_debug_dev_builds_token
import me.him188.ani.app.ui.lang.settings_debug_dev_builds_token_description
import me.him188.ani.app.ui.lang.settings_debug_dev_builds_token_placeholder
import me.him188.ani.app.ui.lang.settings_debug_dev_builds_token_save
import org.jetbrains.compose.resources.stringResource

/** 更新检查也能配置 CI Artifact 的下载凭据，不依赖开发者页面是否可见。 */
@Composable
fun CiGitHubTokenDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    AniAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Lang.settings_debug_dev_builds_token)) },
        text = {
            Column {
                Text(stringResource(Lang.settings_debug_dev_builds_failure_token_required))
                AniOutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(Lang.settings_debug_dev_builds_token_placeholder)) },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                )
                Text(stringResource(Lang.settings_debug_dev_builds_token_description))
            }
        },
        confirmButton = {
            AniButton(onClick = { onSave(draft) }, enabled = draft.isNotBlank()) {
                Text(stringResource(Lang.settings_debug_dev_builds_token_save))
            }
        },
        dismissButton = { AniTextButton(onDismiss) { Text(stringResource(Lang.settings_debug_dev_builds_cancel)) } },
    )
}
