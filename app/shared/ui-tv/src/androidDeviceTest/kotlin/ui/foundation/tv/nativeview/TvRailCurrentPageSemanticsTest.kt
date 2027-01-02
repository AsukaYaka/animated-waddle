/*
 * Copyright (C) 2027 OpenAni and contributors.
 *
 * Use of this source code is governed by the GNU AGPLv3 license.
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.foundation.tv.nativeview

import android.view.KeyEvent
import android.widget.FrameLayout
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import me.him188.ani.app.ui.foundation.session.TvNavRailItem
import me.him188.ani.app.ui.foundation.session.TvNavigationSideRail
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 当前页面的选择状态不随方向键焦点改变, 收起时的图标也带有可读名称. */
class TvRailCurrentPageSemanticsTest {
    private val host = TvNativeTestHost()
    private val entry = FocusRequester()
    private lateinit var compose: ComposeView

    @BeforeTest
    fun setUp() {
        host.launch()
        host.onMain {
            compose = ComposeView(host.activity)
            host.root.addView(compose, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            compose.setContent {
                TvNavigationSideRail(
                    selfInfo = null,
                    onAvatarClick = {},
                    items = listOf(
                        TvNavRailItem(
                            icon = Icons.Rounded.Star,
                            label = CURRENT_PAGE,
                            selected = true,
                            focusRequester = entry,
                            onClick = {},
                        ),
                        TvNavRailItem(icon = Icons.Rounded.Star, label = OTHER_PAGE, onClick = {}),
                    ),
                    modifier = Modifier,
                )
            }
        }
        host.waitUntil("rail items are composed") { item(CURRENT_PAGE) != null && item(OTHER_PAGE) != null }
        host.onMain { entry.requestFocus() }
        host.waitUntil("entry item has focus") { item(CURRENT_PAGE)?.config?.getOrNull(SemanticsProperties.Focused) == true }
    }

    @AfterTest
    fun tearDown() = host.close()

    @Test
    fun `moving focus keeps the current page selected`() {
        host.press(KeyEvent.KEYCODE_DPAD_DOWN)
        host.waitUntil("focus moves to the other page") { item(OTHER_PAGE)?.config?.getOrNull(SemanticsProperties.Focused) == true }
        host.onMain {
            assertTrue(item(CURRENT_PAGE)!!.config[SemanticsProperties.Selected])
            assertFalse(item(OTHER_PAGE)!!.config[SemanticsProperties.Selected])
            assertFalse(item(CURRENT_PAGE)!!.config.getOrNull(SemanticsProperties.Focused) == true)
        }
    }

    private fun item(label: String): SemanticsNode? {
        val root = (compose.getChildAt(0) as? ViewRootForTest)?.semanticsOwner?.unmergedRootSemanticsNode ?: return null
        return (listOf(root) + root.descendants()).firstOrNull {
            label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() &&
                it.config.getOrNull(SemanticsProperties.Selected) != null
        }
    }

    private fun SemanticsNode.descendants(): List<SemanticsNode> = children.flatMap { listOf(it) + it.descendants() }

    private companion object {
        const val CURRENT_PAGE = "Following"
        const val OTHER_PAGE = "Discover"
    }
}
