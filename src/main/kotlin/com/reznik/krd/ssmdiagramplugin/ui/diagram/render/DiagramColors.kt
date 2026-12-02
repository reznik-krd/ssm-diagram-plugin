package com.reznik.krd.ssmdiagramplugin.ui.diagram.render

import com.intellij.ui.JBColor
import java.awt.Color

/** Цветовая палитра диаграммы для светлой и тёмной тем IntelliJ IDEA. */
internal object DiagramColors {
    val CANVAS = color(0xF6F8FC, 0x20242C)

    val CLASSIC_STATE = NodePalette(
        background = color(0xE4F4E9, 0x193D34),
        border = color(0x50A875, 0x42AE87),
        text = color(0x256C45, 0x9BE5C3),
        hoverBorder = color(0x349766, 0x70D6A5)
    )
    val CLASSIC_CHOICE = NodePalette(
        background = color(0xFFE6D5, 0x4A2A1F),
        border = color(0xE67E22, 0xFF9A3C),
        text = color(0x8A4312, 0xFFD2A6),
        hoverBorder = color(0xC96A16, 0xFFB16B)
    )
    val LAYERED_STATE = NodePalette(
        background = color(0xFFFFFF, 0x2B313D),
        border = color(0x8797B0, 0x7386A0),
        text = color(0x23324D, 0xE4ECF9),
        hoverBorder = color(0x476C9A, 0xA0BBDE)
    )
    val LAYERED_CHOICE = NodePalette(
        background = color(0xFFF2DB, 0x422F21),
        border = color(0xB7792B, 0xE5AA5C),
        text = color(0x73440B, 0xF7D6A3),
        hoverBorder = color(0x92560D, 0xFFC679)
    )

    val CLASSIC_EDGE = color(0x8291A6, 0x879AB3)
    val CLASSIC_SELECTED_LABEL_BACKGROUND = color(0xE1EEFC, 0x304152)

    val EDGE = color(0x647693, 0x94A7C1)
    val LABEL_BACKGROUND = color(0xFFFFFF, 0x2A303B)
    val LABEL_BORDER = color(0xC0CBDA, 0x62738B)
    val HOVER_LABEL_BACKGROUND = color(0xE8F0FC, 0x354963)
    val GUARD_TEXT = color(0x81500E, 0xF0BE79)
    val ACTION_TEXT = color(0x6546A1, 0xCFBBFF)

    val SELECTED_BORDER = color(0x2383E2, 0x66B2FF)
    val SELECTED_TEXT = color(0x1765AD, 0xA4D3FF)
    val SELECTED_LABEL_BACKGROUND = color(0xE4EFFF, 0x273B54)
    val SELECTED_STATE_BACKGROUND = color(0xDBEDFF, 0x24445A)
    val SELECTED_STATE_TEXT = color(0x14558A, 0xC7E3FF)

    val INCOMING_STATE_BACKGROUND = color(0xDCF5E8, 0x2B4438)
    val INCOMING_STATE_BORDER = color(0x39A66D, 0x52C78C)
    val INCOMING_STATE_TEXT = color(0x216943, 0xAEF3C9)

    const val UNFOCUSED_OPACITY = 0.35f
    const val INCOMING_NODE_BORDER_WIDTH = 2.2f

    data class NodePalette(val background: Color, val border: Color, val text: Color, val hoverBorder: Color)

    private fun color(light: Int, dark: Int) = JBColor(Color(light), Color(dark))
}
