package com.reznik.krd.ssmdiagramplugin.ui.diagram.layout

import com.reznik.krd.ssmdiagramplugin.ui.diagram.DiagramDisplayOptions
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramEdge
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramGraph
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramNode
import java.awt.Rectangle
import java.awt.geom.Line2D
import org.junit.Assert.*
import org.junit.Test

class ClassicSelfLoopTest {
    private fun layout(vararg events: String): DiagramLayout {
        val state = DiagramNode("A", "A", "A", DiagramNode.Type.STATE)
        val edges = events.map { DiagramEdge(it, "A", "A", DiagramEdge.Type.TRANSITION, event = it) }
        return HierarchicalLayoutEngine().layout(DiagramGraph(listOf(state), edges), DiagramDisplayOptions())
    }

    @Test fun loopAndLabelStayOutsideState() {
        val layout = layout("RETRY")
        val node = layout.nodes.getValue("A")
        val inside = Rectangle(node.x + 1, node.y + 1, node.width - 2, node.height - 2)
        val edge = layout.edges.getValue("RETRY")
        assertEquals(node.right.x, edge.points.first().x)
        assertEquals(node.top.y, edge.points.last().y)
        assertTrue(edge.points.size >= 4)
        for ((a, b) in edge.points.zipWithNext()) {
            assertTrue(a.x == b.x || a.y == b.y)
            assertFalse(Line2D.Double(a, b).intersects(inside))
        }
        assertFalse(inside.contains(requireNotNull(edge.eventLabelPosition)))
    }

    @Test fun parallelLoopsUseSeparatePorts() {
        val edges = layout("RETRY", "POLL").edges.values
        assertEquals(2, edges.map { it.points.first() }.distinct().size)
        assertEquals(2, edges.map { it.points.last() }.distinct().size)
    }
}
