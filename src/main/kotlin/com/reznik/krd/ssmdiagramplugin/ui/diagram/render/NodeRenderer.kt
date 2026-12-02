package com.reznik.krd.ssmdiagramplugin.ui.diagram.render

import com.intellij.ui.JBColor
import com.reznik.krd.ssmdiagramplugin.ui.diagram.DiagramTypography
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.DiagramInteractionState
import com.reznik.krd.ssmdiagramplugin.ui.diagram.layout.DiagramLayout
import com.reznik.krd.ssmdiagramplugin.ui.diagram.layout.DiagramLayoutMode
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramGraph
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramNode
import java.awt.BasicStroke
import java.awt.Font
import java.awt.Graphics2D
import java.awt.Point
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.DiagramFocus
import java.awt.AlphaComposite
import com.reznik.krd.ssmdiagramplugin.ui.diagram.layout.ChoiceNodeLayoutCalculator

/**
 * Отрисовывает состояния, choice и технические initial/end маркеры.
 */
internal class NodeRenderer(
    private val interaction: DiagramInteractionState
) {


    /**
     * Отрисовывает состояния с учётом выбранного узла,
     * непосредственных предшественников и приглушения остальных.
     */
    fun render(
        g2: Graphics2D,
        graph: DiagramGraph,
        layout: DiagramLayout,
        focus: DiagramFocus?
    ) {
        val classic = layout.mode == DiagramLayoutMode.CLASSIC
        val selectedEdge = interaction.selectedEdgeId
            ?.let { selectedId ->
                graph.edges.firstOrNull { it.id == selectedId }
            }

        graph.nodes.forEach { node ->
            val nodeLayout = layout.nodes[node.id] ?: return@forEach
            val position = Point(nodeLayout.x, nodeLayout.y)

            val selectedByNode =
                focus?.selectedLogicalId == node.logicalId

            val selectedByEdge = selectedEdge != null &&
                    (node.id == selectedEdge.source ||
                            node.id == selectedEdge.target)

            val selected = selectedByNode || selectedByEdge

            val incomingSource = focus != null &&
                    !selectedByNode &&
                    focus.isIncomingSource(node.logicalId)

            val muted = focus != null &&
                    !focus.isFocusedNode(node.logicalId)

            // Отдельный Graphics2D, чтобы прозрачность не
            // влияла на соседние элементы и другие рендереры.
            val graphics = g2.create() as Graphics2D

            try {
                if (muted) {
                    graphics.composite = AlphaComposite.getInstance(
                        AlphaComposite.SRC_OVER,
                        DiagramColors.UNFOCUSED_OPACITY
                    )
                }

                when (node.type) {
                    DiagramNode.Type.INITIAL_MARKER ->
                        drawInitialMarker(
                            graphics,
                            position,
                            nodeLayout.width,
                            nodeLayout.height,
                            selected,
                            classic
                        )

                    DiagramNode.Type.END_MARKER ->
                        drawEndMarker(
                            graphics,
                            position,
                            nodeLayout.width,
                            nodeLayout.height,
                            selected,
                            classic
                        )

                    DiagramNode.Type.CHOICE ->
                        drawChoiceNode(
                            graphics,
                            node,
                            position,
                            nodeLayout.width,
                            nodeLayout.height,
                            selected,
                            incomingSource,
                            showName = !layout.options.hideChoiceNames,
                            colors = if (classic) DiagramColors.CLASSIC_CHOICE else DiagramColors.LAYERED_CHOICE
                        )

                    DiagramNode.Type.STATE ->
                        drawStateNode(
                            graphics,
                            node,
                            position,
                            nodeLayout.width,
                            nodeLayout.height,
                            selected,
                            incomingSource,
                            classic
                        )
                }
            } finally {
                graphics.dispose()
            }
        }
    }

    // -------------------------------------------------------------------------
    // State
    // -------------------------------------------------------------------------


    /**
     * Рисует обычное состояние с учётом его роли
     * в текущей подсветке.
     */
    private fun drawStateNode(
        g2: Graphics2D,
        node: DiagramNode,
        position: Point,
        width: Int,
        height: Int,
        selected: Boolean,
        incomingSource: Boolean,
        classic: Boolean
    ) {
        val colors = if (classic) DiagramColors.CLASSIC_STATE else DiagramColors.LAYERED_STATE
        val hovered = node.id == interaction.hoveredNodeId

        g2.color = when {
            selected -> DiagramColors.SELECTED_STATE_BACKGROUND
            incomingSource -> DiagramColors.INCOMING_STATE_BACKGROUND
            else -> colors.background
        }

        g2.fillRoundRect(
            position.x,
            position.y,
            width,
            height,
            14,
            14
        )

        g2.color = when {
            selected -> DiagramColors.SELECTED_BORDER
            incomingSource -> DiagramColors.INCOMING_STATE_BORDER
            hovered -> colors.hoverBorder
            else -> colors.border
        }

        g2.stroke = BasicStroke(
            when {
                selected -> NodeRenderDimensions.SELECTED_NODE_WIDTH
                incomingSource -> DiagramColors.INCOMING_NODE_BORDER_WIDTH
                hovered -> NodeRenderDimensions.HOVER_NODE_WIDTH
                else -> NodeRenderDimensions.NORMAL_NODE_WIDTH
            }
        )

        g2.drawRoundRect(
            position.x,
            position.y,
            width,
            height,
            14,
            14
        )

        val textX: Int
        val textY: Int
        if (classic) {
            g2.font = g2.font.deriveFont(Font.PLAIN, 13f)
            val metrics = g2.fontMetrics
            textX = position.x + (width - metrics.stringWidth(node.label)) / 2
            textY = position.y + (height - metrics.height) / 2 + metrics.ascent
        } else {
            val font = DiagramTypography.stateFont
            g2.font = font
            textX = position.x + (width - DiagramTypography.textWidth(node.label, font)) / 2
            textY = DiagramTypography.centeredBaseline(node.label, font, position.y, height)
        }

        g2.color = when {
            selected -> DiagramColors.SELECTED_STATE_TEXT
            incomingSource -> DiagramColors.INCOMING_STATE_TEXT
            else -> colors.text
        }

        g2.drawString(node.label, textX, textY)
    }


    // -------------------------------------------------------------------------
    // Choice
    // -------------------------------------------------------------------------

    /**
     * Отрисовывает choice-состояние.
     */
    private fun drawChoiceNode(
        g2: Graphics2D,
        node: DiagramNode,
        position: Point,
        width: Int,
        height: Int,
        selected: Boolean,
        incomingSource: Boolean,
        showName: Boolean,
        colors: DiagramColors.NodePalette
    ) {
        val centerX = position.x + width / 2
        val centerY = position.y + height / 2
        val xPoints = intArrayOf(centerX, position.x + width, centerX, position.x)
        val yPoints = intArrayOf(position.y, centerY, position.y + height, centerY)
        val hovered = node.id == interaction.hoveredNodeId
        g2.color = if (selected) DiagramColors.SELECTED_STATE_BACKGROUND else colors.background
        g2.fillPolygon(xPoints, yPoints, 4)
        g2.color = when {
            selected -> DiagramColors.SELECTED_BORDER
            incomingSource -> DiagramColors.INCOMING_STATE_BORDER
            hovered -> colors.hoverBorder
            else -> colors.border
        }
        g2.stroke = BasicStroke(when {
            selected -> NodeRenderDimensions.SELECTED_NODE_WIDTH
            incomingSource -> DiagramColors.INCOMING_NODE_BORDER_WIDTH
            hovered -> NodeRenderDimensions.HOVER_NODE_WIDTH
            else -> NodeRenderDimensions.NORMAL_NODE_WIDTH
        })
        g2.drawPolygon(xPoints, yPoints, 4)
        if (!showName) return

        val previousFont = g2.font
        try {
            g2.font = ChoiceNodeLayoutCalculator.font
            val lines = ChoiceNodeLayoutCalculator.lines(node.label)
            val metrics = g2.fontMetrics
            val lineHeight = ChoiceNodeLayoutCalculator.LINE_HEIGHT
            val top = centerY - lines.size * lineHeight / 2
            g2.color = if (selected) DiagramColors.SELECTED_STATE_TEXT else colors.text
            lines.forEachIndexed { index, text ->
                val baseline = top + index * lineHeight + (lineHeight - metrics.height) / 2 + metrics.ascent
                g2.drawString(text, centerX - metrics.stringWidth(text) / 2, baseline)
            }
        } finally {
            g2.font = previousFont
        }
    }

    // -------------------------------------------------------------------------
    // Initial
    // -------------------------------------------------------------------------

    /**
     * Отрисовывает initial-маркер.
     */
    private fun drawInitialMarker(
        g2: Graphics2D,
        position: Point,
        width: Int,
        height: Int,
        selected: Boolean,
        classic: Boolean
    ) {
        val centerX = position.x + width / 2
        val centerY = position.y + height / 2

        val radius = if (classic && selected) 10 else if (classic) 8 else width / 2
        g2.color = markerColor(selected, classic)

        g2.fillOval(
            centerX - radius,
            centerY - radius,
            radius * 2,
            radius * 2
        )
    }

    // -------------------------------------------------------------------------
    // End
    // -------------------------------------------------------------------------

    /**
     * Отрисовывает end-маркер.
     */
    private fun drawEndMarker(
        g2: Graphics2D,
        position: Point,
        width: Int,
        height: Int,
        selected: Boolean,
        classic: Boolean
    ) {
        val centerX = position.x + width / 2
        val centerY = position.y + height / 2

        val outerRadius = if (classic && selected) 12 else if (classic) 10 else width / 2
        val innerRadius = outerRadius / 2
        g2.color = markerColor(selected, classic)

        g2.stroke =
            BasicStroke(
                if (selected) {
                    NodeRenderDimensions.SELECTED_NODE_WIDTH
                } else {
                    NodeRenderDimensions.NORMAL_NODE_WIDTH
                }
            )

        g2.drawOval(
            centerX - outerRadius,
            centerY - outerRadius,
            outerRadius * 2,
            outerRadius * 2
        )

        g2.fillOval(
            centerX - innerRadius,
            centerY - innerRadius,
            innerRadius * 2,
            innerRadius * 2
        )
    }

    private fun markerColor(selected: Boolean, classic: Boolean) = when {
        selected -> DiagramColors.SELECTED_BORDER
        classic -> JBColor.foreground()
        else -> DiagramColors.LAYERED_STATE.text
    }
}
