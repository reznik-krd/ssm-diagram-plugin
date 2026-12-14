package com.reznik.krd.ssmdiagramplugin.ui.diagram.layout

import com.reznik.krd.ssmdiagramplugin.ui.diagram.DiagramDisplayOptions
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramGraph
import java.awt.Dimension
import java.awt.Point
import java.awt.Rectangle

/** Границы Classic после маршрутизации, включая подписи обратных переходов. */
internal fun classicCanvas(
    graph: DiagramGraph,
    nodes: Map<String, NodeLayout>,
    edges: Map<String, EdgeLayout>,
    options: DiagramDisplayOptions
): DiagramLayout {
    val bounds = Rectangle(0, 0, -1, -1)
    nodes.values.forEach { bounds.add(Rectangle(it.x, it.y, it.width, it.height)) }
    for (edge in graph.edges) {
        val route = edges[edge.id] ?: continue
        route.points.forEach(bounds::add)
        route.labels?.let { bounds.add(it.bounds) }
        if (!options.hideEvents && edge.event != null && route.eventLabelPosition != null) {
            bounds.add(LabelKind.EVENT.bounds(edge.event, route.eventLabelPosition))
        }
        val guard = edge.guardText()
        if (!options.hideGuards && guard != null && route.guardLabelPosition != null) {
            bounds.add(LabelKind.GUARD.bounds(guard, route.guardLabelPosition))
        }
        if (!options.hideActions) {
            edge.actions.zip(route.actionLabelPositions).forEach { (action, position) ->
                bounds.add(LabelKind.ACTION.bounds("⚡ ${action.action.name}", position))
            }
        }
    }

    val margin = LayoutDimensions.CANVAS_MARGIN
    val dx = (margin - bounds.x).coerceAtLeast(0)
    val dy = (margin - bounds.y).coerceAtLeast(0)
    val size = Dimension(
        maxOf(bounds.x + bounds.width + dx + margin, 600),
        maxOf(bounds.y + bounds.height + dy + margin, 500)
    )
    if (dx == 0 && dy == 0) return DiagramLayout(nodes, edges, size, options = options)

    // При выходе за левый или верхний край переносим всю схему на один вектор.
    fun Point.shift() = Point(x + dx, y + dy)
    fun Rectangle.shift() = Rectangle(x + dx, y + dy, width, height)
    return DiagramLayout(
        nodes = nodes.mapValues { (_, node) -> node.copy(x = node.x + dx, y = node.y + dy) },
        edges = edges.mapValues { (_, edge) ->
            edge.copy(
                points = edge.points.map { it.shift() },
                eventLabelPosition = edge.eventLabelPosition?.shift(),
                guardLabelPosition = edge.guardLabelPosition?.shift(),
                actionLabelPositions = edge.actionLabelPositions.map { it.shift() },
                labels = edge.labels?.let { card ->
                    card.copy(
                        bounds = card.bounds.shift(),
                        anchor = card.anchor.shift(),
                        rows = card.rows.map { it.copy(bounds = it.bounds.shift(), baseline = it.baseline + dy) }
                    )
                }
            )
        },
        size = size,
        options = options
    )
}
