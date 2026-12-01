package com.reznik.krd.layeredlayout

import com.reznik.krd.layeredlayout.LayeredLayout.Box
import com.reznik.krd.layeredlayout.LayeredLayout.Direction
import com.reznik.krd.layeredlayout.LayeredLayout.Edge
import com.reznik.krd.layeredlayout.LayeredLayout.Node
import com.reznik.krd.layeredlayout.LayeredLayout.Point
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayeredLayoutTest {
    @Test
    fun `moves a short branch towards its fan out to reduce total edge span`() {
        val nodes = listOf("start", "one", "two", "join", "branch").map { Node(it, 121, 55) }
        val edges = listOf(
            Edge("a", "start", "one"), Edge("b", "one", "two"), Edge("c", "two", "join"),
            Edge("d", "start", "branch"), Edge("first event", "branch", "join"),
            Edge("second event", "branch", "join")
        )
        for (direction in Direction.entries) {
            val geometry = LayeredLayout.arrange(nodes, edges, direction)
            val two = geometry.nodes.getValue("two")
            val branch = geometry.nodes.getValue("branch")
            if (direction == Direction.TOP_TO_BOTTOM) assertEquals(two.y, branch.y)
            else assertEquals(two.x, branch.x)
            for (route in geometry.routes.values) {
                for ((a, b) in route.zipWithNext()) {
                    assertTrue(geometry.nodes.values.none { crossesInterior(a, b, it) })
                }
            }
        }
    }

    @Test
    fun `routes branching components and cycles in both directions`() {
        val nodes = listOf(
            Node("finish", 110, 48), Node("task", 120, 40), Node("choice", 72, 76),
            Node("start", 16, 16, preferredRoot = true), Node("other", 80, 40), Node("isolated", 90, 40)
        )
        val edges = listOf(
            Edge("begin", "start", "task"), Edge("check", "task", "choice"),
            Edge("check-again", "task", "choice"), Edge("accept", "choice", "finish"),
            Edge("skip", "task", "finish"), Edge("return", "finish", "task"),
            Edge("retry", "task", "task"), Edge("poll", "task", "task"),
            Edge("alternate", "other", "finish"), Edge("missing", "finish", "unknown")
        )

        for (direction in Direction.entries) {
            val layout = LayeredLayout.arrange(nodes, edges, direction, margin = 60)
            val boxes = layout.nodes
            assertEquals(nodes.map(Node::id).toSet(), boxes.keys)
            assertEquals(edges.dropLast(1).map(Edge::id).toSet(), layout.routes.keys)
            assertEquals(layout, LayeredLayout.arrange(nodes, edges, direction, margin = 60))
            nodes.forEach { node ->
                val box = boxes.getValue(node.id)
                assertEquals(node.width, box.width)
                assertEquals(node.height, box.height)
                assertTrue(box.x >= 60 && box.y >= 60)
            }
            edges.dropLast(1).forEach { edge ->
                val route = layout.routes.getValue(edge.id)
                assertTrue(route.size >= 2)
                assertTrue(onBorder(route.first(), boxes.getValue(edge.source)))
                assertTrue(onBorder(route.last(), boxes.getValue(edge.target)))
                route.zipWithNext().forEach { (a, b) ->
                    assertTrue("${edge.id} has an invalid segment", a != b && (a.x == b.x || a.y == b.y))
                    boxes.forEach { (id, box) ->
                        assertTrue("${edge.id} crosses $id", !crossesInterior(a, b, box))
                    }
                }
            }
            assertTrue(layout.routes.getValue("check") != layout.routes.getValue("check-again"))
            assertTrue(layout.routes.getValue("retry") != layout.routes.getValue("poll"))
            val progression = listOf("start", "task", "choice", "finish").map {
                val box = boxes.getValue(it)
                if (direction == Direction.LEFT_TO_RIGHT) box.x else box.y
            }
            assertTrue(progression.zipWithNext().all { (source, target) -> source < target })
        }
    }

    @Test
    fun `handles empty and disconnected graphs`() {
        val direction = Direction.TOP_TO_BOTTOM
        assertEquals(LayeredLayout.Geometry(emptyMap(), emptyMap()), LayeredLayout.arrange(emptyList(), emptyList(), direction))

        val nodes = listOf(Node("first", 100, 40), Node("second", 120, 50))
        val boxes = LayeredLayout.arrange(nodes, emptyList(), direction).nodes
        val first = boxes.getValue("first")
        val second = boxes.getValue("second")
        assertEquals(first.y, second.y)
        assertTrue(first.x + first.width < second.x)
    }

    @Test
    fun `keeps a free lane straight across differently sized intermediate layers`() {
        val nodes = listOf(
            Node("start", 200, 120), Node("one", 150, 100), Node("two", 280, 180),
            Node("three", 100, 60), Node("finish", 200, 120)
        )
        val edges = nodes.zipWithNext { source, target -> Edge(source.id, source.id, target.id) } +
            Edge("shortcut", "start", "finish")

        for (direction in Direction.entries) {
            val layout = LayeredLayout.arrange(nodes, edges, direction)
            val route = layout.routes.getValue("shortcut")
            assertTrue("$direction: $route", route.size <= 6)
            route.zipWithNext().forEach { (a, b) ->
                assertTrue(a.x == b.x || a.y == b.y)
                assertTrue(layout.nodes.values.none { crossesInterior(a, b, it) })
            }
        }
    }

    private fun onBorder(point: Point, box: Box): Boolean =
        point.x in box.x..(box.x + box.width) && point.y in box.y..(box.y + box.height) &&
            (point.x == box.x || point.x == box.x + box.width || point.y == box.y || point.y == box.y + box.height)

    private fun crossesInterior(a: Point, b: Point, box: Box): Boolean = if (a.x == b.x) {
        a.x > box.x && a.x < box.x + box.width &&
            minOf(a.y, b.y) < box.y + box.height && maxOf(a.y, b.y) > box.y
    } else {
        a.y > box.y && a.y < box.y + box.height &&
            minOf(a.x, b.x) < box.x + box.width && maxOf(a.x, b.x) > box.x
    }
}
