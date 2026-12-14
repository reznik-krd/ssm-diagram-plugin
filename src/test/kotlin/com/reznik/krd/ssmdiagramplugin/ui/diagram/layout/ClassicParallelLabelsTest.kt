package com.reznik.krd.ssmdiagramplugin.ui.diagram.layout

import com.reznik.krd.ssmdiagramplugin.ui.diagram.DiagramDisplayOptions
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.DiagramHitRegistry
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.DiagramInteractionState
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramEdge
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramGraph
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramNode
import com.reznik.krd.ssmdiagramplugin.ui.diagram.render.DiagramRenderer
import java.awt.Rectangle
import java.awt.image.BufferedImage
import org.junit.Assert.*
import org.junit.Test

class ClassicParallelLabelsTest {
    private val graph = DiagramGraph(
        listOf("A", "B").map { DiagramNode(it, it, it, DiagramNode.Type.STATE) },
        listOf("START_MANUALLY", "START_AUTOMATICALLY").map {
            DiagramEdge(it, "A", "B", DiagramEdge.Type.TRANSITION, event = it)
        }
    )

    @Test fun parallelEventsHaveSeparateClickableAreas() {
        val layout = HierarchicalLayoutEngine().layout(graph, DiagramDisplayOptions())
        val registry = DiagramHitRegistry()
        val g = BufferedImage(layout.size.width, layout.size.height, BufferedImage.TYPE_INT_ARGB).createGraphics()
        try {
            DiagramRenderer(DiagramInteractionState(), registry).render(g, graph, layout)
        } finally {
            g.dispose()
        }
        val areas = registry.eventAreas
        assertFalse(areas.getValue("START_MANUALLY").intersects(areas.getValue("START_AUTOMATICALLY")))
        for ((id, area) in areas) {
            assertEquals(area, layout.edges.getValue(id).labels?.rows?.single()?.bounds)
            assertTrue(Rectangle(layout.size).contains(area))
        }
    }

    @Test fun hidingEventsKeepsBothRoutesWithoutCards() {
        val layout = HierarchicalLayoutEngine().layout(graph, DiagramDisplayOptions(hideEvents = true))
        assertEquals(2, layout.edges.size)
        assertTrue(layout.edges.values.all { it.labels == null && it.eventLabelPosition == null })
    }
}
