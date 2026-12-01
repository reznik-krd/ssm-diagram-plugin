package com.reznik.krd.layeredlayout

/** Lays out a directed graph with rectangular nodes and orthogonal edge routes. */
object LayeredLayout {
    enum class Direction { TOP_TO_BOTTOM, LEFT_TO_RIGHT }

    data class Node(val id: String, val width: Int, val height: Int, val preferredRoot: Boolean = false)
    data class Edge(val id: String, val source: String, val target: String)
    data class Point(val x: Int, val y: Int)
    data class Box(val x: Int, val y: Int, val width: Int, val height: Int)
    data class Geometry(val nodes: Map<String, Box>, val routes: Map<String, List<Point>>)

    /** IDs must be unique in their respective lists. Edges with missing endpoints are skipped. */
    fun arrange(nodes: List<Node>, edges: List<Edge>, direction: Direction, margin: Int = 0): Geometry {
        require(margin >= 0)
        require(nodes.all { it.width > 0 && it.height > 0 })
        val byId = nodes.associateBy(Node::id)
        require(byId.size == nodes.size)
        val validEdges = edges.filter { it.source in byId && it.target in byId }
        require(validEdges.distinctBy(Edge::id).size == validEdges.size)

        val horizontal = direction == Direction.LEFT_TO_RIGHT
        val inputOrder = nodes.mapIndexed { i, node -> node.id to i }.toMap()
        val outgoing = validEdges.groupBy(Edge::source)
        val incoming = validEdges.groupBy(Edge::target)
        val boxes = linkedMapOf<String, Box>()
        val routes = linkedMapOf<String, List<Point>>()
        var x = margin
        val remaining = byId.keys.toMutableSet()
        for (root in nodes) {
            if (root.id !in remaining) continue
            val component = collectComponent(root.id, remaining, outgoing, incoming)
                .sortedBy(inputOrder::getValue).map(byId::getValue)
            val componentEdges = component.flatMap { outgoing[it.id].orEmpty() }
            val (ranks, feedback) = LayerRanking(component, componentEdges).assign()
            val drawingNodes = if (horizontal) component.map { it.copy(width = it.height, height = it.width) } else component
            val drawing = LayeredComponent(drawingNodes, componentEdges, ranks, feedback)
            val right = drawing.place(x, margin, boxes, routes)
            x = right + COMPONENT_GAP
        }
        return if (horizontal) {
            Geometry(
                boxes.mapValues { (_, box) -> Box(box.y, box.x, box.height, box.width) },
                routes.mapValues { (_, route) -> route.map { Point(it.y, it.x) } }
            )
        } else {
            Geometry(boxes, routes)
        }
    }

    private fun collectComponent(
        root: String,
        remaining: MutableSet<String>,
        outgoing: Map<String, List<Edge>>,
        incoming: Map<String, List<Edge>>
    ): List<String> {
        val queue = ArrayDeque<String>()
        val component = mutableListOf<String>()
        remaining.remove(root)
        queue.addLast(root)
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            component += id
            outgoing[id].orEmpty().forEach { if (remaining.remove(it.target)) queue.addLast(it.target) }
            incoming[id].orEmpty().forEach { if (remaining.remove(it.source)) queue.addLast(it.source) }
        }
        return component
    }

    private const val COMPONENT_GAP = 64
}
