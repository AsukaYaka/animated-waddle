/*
 * Copyright (C) 2027 OpenAni and contributors.
 *
 * Use of this source code is governed by the GNU AGPLv3 license.
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.foundation.tv.nativeview

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

/** A contrasting keyline stays visible on both bright and dark poster art. */
internal class TvNativePosterFocusOutline(private val style: TvNativeWallStyle) {
    private val bounds = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).also { it.style = Paint.Style.STROKE }

    fun draw(canvas: Canvas, width: Int, height: Int, focus: Float) {
        val stroke = style.focusOutlineWidthPx
        if (stroke <= 0f || focus <= 0f || width <= 0 || height <= 0) return
        val contrast = stroke * 0.5f
        val inset = (stroke + contrast) / 2f
        bounds.set(inset, inset, width - inset, height - inset)
        val radius = (style.cornerPx - inset).coerceAtLeast(0f)
        paint.strokeWidth = stroke + contrast
        paint.color = Color.BLACK
        paint.alpha = (180 * focus.coerceIn(0f, 1f)).toInt()
        canvas.drawRoundRect(bounds, radius, radius, paint)
        paint.strokeWidth = stroke
        paint.color = style.focusOutlineColor
        paint.alpha = (Color.alpha(style.focusOutlineColor) * focus.coerceIn(0f, 1f)).toInt()
        canvas.drawRoundRect(bounds, radius, radius, paint)
    }
}
