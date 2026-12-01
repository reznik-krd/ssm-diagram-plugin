package com.reznik.krd.ssmdiagramplugin.ui.diagram.layout

import com.reznik.krd.layeredlayout.LayeredLayout
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramGraph
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramNode
import java.awt.Point
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Переводит послойную раскладку в геометрию холста и учитывает форму узлов. */
internal class LayeredLayoutEngine {

    fun arrange(graph: DiagramGraph, mode: DiagramLayoutMode): Geometry {
        val direction = if (mode == DiagramLayoutMode.LAYERED_LEFT_TO_RIGHT) {
            LayeredLayout.Direction.LEFT_TO_RIGHT
        } else {
            LayeredLayout.Direction.TOP_TO_BOTTOM
        }
        val leftOffset = if (direction == LayeredLayout.Direction.TOP_TO_BOTTOM) {
            (EdgeLabelPlacer.leftMargin(graph.edges) - LayeredLayoutDimensions.CANVAS_MARGIN).coerceAtLeast(0)
        } else {
            0
        }
        val geometry = LayeredLayout.arrange(
            nodes = graph.nodes.map { node ->
                val size = LayeredLayoutDimensions.nodeSize(node)
                LayeredLayout.Node(node.id, size.width, size.height, node.type == DiagramNode.Type.INITIAL_MARKER)
            },
            edges = graph.edges.map { edge -> LayeredLayout.Edge(edge.id, edge.source, edge.target) },
            direction = direction,
            margin = LayeredLayoutDimensions.CANVAS_MARGIN
        )
        val nodes = graph.nodes.associate { node ->
            val box = geometry.nodes.getValue(node.id)
            node.id to NodeLayout(box.x + leftOffset, box.y, box.width, box.height, node.type)
        }
        val routes = buildMap {
            for (edge in graph.edges) {
                val points = geometry.routes[edge.id] ?: continue
                val route = points.mapTo(mutableListOf()) { Point(it.x + leftOffset, it.y) }
                route[0] = attachToOutline(nodes.getValue(edge.source), route.first(), route[1])
                route[route.lastIndex] = attachToOutline(nodes.getValue(edge.target), route.last(), route[route.lastIndex - 1])
                put(edge.id, route)
            }
        }
        return Geometry(nodes, routes)
    }

    /** Уточняет точку на контуре ромба или круга. */
    private fun attachToOutline(node: NodeLayout, endpoint: Point, adjacent: Point): Point {
        if (node.type == DiagramNode.Type.STATE) return endpoint

        val center = node.center
        val vertical = endpoint.x == adjacent.x
        val along = if (vertical) endpoint.x else endpoint.y
        val middle = if (vertical) center.x else center.y
        val minimum = if (vertical) node.x else node.y
        val maximum = if (vertical) node.x + node.width else node.y + node.height
        val half = if (along < middle) middle - minimum else maximum - middle
        val offset = (abs(along - middle).toDouble() / half).coerceIn(0.0, 1.0)
        val reach = if (node.type == DiagramNode.Type.CHOICE) 1.0 - offset else sqrt(1.0 - offset * offset)
        return if (vertical) {
            val side = if (adjacent.y < endpoint.y) node.y else node.y + node.height
            Point(endpoint.x, (center.y + reach * (side - center.y)).roundToInt())
        } else {
            val side = if (adjacent.x < endpoint.x) node.x else node.x + node.width
            Point((center.x + reach * (side - center.x)).roundToInt(), endpoint.y)
        }
    }

    data class Geometry(
        val nodes: Map<String, NodeLayout>,
        val routes: Map<String, List<Point>>
    )
}
