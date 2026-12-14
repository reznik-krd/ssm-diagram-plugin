package com.reznik.krd.ssmdiagramplugin.ui.diagram.render

import com.intellij.ui.JBColor
import com.reznik.krd.ssmdiagramplugin.model.SsmAction
import com.reznik.krd.ssmdiagramplugin.ui.diagram.DiagramDisplayOptions
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.ActionHitArea
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.ActionKey
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.DiagramHitRegistry
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.DiagramInteractionState
import com.reznik.krd.ssmdiagramplugin.ui.diagram.layout.DiagramLayout
import com.reznik.krd.ssmdiagramplugin.ui.diagram.layout.EdgeLayout
import com.reznik.krd.ssmdiagramplugin.ui.diagram.layout.LabelKind
import com.reznik.krd.ssmdiagramplugin.ui.diagram.layout.guardText
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramEdge
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramGraph
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics2D
import java.awt.Point
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import com.reznik.krd.ssmdiagramplugin.ui.diagram.interaction.DiagramFocus
import java.awt.AlphaComposite

/**
 * Отрисовывает переходы, стрелки, подписи и состояние выделения рёбер.
 */
internal class EdgeRenderer(
    private val interaction: DiagramInteractionState,
    private val hitRegistry: DiagramHitRegistry
) {

    private val cards = LayeredEdgeRenderer(interaction, hitRegistry)

    /**
     * Отрисовывает переходы с учётом подсветки
     * и приглушения несвязанных элементов.
     */
    fun render(
        g2: Graphics2D,
        graph: DiagramGraph,
        layout: DiagramLayout,
        focus: DiagramFocus?,
        options: DiagramDisplayOptions
    ) {
        drawEdges(g2, graph, layout, focus, options)
    }

    // -------------------------------------------------------------------------
    // Edges
    // -------------------------------------------------------------------------


    /**
     * Сначала рисует обычные переходы, затем выделенные,
     * чтобы активные стрелки находились поверх остальных.
     */
    private fun drawEdges(
        g2: Graphics2D,
        graph: DiagramGraph,
        layout: DiagramLayout,
        focus: DiagramFocus?,
        options: DiagramDisplayOptions
    ) {
        val selectedEdges = graph.edges.filter {
            isSelected(it, graph)
        }

        val selectedIds = selectedEdges.map { it.id }.toSet()

        graph.edges
            .filterNot { it.id in selectedIds }
            .forEach { edge ->
                drawFocusedEdge(
                    g2 = g2,
                    edge = edge,
                    layout = layout,
                    selected = false,
                    muted = focus != null && !focus.isFocusedEdge(edge.id),
                    options = options,
                )
            }

        selectedEdges.forEach { edge ->
            drawFocusedEdge(
                g2 = g2,
                edge = edge,
                layout = layout,
                selected = true,
                muted = false,
                options = options,
            )
        }
    }

    /**
     * Отрисовывает маршрут и стрелку одного перехода.
     */
    private fun drawEdge(
        g2: Graphics2D,
        edge: DiagramEdge,
        layout: DiagramLayout,
        selected: Boolean,
        options: DiagramDisplayOptions
    ) {
        val edgeLayout = layout.edges[edge.id] ?: return
        if (edgeLayout.points.size < 2) {
            return
        }
        val oldStroke = g2.stroke
        val oldColor = g2.color

        /*
         * Selected edge:
         *
         * - thicker
         * - accent color
         */
        g2.stroke = BasicStroke(
                if (selected) {
                    EdgeRenderDimensions.SELECTED_EDGE_WIDTH
                } else {
                    EdgeRenderDimensions.NORMAL_EDGE_WIDTH
                },
                BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND
            )

        g2.color =
            if (selected) {
                DiagramColors.SELECTED_BORDER
            } else {
                DiagramColors.CLASSIC_EDGE
            }

        /*
         * Polyline.
         */
        edgeLayout.points
            .zipWithNext()
            .forEach { (start, end) ->

                g2.drawLine(
                    start.x,
                    start.y,
                    end.x,
                    end.y
                )
            }

        /*
         * Arrowhead uses the same stroke/color,
         * therefore selected arrow is highlighted too.
         */
        val beforeEnd = edgeLayout.points[edgeLayout.points.size - 2]
        val end = edgeLayout.points.last()

        drawArrowHead(g2 = g2, from = beforeEnd, to = end)

        /*
         * Labels belonging to selected edge
         * are highlighted as well.
         */
        val labels = edgeLayout.labels
        if (labels != null) {
            cards.drawConnector(g2, labels)
            cards.drawLabels(g2, edge.id, selected, labels)
        } else {
            drawEdgeLabels(g2 = g2, edge = edge, edgeLayout = edgeLayout, selected = selected, options = options)
        }
        g2.stroke = oldStroke
        g2.color = oldColor
    }


    /**
     * Отрисовывает переход с нужной прозрачностью.
     *
     * Прозрачность применяется и к маршруту стрелки,
     * и к связанным Event, Guard и Action.
     */
    private fun drawFocusedEdge(
        g2: Graphics2D,
        edge: DiagramEdge,
        layout: DiagramLayout,
        selected: Boolean,
        muted: Boolean,
        options: DiagramDisplayOptions
    ) {
        val graphics = g2.create() as Graphics2D

        try {
            if (muted) {
                graphics.composite = AlphaComposite.getInstance(
                    AlphaComposite.SRC_OVER,
                    DiagramColors.UNFOCUSED_OPACITY
                )
            }

            drawEdge(
                g2 = graphics,
                edge = edge,
                layout = layout,
                selected = selected,
                options = options,
            )
        } finally {
            graphics.dispose()
        }
    }


    // -------------------------------------------------------------------------
    // Edge labels
    // -------------------------------------------------------------------------

    /**
     * Отрисовывает event, guard и actions перехода.
     */
    private fun drawEdgeLabels(
        g2: Graphics2D,
        edge: DiagramEdge,
        edgeLayout: EdgeLayout,
        selected: Boolean,
        options: DiagramDisplayOptions
    ) {

        /*
         * Technical INITIAL / END edges
         * do not have labels.
         */
        if (edge.type == DiagramEdge.Type.INITIAL || edge.type == DiagramEdge.Type.END) {
            return
        }

        /*
         * Event.
         */
        edge.event?.takeUnless { options.hideEvents }?.let { event ->
                edgeLayout.eventLabelPosition
                    ?.let { position ->
                        drawLabelChip(
                            g2 = g2,
                            text = event,
                            position = position,
                            kind = LabelKind.EVENT,
                            edgeId = edge.id,
                            selected = selected
                        )
                    }
            }

        /*
         * Guard.
         */
        if (!options.hideGuards) {
            edge.guardText()?.let { text ->
                edgeLayout.guardLabelPosition?.let { position ->
                    drawLabelChip(
                        g2 = g2,
                        text = text,
                        position = position,
                        kind = LabelKind.GUARD,
                        edgeId = edge.id,
                        selected = selected
                    )
                }
            }
        }

        /*
         * Actions.
         */
        if (!options.hideActions) {
            edge.actions
                .zip(edgeLayout.actionLabelPositions)
                .forEachIndexed { index, (ssmAction, position) ->
                    drawActionLabel(
                        g2 = g2,
                        edge = edge,
                        actionIndex = index,
                        action = ssmAction,
                        position = position,
                        selected = selected
                    )
                }
        }
    }

    // -------------------------------------------------------------------------
    // Actions
    // -------------------------------------------------------------------------

    /**
     * Отрисовывает подпись action и регистрирует её hit-area.
     */
    private fun drawActionLabel(
        g2: Graphics2D,
        edge: DiagramEdge,
        actionIndex: Int,
        action: SsmAction,
        position: Point,
        selected: Boolean
    ) {
        val oldFont = g2.font
        val oldColor = g2.color
        val oldStroke = g2.stroke

        g2.font = LabelKind.ACTION.font
        val text = "⚡ ${action.action.name}"
        val bounds = LabelKind.ACTION.bounds(text, position)

        /*
         * Hit area of this exact action.
         */
        hitRegistry.actionAreas +=
            ActionHitArea(
                edgeId = edge.id,
                actionIndex = actionIndex,
                bounds = bounds
            )

        val hovered = interaction.hoveredAction == ActionKey(edge.id, actionIndex)

        /*
         * Background.
         */
        g2.color =
            when {
                selected -> DiagramColors.CLASSIC_SELECTED_LABEL_BACKGROUND
                hovered -> HOVER_BACKGROUND
                else -> JBColor.PanelBackground
            }

        g2.fillRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, 8, 8)

        /*
         * Border.
         */
        if (selected || hovered) {
            g2.color =
                if (selected) {
                    DiagramColors.SELECTED_BORDER
                } else {
                    JBColor.GRAY
                }

            g2.stroke =
                BasicStroke(
                    if (selected) {
                        1.4f
                    } else {
                        1f
                    }
                )

            g2.drawRoundRect(
                bounds.x,
                bounds.y,
                bounds.width,
                bounds.height,
                8,
                8
            )
        }

        /*
         * Text.
         */
        g2.color =
            when {
                selected -> DiagramColors.SELECTED_TEXT
                hovered -> JBColor.foreground()
                else -> JBColor.GRAY
            }

        g2.drawString(
            text,
            bounds.x + LabelKind.ACTION.padding,
            position.y)

        g2.font = oldFont
        g2.color = oldColor
        g2.stroke = oldStroke
    }

    // -------------------------------------------------------------------------
    // Event / Guard chips
    // -------------------------------------------------------------------------

    /**
     * Отрисовывает универсальную текстовую плашку подписи.
     */
    private fun drawLabelChip(
        g2: Graphics2D,
        text: String,
        position: Point,
        kind: LabelKind,
        edgeId: String? = null,
        selected: Boolean = false
    ) {

        val oldFont = g2.font
        val oldStroke = g2.stroke
        val oldColor = g2.color

        g2.font = kind.font
        val bounds = kind.bounds(text, position)
        val chipX = bounds.x
        val chipY = bounds.y
        val chipWidth = bounds.width
        val chipHeight = bounds.height

        /*
         * Hit areas.
         */
        if (edgeId != null) {
            when (kind) {
                LabelKind.EVENT -> hitRegistry.eventAreas[edgeId] = bounds
                LabelKind.GUARD -> hitRegistry.guardAreas[edgeId] = bounds
                LabelKind.ACTION -> Unit
            }
        }

        val hovered =
            when (kind) {
                LabelKind.EVENT -> edgeId != null && edgeId == interaction.hoveredEventEdgeId
                LabelKind.GUARD -> edgeId != null && edgeId == interaction.hoveredGuardEdgeId
                LabelKind.ACTION -> false
            }

        /*
         * Background.
         */
        g2.color =
            when {
                selected -> DiagramColors.CLASSIC_SELECTED_LABEL_BACKGROUND
                hovered -> HOVER_BACKGROUND
                else -> JBColor.PanelBackground
            }

        g2.fillRoundRect(
            chipX,
            chipY,
            chipWidth,
            chipHeight,
            8,
            8
        )

        /*
         * Border.
         */
        if (selected || hovered) {
            g2.color =
                if (selected) {
                    DiagramColors.SELECTED_BORDER
                } else {
                    JBColor.GRAY
                }

            g2.stroke =
                BasicStroke(
                    if (selected) {
                        1.4f
                    } else {
                        1f
                    }
                )

            g2.drawRoundRect(
                chipX,
                chipY,
                chipWidth,
                chipHeight,
                8,
                8
            )
        }

        /*
         * Text.
         */
        g2.color =
            when {
                selected -> DiagramColors.SELECTED_TEXT
                kind == LabelKind.EVENT -> JBColor.foreground()
                kind == LabelKind.GUARD && hovered -> JBColor.foreground()
                kind == LabelKind.GUARD -> JBColor.GRAY
                else -> JBColor.foreground()
            }

        g2.drawString(text, chipX + kind.padding, position.y)
        g2.font = oldFont
        g2.stroke = oldStroke
        g2.color = oldColor
    }

    // -------------------------------------------------------------------------
    // Arrow
    // -------------------------------------------------------------------------

    /**
     * Отрисовывает наконечник стрелки перехода.
     */
    private fun drawArrowHead(
        g2: Graphics2D,
        from: Point,
        to: Point
    ) {
        val angle = atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())
        val arrowLength = 10.0
        val angleOffset = Math.toRadians(28.0)
        val firstX = (to.x - arrowLength * cos(angle - angleOffset)).toInt()
        val firstY = (to.y - arrowLength * sin(angle - angleOffset)).toInt()
        val secondX = (to.x - arrowLength * cos(angle + angleOffset)).toInt()
        val secondY = (to.y - arrowLength * sin(angle + angleOffset)).toInt()

        g2.drawLine(to.x, to.y, firstX, firstY)
        g2.drawLine(to.x, to.y, secondX, secondY)
    }

    // -------------------------------------------------------------------------
    // Types / constants
    // -------------------------------------------------------------------------

    private companion object {
        val HOVER_BACKGROUND =
            JBColor(
                Color(225, 235, 250),
                Color(65, 75, 90)
            )
    }

    /**
     * Определяет, должен ли переход отображаться как выбранный.
     */
    private fun isSelected(
        edge: DiagramEdge,
        graph: DiagramGraph
    ): Boolean {

        /*
         * Explicit transition selection.
         */
        if (edge.id == interaction.selectedEdgeId) {
            return true
        }

        /*
         * State selection:
         *
         * highlight every transition whose target
         * belongs to the selected logical state.
         */
        val selectedLogicalId = interaction.selectedNodeLogicalId ?: return false

        val targetNode = graph.node(edge.target) ?: return false

        return targetNode.logicalId == selectedLogicalId
    }
}
