package com.reznik.krd.ssmdiagramplugin.ui.diagram.layout

import com.reznik.krd.ssmdiagramplugin.ui.diagram.DiagramDisplayOptions
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramEdge
import java.awt.Point
import java.awt.Rectangle
import java.awt.geom.Line2D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeLabelPlacerTest {
    @Test
    fun `keeps crowded horizontal labels next to their own transitions`() {
        val clusters = listOf(90, 1550)
        val nodes = clusters.flatMap { x ->
            listOf(NodeLayout(x, 90, 172, 70), NodeLayout(x + 260, 90, 172, 70))
        }
        val edges = clusters.flatMap { x ->
            (0..5).map { index ->
                DiagramEdge(
                    "$x-$index", "source-$x", "target-$x", DiagramEdge.Type.TRANSITION,
                    event = "VERY_LONG_STATE_MACHINE_TRANSITION_EVENT_$index"
                )
            }
        }
        val routes = edges.mapIndexed { index, edge ->
            val x = clusters[index / 6]
            val y = 110 + index % 6 * 6
            edge.id to listOf(Point(x + 172, y), Point(x + 260, y))
        }.toMap()
        val placer = EdgeLabelPlacer(nodes, routes)
        val labels = mutableListOf<Rectangle>()
        for (edge in edges) {
            val route = routes.getValue(edge.id)
            val label = requireNotNull(placer.place(edge, DiagramDisplayOptions()))
            assertEquals(edge.event, label.rows.single().text)
            assertEquals(route.first().y, label.anchor.y)
            assertTrue(label.anchor.x in route.first().x..route.last().x)
            assertTrue(label.anchor.x in label.bounds.x..(label.bounds.x + label.bounds.width))
            assertTrue(label.anchor.y in (label.bounds.y - 150)..(label.bounds.y + label.bounds.height + 150))
            assertTrue(labels.none(label.bounds::intersects))
            assertTrue(nodes.none { label.bounds.intersects(Rectangle(it.x, it.y, it.width, it.height)) })
            assertTrue(routes.values.none { Line2D.Double(it.first(), it.last()).intersects(label.bounds) })
            labels += label.bounds
        }
    }

    @Test
    fun `balances nearby labels beside a vertical path`() {
        val routeX = 450
        val edges = (0..5).map { index ->
            DiagramEdge("e$index", "s$index", "s${index + 1}", DiagramEdge.Type.TRANSITION, event = "EVENT_$index")
        }
        val routes = edges.mapIndexed { index, edge ->
            val y = 70 + index * 55
            edge.id to listOf(Point(routeX, y), Point(routeX, y + 36))
        }.toMap()
        val placer = EdgeLabelPlacer(emptyList(), routes)
        val labels = edges.map { requireNotNull(placer.place(it, DiagramDisplayOptions(), routeX)) }

        val leftCount = labels.count { it.bounds.x + it.bounds.width < routeX }
        assertTrue("$leftCount of ${labels.size} labels are on the left", leftCount in 2..4)
        assertTrue(labels.all { it.bounds.x + it.bounds.width < routeX || it.bounds.x > routeX })
    }
}
