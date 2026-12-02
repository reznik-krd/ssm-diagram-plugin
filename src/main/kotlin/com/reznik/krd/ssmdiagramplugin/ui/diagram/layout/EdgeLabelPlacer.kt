package com.reznik.krd.ssmdiagramplugin.ui.diagram.layout

import com.reznik.krd.ssmdiagramplugin.ui.diagram.DiagramDisplayOptions
import com.reznik.krd.ssmdiagramplugin.ui.diagram.DiagramTypography
import com.reznik.krd.ssmdiagramplugin.ui.diagram.layout.EdgeLabelLayout.Kind
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramEdge
import java.awt.Point
import java.awt.Rectangle
import java.awt.geom.Line2D
import kotlin.math.abs
import kotlin.math.roundToInt

/** Размещает подписи вдоль готовых маршрутов с учётом узлов и других подписей. */
internal class EdgeLabelPlacer(
    nodes: Collection<NodeLayout>,
    routes: Map<String, List<Point>>
) {
    private val occupied = nodes.mapTo(mutableListOf()) { Rectangle(it.x, it.y, it.width, it.height) }
    private val routesById = routes.mapValues { (_, points) ->
        points.zipWithNext { start, end -> Line2D.Double(start, end) }.filter { it.p1 != it.p2 }
    }
    private val segments = routesById.flatMap { (id, route) -> route.map { id to it } }
    private val placedLabels = mutableListOf<Placement>()
    private val blockedAreas = buildList {
        occupied.forEach { add(Rectangle(it).apply { grow(CLEARANCE, CLEARANCE) }) }
        segments.forEach { (_, line) -> add(lineArea(line)) }
    }.toMutableList()

    fun place(edge: DiagramEdge, options: DiagramDisplayOptions, sideCenter: Int? = null): EdgeLabelLayout? {
        val texts = labelTexts(edge, options)
        val route = routesById.getValue(edge.id)
        if (texts.isEmpty() || route.isEmpty()) return null

        val width = labelWidth(texts)
        val height = texts.size * ROW_HEIGHT + 2 * PANEL_PADDING
        val label = findPlacement(edge.id, route, width, height, sideCenter)
        occupied += label.bounds
        blockedAreas += Rectangle(label.bounds).apply { grow(CLEARANCE, CLEARANCE) }
        placedLabels += label
        blockedAreas += lineArea(label.leader)

        val rows = texts.mapIndexed { index, text ->
            val top = label.bounds.y + PANEL_PADDING + index * ROW_HEIGHT
            EdgeLabelLayout.Row(
                text = text.text,
                kind = text.kind,
                bounds = Rectangle(label.bounds.x + PANEL_PADDING, top, width - 2 * PANEL_PADDING, ROW_HEIGHT),
                baseline = DiagramTypography.centeredBaseline(text.text, text.kind.font, top, ROW_HEIGHT),
                actionIndex = text.actionIndex
            )
        }
        return EdgeLabelLayout(label.bounds, label.anchor, rows)
    }

    private fun findPlacement(
        edgeId: String,
        route: List<Line2D.Double>,
        width: Int,
        height: Int,
        sideCenter: Int?
    ): Placement {
        var placement: Placement? = null
        var bestScore = Int.MAX_VALUE
        for (segment in route.sortedByDescending { it.p1.distanceSq(it.p2) }) {
            for (candidate in placements(segment, width, height)) {
                val leader = candidate.leader
                val distance = leader.p1.distance(leader.p2).roundToInt()
                if (distance >= bestScore) continue

                val blockedLeader = occupied.count(leader::intersects)
                val sharedAnchor = segments.any { (id, line) -> id != edgeId && line.ptSegDistSq(candidate.anchor) < 4 }
                val crossedRoutes = segments.count { (_, line) ->
                    line.ptSegDistSq(candidate.anchor) >= 4 && line.intersectsLine(leader)
                }
                val crossedLeaders = placedLabels.count { leader.intersectsLine(it.leader) }
                val crowdedSide = if (sideCenter == null) 0 else sidePenalty(candidate, sideCenter)
                // Extra leader length is preferable to obscuring its connection to the transition.
                val score = distance + blockedLeader * OCCUPIED_LEADER_PENALTY + crossedRoutes * ROUTE_CROSSING_PENALTY +
                    crossedLeaders * LEADER_CROSSING_PENALTY + (if (sharedAnchor) SHARED_ANCHOR_PENALTY else 0) + crowdedSide
                if (score == LABEL_GAP) return candidate
                if (score < bestScore) {
                    bestScore = score
                    placement = candidate
                }
            }
        }
        return checkNotNull(placement)
    }

    private fun sidePenalty(candidate: Placement, center: Int): Int {
        val preferred = if (candidate.bounds.centerX < center) -1 else 1
        var balance = 0
        for (other in placedLabels) {
            if (abs(other.bounds.centerY - candidate.bounds.centerY) > SIDE_BALANCE_HEIGHT) continue
            if (abs(other.anchor.x - candidate.anchor.x) > SIDE_BALANCE_WIDTH) continue
            balance += if (other.bounds.centerX < center) -1 else 1
        }
        return (preferred * balance).coerceAtLeast(0) * CROWDED_SIDE_PENALTY
    }

    /** Ищет ближайший свободный прямоугольник по обе стороны от участка маршрута. */
    private fun placements(segment: Line2D.Double, width: Int, height: Int): Sequence<Placement> = sequence {
        val horizontal = abs(segment.x2 - segment.x1) >= abs(segment.y2 - segment.y1)
        val alongSize = if (horizontal) width else height
        val depth = if (horizontal) height else width
        for (fraction in ANCHOR_FRACTIONS) {
            val x = (segment.x1 + fraction * (segment.x2 - segment.x1)).roundToInt()
            val y = (segment.y1 + fraction * (segment.y2 - segment.y1)).roundToInt()
            val anchor = Point(x, y)
            val along = if (horizontal) x else y
            val across = if (horizontal) y else x
            for (shift in ALIGNMENTS) {
                val start = (along - alongSize * shift / 4).coerceAtLeast(0)
                val blockers = blockedAreas.mapNotNull { box ->
                    val alongStart = if (horizontal) box.x else box.y
                    val alongEnd = alongStart + if (horizontal) box.width else box.height
                    if (alongStart >= start + alongSize || alongEnd <= start) return@mapNotNull null
                    val acrossStart = if (horizontal) box.y else box.x
                    val acrossEnd = acrossStart + if (horizontal) box.height else box.width
                    acrossStart..acrossEnd
                }
                val before = -clearStart(-across + LABEL_GAP, depth, blockers.map { -it.last..-it.first }) - depth
                val after = clearStart((across + LABEL_GAP).coerceAtLeast(0), depth, blockers)
                if (before >= 0) yield(Placement(anchor, cardBounds(horizontal, start, before, width, height)))
                yield(Placement(anchor, cardBounds(horizontal, start, after, width, height)))
            }
        }
    }

    private fun clearStart(start: Int, size: Int, blockers: List<IntRange>): Int {
        var position = start
        for (block in blockers.sortedBy { it.first }) {
            if (position + size <= block.first) break
            position = maxOf(position, block.last)
        }
        return position
    }

    private fun cardBounds(horizontal: Boolean, along: Int, across: Int, width: Int, height: Int): Rectangle =
        if (horizontal) Rectangle(along, across, width, height) else Rectangle(across, along, width, height)

    private fun lineArea(line: Line2D.Double): Rectangle = line.bounds.apply { grow(2, 2) }

    private data class Placement(val anchor: Point, val bounds: Rectangle) {
        val leader = Line2D.Double(
            anchor.x.toDouble(), anchor.y.toDouble(),
            anchor.x.coerceIn(bounds.x, bounds.x + bounds.width).toDouble(),
            anchor.y.coerceIn(bounds.y, bounds.y + bounds.height).toDouble()
        )
    }
    private data class LabelText(val text: String, val kind: Kind, val actionIndex: Int? = null)

    companion object {
        private const val PANEL_PADDING = 3
        private const val TEXT_PADDING = 10
        private const val ROW_HEIGHT = 18
        private const val LABEL_GAP = 12
        private const val CLEARANCE = 6
        private const val OCCUPIED_LEADER_PENALTY = 140
        private const val ROUTE_CROSSING_PENALTY = 8
        private const val LEADER_CROSSING_PENALTY = 12
        private const val SHARED_ANCHOR_PENALTY = 32
        private const val CROWDED_SIDE_PENALTY = 42
        private const val SIDE_BALANCE_HEIGHT = 190
        private const val SIDE_BALANCE_WIDTH = 340
        private val ANCHOR_FRACTIONS = listOf(0.5, 0.25, 0.75, 0.1, 0.9)
        private val ALIGNMENTS = listOf(2, 1, 3)

        fun leftMargin(edges: List<DiagramEdge>): Int {
            val options = DiagramDisplayOptions()
            val widest = edges.maxOfOrNull { labelWidth(labelTexts(it, options)) } ?: 0
            return widest + LABEL_GAP + 2 * CLEARANCE
        }

        private fun labelWidth(texts: List<LabelText>): Int =
            texts.maxOfOrNull { DiagramTypography.textWidth(it.text, it.kind.font) + 2 * TEXT_PADDING } ?: 0

        private fun labelTexts(edge: DiagramEdge, options: DiagramDisplayOptions): List<LabelText> = buildList {
            if (edge.type == DiagramEdge.Type.INITIAL || edge.type == DiagramEdge.Type.END) return@buildList

            if (!options.hideEvents) {
                edge.event?.let { add(LabelText(it, Kind.EVENT)) }
            }
            if (!options.hideGuards) {
                val guard = edge.guard
                val guardText = when {
                    guard != null -> guard.name ?: guard.className ?: "guard"
                    edge.type == DiagramEdge.Type.CHOICE_BRANCH -> "otherwise"
                    else -> null
                }
                guardText?.let { add(LabelText("[$it]", Kind.GUARD)) }
            }
            if (!options.hideActions) {
                edge.actions.forEachIndexed { index, action ->
                    val name = action.action.name ?: action.action.className ?: "action"
                    add(LabelText("/ $name", Kind.ACTION, index))
                }
            }
        }
    }
}
