package com.reznik.krd.ssmdiagramplugin.ui.diagram.render

import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.ActionHitArea
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.ActionKey
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.DiagramFocus
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.DiagramHitRegistry
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.DiagramInteractionState
import com.reznik.krd.ssmdiagramplugin.ui.diagram.layout.DiagramLayout
import com.reznik.krd.ssmdiagramplugin.ui.diagram.layout.EdgeLabelLayout
import com.reznik.krd.ssmdiagramplugin.ui.diagram.layout.EdgeLabelLayout.Kind
import com.reznik.krd.ssmdiagramplugin.ui.diagram.layout.EdgeLayout
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramGraph
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Graphics2D
import java.awt.Point
import java.awt.geom.Path2D
import kotlin.math.hypot

/** Отрисовывает маршруты переходов и их интерактивные подписи. */
internal class LayeredEdgeRenderer(
    private val interaction: DiagramInteractionState,
    private val hitRegistry: DiagramHitRegistry
) {
    fun render(g2: Graphics2D, graph: DiagramGraph, layout: DiagramLayout, focus: DiagramFocus?) {
        val selectedTargets = graph.nodes.asSequence()
            .filter { it.logicalId == interaction.selectedNodeLogicalId }
            .map { it.id }.toSet()
        val edges = graph.edges.mapNotNull { edge ->
            val geometry = layout.edges[edge.id] ?: return@mapNotNull null
            val selected = edge.id == interaction.selectedEdgeId || edge.target in selectedTargets
            val muted = !selected && focus != null && !focus.isFocusedEdge(edge.id)
            RenderedEdge(edge.id, geometry, selected, muted)
        }.sortedBy { it.selected }

        val graphics = g2.create() as Graphics2D
        try {
            // Подписи рисуются поверх всех путей, включая выделенный переход.
            edges.forEach { edge ->
                graphics.composite = if (edge.muted) MUTED_COMPOSITE else g2.composite
                drawRoute(graphics, edge)
            }
            edges.forEach { edge ->
                val labels = edge.layout.labels ?: return@forEach
                graphics.composite = if (edge.muted) MUTED_COMPOSITE else g2.composite
                drawLabels(graphics, edge.id, edge.selected, labels)
            }
        } finally {
            graphics.dispose()
        }
    }

    private fun drawRoute(g2: Graphics2D, edge: RenderedEdge) {
        val points = edge.layout.points
        val end = points.lastOrNull() ?: return
        val beforeEnd = points.asReversed().firstOrNull { it != end } ?: return

        g2.color = if (edge.selected) DiagramColors.SELECTED_BORDER else DiagramColors.EDGE
        g2.stroke = if (edge.selected) SELECTED_STROKE else EDGE_STROKE
        val path = Path2D.Double()
        path.moveTo(points.first().x.toDouble(), points.first().y.toDouble())
        points.drop(1).forEach { point -> path.lineTo(point.x.toDouble(), point.y.toDouble()) }
        g2.draw(path)
        drawArrowHead(g2, beforeEnd, end)

        edge.layout.labels?.let { drawConnector(g2, it) }
    }

    fun drawConnector(g2: Graphics2D, labels: EdgeLabelLayout) {
        val bounds = labels.bounds
        val anchor = labels.anchor
        val x = anchor.x.coerceIn(bounds.x, bounds.x + bounds.width)
        val y = anchor.y.coerceIn(bounds.y, bounds.y + bounds.height)
        g2.stroke = LABEL_CONNECTOR_STROKE
        g2.drawLine(anchor.x, anchor.y, x, y)
    }

    fun drawLabels(g2: Graphics2D, edgeId: String, selected: Boolean, labels: EdgeLabelLayout) {
        val bounds = labels.bounds
        g2.color = if (selected) DiagramColors.SELECTED_LABEL_BACKGROUND else DiagramColors.LABEL_BACKGROUND
        g2.fillRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, LABEL_ARC, LABEL_ARC)
        g2.color = if (selected) DiagramColors.SELECTED_BORDER else DiagramColors.LABEL_BORDER
        g2.stroke = LABEL_BORDER_STROKE
        g2.drawRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, LABEL_ARC, LABEL_ARC)

        labels.rows.forEach { row ->
            val area = row.bounds
            if (registerLabelAndCheckHover(edgeId, row)) {
                g2.color = DiagramColors.HOVER_LABEL_BACKGROUND
                g2.fillRoundRect(area.x, area.y, area.width, area.height, LABEL_ARC, LABEL_ARC)
            }
            g2.font = row.kind.font
            g2.color = when {
                selected -> DiagramColors.SELECTED_TEXT
                row.kind == Kind.GUARD -> DiagramColors.GUARD_TEXT
                row.kind == Kind.ACTION -> DiagramColors.ACTION_TEXT
                else -> DiagramColors.LAYERED_STATE.text
            }
            g2.drawString(row.text, area.x + 7, row.baseline)
        }
    }

    private fun registerLabelAndCheckHover(edgeId: String, row: EdgeLabelLayout.Row): Boolean =
        when (row.kind) {
            Kind.EVENT -> {
                hitRegistry.eventAreas[edgeId] = row.bounds
                edgeId == interaction.hoveredEventEdgeId
            }
            Kind.GUARD -> {
                hitRegistry.guardAreas[edgeId] = row.bounds
                edgeId == interaction.hoveredGuardEdgeId
            }
            Kind.ACTION -> {
                val index = checkNotNull(row.actionIndex)
                hitRegistry.actionAreas += ActionHitArea(edgeId, index, row.bounds)
                interaction.hoveredAction == ActionKey(edgeId, index)
            }
        }

    private fun drawArrowHead(g2: Graphics2D, from: Point, to: Point) {
        val dx = (to.x - from.x).toDouble()
        val dy = (to.y - from.y).toDouble()
        val length = hypot(dx, dy)
        val ux = dx / length
        val uy = dy / length
        val arrowLength = minOf(10.0, length)
        val halfWidth = arrowLength * 0.4
        val baseX = to.x - ux * arrowLength
        val baseY = to.y - uy * arrowLength
        val arrow = Path2D.Double()
        arrow.moveTo(to.x.toDouble(), to.y.toDouble())
        arrow.lineTo(baseX - uy * halfWidth, baseY + ux * halfWidth)
        arrow.lineTo(baseX + uy * halfWidth, baseY - ux * halfWidth)
        arrow.closePath()
        g2.fill(arrow)
    }

    private data class RenderedEdge(val id: String, val layout: EdgeLayout, val selected: Boolean, val muted: Boolean)

    private companion object {
        const val LABEL_ARC = 12
        val EDGE_STROKE = BasicStroke(EdgeRenderDimensions.NORMAL_EDGE_WIDTH, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        val SELECTED_STROKE = BasicStroke(EdgeRenderDimensions.SELECTED_EDGE_WIDTH, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        val LABEL_CONNECTOR_STROKE = BasicStroke(1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, floatArrayOf(2f, 3f), 0f)
        val LABEL_BORDER_STROKE = BasicStroke(1f)
        val MUTED_COMPOSITE = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, DiagramColors.UNFOCUSED_OPACITY)
    }
}
