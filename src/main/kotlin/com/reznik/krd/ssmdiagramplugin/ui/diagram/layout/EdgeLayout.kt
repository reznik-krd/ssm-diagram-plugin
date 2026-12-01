package com.reznik.krd.ssmdiagramplugin.ui.diagram.layout

import java.awt.Font
import java.awt.Point
import java.awt.Rectangle

/** Маршрут перехода и геометрия его подписей в выбранном режиме. */
data class EdgeLayout(
    val points: List<Point>,
    val eventLabelPosition: Point? = null,
    val guardLabelPosition: Point? = null,
    val actionLabelPositions: List<Point> = emptyList(),
    val labels: EdgeLabelLayout? = null
)

data class EdgeLabelLayout(
    val bounds: Rectangle,
    val anchor: Point,
    val rows: List<Row>
) {
    data class Row(
        val text: String,
        val kind: Kind,
        val bounds: Rectangle,
        val baseline: Int,
        val actionIndex: Int? = null
    )

    enum class Kind(val font: Font) {
        EVENT(Font(Font.DIALOG, Font.BOLD, 12)),
        GUARD(Font(Font.DIALOG, Font.PLAIN, 11)),
        ACTION(Font(Font.DIALOG, Font.PLAIN, 11))
    }
}
