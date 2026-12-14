package com.reznik.krd.ssmdiagramplugin.ui.diagram.layout

import com.reznik.krd.ssmdiagramplugin.export.SvgDiagramExporter
import com.reznik.krd.ssmdiagramplugin.ui.diagram.DiagramDisplayOptions
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.DiagramHitRegistry
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.DiagramInteractionState
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramEdge
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramGraph
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramNode
import com.reznik.krd.ssmdiagramplugin.ui.diagram.render.DiagramRenderer
import java.awt.Rectangle
import java.awt.image.BufferedImage
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class ClassicCanvasBoundsTest {
    private val nodes = listOf("A", "B", "C").map { DiagramNode(it, it, it, DiagramNode.Type.STATE) }

    private fun edge(event: String, from: String, to: String) =
        DiagramEdge(event, from, to, DiagramEdge.Type.TRANSITION, event = event)

    private fun render(graph: DiagramGraph, event: String): DiagramLayout {
        val layout = HierarchicalLayoutEngine().layout(graph, DiagramDisplayOptions())
        val registry = DiagramHitRegistry()
        val g = BufferedImage(layout.size.width, layout.size.height, BufferedImage.TYPE_INT_ARGB).createGraphics()
        try {
            DiagramRenderer(DiagramInteractionState(), registry).render(g, graph, layout)
        } finally {
            g.dispose()
        }
        val area = registry.eventAreas.getValue(event)
        assertTrue("Label $area outside ${layout.size}", Rectangle(layout.size).contains(area))
        return layout
    }

    @Test fun backwardEventFitsExportedCanvas() {
        val event = "RETURN_TO_PREVIOUS_STATE"
        val graph = DiagramGraph(nodes, listOf(edge("BEGIN", "A", "B"), edge("START", "A", "C"), edge(event, "C", "A")))
        val layout = render(graph, event)
        val svg = Files.createTempFile("backward-event", ".svg")
        try {
            SvgDiagramExporter().export(svg, graph, layout)
            val text = Files.readString(svg)
            assertTrue(text.contains(event))
            assertTrue(text.substringAfter("<svg").substringBefore(">").contains("width=\"${layout.size.width}\""))
        } finally {
            Files.deleteIfExists(svg)
        }
    }

    @Test fun wideLabelShiftsNodesAndRouteTogetherOnlyWhenVisible() {
        val event = "W".repeat(150)
        val graph = DiagramGraph(nodes.take(2), listOf(edge(event, "A", "B")))
        val layout = render(graph, event)
        val hidden = HierarchicalLayoutEngine().layout(graph, DiagramDisplayOptions(hideEvents = true))
        assertTrue(layout.size.width > hidden.size.width)
        val dx = layout.nodes.getValue("A").x - hidden.nodes.getValue("A").x
        assertTrue(dx > 0)
        val points = layout.edges.getValue(event).points
        assertEquals(hidden.edges.getValue(event).points.map { it.x + dx }, points.map { it.x })
    }
}
