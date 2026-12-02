package com.reznik.krd.ssmdiagramplugin.ui.diagram

import java.awt.Font
import java.awt.font.FontRenderContext
import kotlin.math.ceil

internal object DiagramTypography {
    val stateFont = Font(Font.DIALOG, Font.BOLD, 13)
    private val context = FontRenderContext(null, true, true)

    fun textWidth(text: String, font: Font): Int = ceil(font.getStringBounds(text, context).width).toInt()

    fun centeredBaseline(text: String, font: Font, top: Int, height: Int): Int {
        val metrics = font.getLineMetrics(text, context)
        return top + ((height + metrics.ascent - metrics.descent) / 2).toInt()
    }
}
