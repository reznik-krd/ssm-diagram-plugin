package com.reznik.krd.ssmdiagramplugin.ui.diagram.layout

import com.reznik.krd.ssmdiagramplugin.ui.diagram.DiagramTypography
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramNode
import java.awt.Dimension

/** Размеры состояний и интервалы автоматической раскладки графа. */
internal object LayeredLayoutDimensions {
    const val NODE_WIDTH = 180
    const val NODE_HEIGHT = 54
    const val INITIAL_SIZE = 16
    const val END_SIZE = 20
    const val CANVAS_MARGIN = 68

    fun nodeSize(node: DiagramNode): Dimension = when (node.type) {
        DiagramNode.Type.CHOICE -> ChoiceNodeLayoutCalculator.calculate(node.label)
        DiagramNode.Type.INITIAL_MARKER -> Dimension(INITIAL_SIZE, INITIAL_SIZE)
        DiagramNode.Type.END_MARKER -> Dimension(END_SIZE, END_SIZE)
        DiagramNode.Type.STATE -> Dimension(
            maxOf(NODE_WIDTH, DiagramTypography.textWidth(node.label, DiagramTypography.stateFont) + 32),
            NODE_HEIGHT
        )
    }
}
