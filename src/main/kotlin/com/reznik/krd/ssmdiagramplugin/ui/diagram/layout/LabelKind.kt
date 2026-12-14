package com.reznik.krd.ssmdiagramplugin.ui.diagram.layout

import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramEdge
import java.awt.Font
import java.awt.Point
import java.awt.Rectangle
import java.awt.font.FontRenderContext

/** Единые размеры плашек Classic для раскладки, отрисовки и областей клика. */
internal enum class LabelKind(size: Int, val padding: Int) {
    EVENT(12, 6),
    GUARD(11, 6),
    ACTION(11, 7);

    val font = Font(Font.DIALOG, Font.PLAIN, size)

    fun bounds(text: String, baseline: Point): Rectangle {
        val box = font.getStringBounds(text, context).bounds
        val width = box.width + 2 * padding
        return Rectangle(baseline.x - width / 2, baseline.y + box.y - 3, width, box.height + 6)
    }

    private companion object {
        val context = FontRenderContext(null, true, false)
    }
}

internal fun DiagramEdge.guardText(): String? = when {
    type == DiagramEdge.Type.CHOICE_BRANCH -> guard?.name ?: "otherwise"
    guard != null -> "[${guard.name}]"
    else -> null
}
