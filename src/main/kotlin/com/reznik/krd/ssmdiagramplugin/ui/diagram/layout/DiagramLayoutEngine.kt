package com.reznik.krd.ssmdiagramplugin.ui.diagram.layout

import com.reznik.krd.ssmdiagramplugin.ui.diagram.DiagramDisplayOptions
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramGraph
import java.awt.Dimension

/** Собирает видимую диаграмму из геометрии выбранной раскладки. */
internal class DiagramLayoutEngine {
    private val classic = HierarchicalLayoutEngine()
    private val layered = LayeredLayoutEngine()
    private var cachedLayeredLayout: CachedLayeredLayout? = null

    fun layout(graph: DiagramGraph, options: DiagramDisplayOptions, mode: DiagramLayoutMode): DiagramLayout {
        if (mode == DiagramLayoutMode.CLASSIC) return classic.layout(graph, options)

        val visibleEdges = graph.edges.filter { options.shows(it.type) }
        val geometry = geometryFor(graph, mode)
        val nodes = geometry.nodes.filterValues { options.shows(it.type) }
        val routes = visibleEdges.mapNotNull { edge -> geometry.routes[edge.id]?.let { edge.id to it } }.toMap()
        val labelPlacer = EdgeLabelPlacer(nodes.values, routes)
        val edges = buildMap {
            visibleEdges.forEach { edge ->
                val points = routes[edge.id] ?: return@forEach
                val sideCenter = if (mode == DiagramLayoutMode.LAYERED_TOP_TO_BOTTOM) {
                    val sourceX = nodes[edge.source]?.center?.x ?: points.first().x
                    val targetX = nodes[edge.target]?.center?.x ?: points.last().x
                    (sourceX + targetX) / 2
                } else {
                    null
                }
                put(edge.id, EdgeLayout(points, labels = labelPlacer.place(edge, options, sideCenter)))
            }
        }

        return DiagramLayout(
            nodes = nodes,
            edges = edges,
            size = canvasSize(nodes, edges),
            mode = mode,
            options = options
        )
    }

    fun clear() {
        cachedLayeredLayout = null
    }

    private fun geometryFor(graph: DiagramGraph, mode: DiagramLayoutMode): LayeredLayoutEngine.Geometry {
        cachedLayeredLayout?.let {
            if (it.graph === graph && it.mode == mode) return it.geometry
        }
        return layered.arrange(graph, mode).also { cachedLayeredLayout = CachedLayeredLayout(graph, mode, it) }
    }

    private fun canvasSize(nodes: Map<String, NodeLayout>, edges: Map<String, EdgeLayout>): Dimension {
        var maxX = nodes.values.maxOfOrNull { it.x + it.width } ?: 0
        var maxY = nodes.values.maxOfOrNull { it.y + it.height } ?: 0
        for (edge in edges.values) {
            for (point in edge.points) {
                maxX = maxOf(maxX, point.x)
                maxY = maxOf(maxY, point.y)
            }
            edge.labels?.bounds?.let { bounds ->
                maxX = maxOf(maxX, bounds.x + bounds.width)
                maxY = maxOf(maxY, bounds.y + bounds.height)
            }
        }
        return Dimension(
            maxOf(maxX + LayeredLayoutDimensions.CANVAS_MARGIN, 600),
            maxOf(maxY + LayeredLayoutDimensions.CANVAS_MARGIN, 500)
        )
    }

    private data class CachedLayeredLayout(
        val graph: DiagramGraph,
        val mode: DiagramLayoutMode,
        val geometry: LayeredLayoutEngine.Geometry
    )
}
