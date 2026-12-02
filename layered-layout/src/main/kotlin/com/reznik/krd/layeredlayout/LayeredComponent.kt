package com.reznik.krd.layeredlayout

import com.reznik.krd.layeredlayout.LayeredLayout.Box
import com.reznik.krd.layeredlayout.LayeredLayout.Edge
import com.reznik.krd.layeredlayout.LayeredLayout.Node
import com.reznik.krd.layeredlayout.LayeredLayout.Point

/** Places one component in top-to-bottom coordinates. */
internal class LayeredComponent(
    nodes: List<Node>,
    edges: List<Edge>,
    ranks: Map<String, Int>,
    private val feedback: Set<String>
) {
    private val loops = edges.filter { it.source == it.target }.groupBy(Edge::source)
    private val vertices = nodes.associate { it.id to Vertex(it, ranks.getValue(it.id)) }
    private val layers = List(ranks.values.max() + 1) { mutableListOf<Vertex>() }
    private val paths = linkedMapOf<String, List<Step>>()

    init {
        vertices.values.forEach { layers[it.rank] += it }
        for (edge in edges) {
            if (edge.source == edge.target) continue
            val source = vertices.getValue(edge.source)
            val target = vertices.getValue(edge.target)
            val (first, last) = if (edge.id in feedback) target to source else source to target
            // A virtual vertex reserves a clear lane through each layer the edge skips.
            val chain = buildList {
                add(first)
                for (rank in first.rank + 1 until last.rank) {
                    val virtual = Vertex(null, rank)
                    layers[rank] += virtual
                    add(virtual)
                }
                add(last)
            }
            paths[edge.id] = chain.zipWithNext { from, to ->
                from.children += to
                to.parents += from
                Step(from, to)
            }
        }
    }

    fun place(
        left: Int,
        top: Int,
        boxes: MutableMap<String, Box>,
        routes: MutableMap<String, List<Point>>
    ): Int {
        orderLayers()
        val right = placeAcrossLayers(left)
        val steps = paths.values.flatten()
        assignPorts(steps)
        alignPaths(left, right)
        placeAlongLayers(top, steps.groupBy { it.to.rank })

        for ((id, vertex) in vertices) {
            val node = requireNotNull(vertex.node)
            boxes[id] = Box(vertex.x, vertex.top, node.width, node.height)
            val nodeLoops = loops[id].orEmpty()
            nodeLoops.forEachIndexed { index, edge ->
                val distance = vertex.height.toLong() * (index + 1) / (2L * (nodeLoops.size + 1))
                val above = maxOf(vertex.top, vertex.centerY - distance.toInt().coerceAtLeast(1))
                val below = minOf(vertex.bottom, vertex.centerY + distance.toInt().coerceAtLeast(1))
                val side = vertex.x + vertex.width
                val outside = side + (index + 1) * TRACK_GAP
                routes[edge.id] = listOf(Point(side, above), Point(outside, above), Point(outside, below), Point(side, below))
            }
        }
        for ((id, path) in paths) {
            val points = simplify(path.flatMap { step ->
                listOf(
                    Point(step.fromX, step.from.bottom),
                    Point(step.fromX, step.y),
                    Point(step.toX, step.y),
                    Point(step.toX, step.to.top)
                )
            })
            routes[id] = if (id in feedback) points.asReversed() else points
        }
        return right
    }

    private fun orderLayers() {
        val random = kotlin.random.Random(1)
        var best = layers.map { it.toList() }
        var bestCrossings = Long.MAX_VALUE
        repeat(4) { attempt ->
            layers.forEach { layer ->
                if (attempt > 0) layer.shuffle(random)
                layer.forEachIndexed { i, vertex -> vertex.order = i }
            }
            repeat(6) { pass ->
                val down = (pass + attempt) % 2 == 0
                val ranks = if (down) 1..layers.lastIndex else layers.lastIndex - 1 downTo 0
                for (rank in ranks) {
                    val neighborRank = if (down) rank - 1 else rank + 1
                    order(layers[rank], layers[neighborRank].size, if (down) Vertex::parents else Vertex::children)
                }
                for (layer in layers) improveAdjacentOrder(layer)
                val crossings = layers.sumOf(::crossingsBelow)
                if (crossings < bestCrossings) {
                    bestCrossings = crossings
                    best = layers.map { it.toList() }
                    if (crossings == 0L) return
                }
            }
        }
        layers.forEachIndexed { index, layer ->
            layer.clear()
            layer.addAll(best[index])
            layer.forEachIndexed { i, v -> v.order = i }
        }
    }

    private fun improveAdjacentOrder(layer: MutableList<Vertex>) {
        for (i in 1 until layer.size) {
            val a = layer[i - 1]
            val b = layer[i]
            if (swapGain(a.parents, b.parents) + swapGain(a.children, b.children) > 0) {
                layer[i - 1] = b
                layer[i] = a
                b.order = i - 1
                a.order = i
            }
        }
    }

    private fun swapGain(first: List<Vertex>, second: List<Vertex>): Long {
        var gain = 0L
        for (a in first) for (b in second) gain += a.order.compareTo(b.order)
        return gain
    }

    /** Count inversions of target positions. Edges sharing a port vertex cannot
     * cross each other in the combinatorial layer order.
     */
    private fun crossingsBelow(layer: List<Vertex>): Long {
        val nextRank = layer.first().rank + 1
        if (nextRank >= layers.size) return 0
        val counts = IntArray(layers[nextRank].size + 1)
        var seen = 0
        var total = 0L
        for (node in layer) {
            for (child in node.children) {
                var k = child.order + 1
                total += seen
                while (k > 0) {
                    total -= counts[k]
                    k -= k and -k
                }
            }
            for (child in node.children) {
                var k = child.order + 1
                while (k < counts.size) {
                    counts[k]++
                    k += k and -k
                }
                seen++
            }
        }
        return total
    }

    private fun order(layer: MutableList<Vertex>, neighborCount: Int, neighbors: (Vertex) -> List<Vertex>) {
        val grades = layer.associateWith { vertex ->
            val connected = neighbors(vertex)
            if (connected.isEmpty()) (vertex.order + 0.5) * neighborCount / layer.size - 0.5
            else connected.sumOf { it.order.toDouble() } / connected.size
        }
        layer.sortBy(grades::getValue)
        layer.forEachIndexed { index, vertex -> vertex.order = index }
    }

    private fun placeAcrossLayers(left: Int): Int {
        val vertices = layers.flatten()
        val placements = listOf(false, true).flatMap { upward ->
            listOf(false, true).map { fromRight -> alignedCoordinates(upward, fromRight) }
        }
        // Use the most compact feasible alignment. Keeping a single alignment
        // also preserves straight chains through intermediate layers.
        val centers = placements.minBy { coordinates ->
            vertices.maxOf { v -> coordinates.getValue(v) - v.width / 2 + footprint(v) }
        }
        vertices.forEach { v -> v.x = left + centers.getValue(v) - v.width / 2 }
        val right = vertices.maxOf { it.x + footprint(it) }
        straightenBranches(left, right)
        return right
    }

    /** Shorten cross-layer detours while respecting every node and reserved edge lane. */
    private fun straightenBranches(left: Int, right: Int) {
        repeat(6) { pass ->
            var moved = false
            val rows = if (pass % 2 == 0) layers.asReversed() else layers
            for (row in rows) {
                val indices = if (pass % 2 == 0) row.indices else row.indices.reversed()
                for (i in indices) {
                    val vertex = row[i]
                    val neighbors = (vertex.parents + vertex.children).map { it.centerX }.sorted()
                    if (neighbors.isEmpty()) continue
                    // Any point between the two medians minimizes total lateral distance.
                    val center = vertex.centerX.coerceIn(neighbors[neighbors.lastIndex / 2], neighbors[neighbors.size / 2])
                    val previous = row.getOrNull(i - 1)
                    val next = row.getOrNull(i + 1)
                    val minimum = previous?.let { it.x + footprint(it) + spacing(it, vertex) } ?: left
                    val limit = next?.let { it.x - spacing(vertex, it) } ?: right
                    val position = (center - vertex.width / 2).coerceIn(minimum, limit - footprint(vertex))
                    if (position != vertex.x) {
                        vertex.x = position
                        moved = true
                    }
                }
            }
            if (!moved) return
        }
    }

    /** Align median neighbors into vertical blocks, then pack the blocks as tightly as
     * their left/right order allows (Brandes–Köpf coordinate assignment).
     */
    private fun alignedCoordinates(upward: Boolean, fromRight: Boolean): Map<Vertex, Int> {
        val ranks = if (upward) layers.asReversed() else layers
        val block = mutableMapOf<Vertex, Vertex>()
        fun sideOrder(v: Vertex) = if (fromRight) -v.order else v.order
        for (rank in ranks) {
            val row = if (fromRight) rank.asReversed() else rank
            var boundary = Int.MIN_VALUE
            val neighbors = row.map { vertex ->
                (if (upward) vertex.children else vertex.parents).sortedBy(::sideOrder)
            }
            // An inner segment joins two virtual vertices of one long edge. Keep
            // median alignments from cutting across it whenever possible.
            val inner = row.indices.map { i ->
                neighbors[i].singleOrNull()?.takeIf { row[i].node == null && it.node == null }
            }
            var nextInner = inner.indexOfFirst { it != null }
            var innerBoundary = Int.MIN_VALUE
            for ((i, vertex) in row.withIndex()) {
                block[vertex] = vertex
                val adjacent = neighbors[i]
                if (adjacent.isEmpty()) continue
                val upper = if (nextInner >= 0) sideOrder(inner[nextInner]!!) else Int.MAX_VALUE
                val lower = maxOf(innerBoundary, boundary)
                for (median in (adjacent.lastIndex / 2)..(adjacent.size / 2)) {
                    val neighbor = adjacent[median]
                    val position = sideOrder(neighbor)
                    if (position > lower && (position < upper || i == nextInner)) {
                        block[vertex] = block.getValue(neighbor)
                        boundary = position
                        break
                    }
                }
                if (i == nextInner) {
                    innerBoundary = upper
                    nextInner++
                    while (nextInner < inner.size && inner[nextInner] == null) nextInner++
                    if (nextInner == inner.size) nextInner = -1
                }
            }
        }
        // Consecutive vertices in each layer constrain the distance between blocks.
        val successors = block.values.associateWith { mutableMapOf<Vertex, Int>() }
        val indegree = block.values.associateWith { 0 }.toMutableMap()
        for (rank in layers) for (i in 1 until rank.size) {
            val a = rank[i - 1]
            val b = rank[i]
            val distance = footprint(a) - a.width / 2 + spacing(a, b) + b.width / 2
            val from = block.getValue(if (fromRight) b else a)
            val to = block.getValue(if (fromRight) a else b)
            val next = successors.getValue(from)
            if (to !in next) indegree[to] = indegree.getValue(to) + 1
            next[to] = maxOf(next[to] ?: 0, distance)
        }
        val pending = ArrayDeque(indegree.filterValues { it == 0 }.keys)
        val centers = mutableMapOf<Vertex, Int>()
        while (pending.isNotEmpty()) {
            val v = pending.removeFirst()
            val center = centers.getOrPut(v) { 0 }
            for ((next, distance) in successors.getValue(v)) {
                centers[next] = maxOf(centers[next] ?: 0, center + distance)
                val remaining = indegree.getValue(next) - 1
                indegree[next] = remaining
                if (remaining == 0) pending.addLast(next)
            }
        }
        val coordinates = block.mapValues { (_, root) ->
            val center = centers.getValue(root)
            if (fromRight) -center else center
        }
        val minimum = coordinates.minOf { (v, x) -> x - v.width / 2 }
        return coordinates.mapValues { (_, x) -> x - minimum }
    }

    private fun footprint(vertex: Vertex): Int = vertex.width + loops[vertex.node?.id].orEmpty().size * TRACK_GAP

    private fun spacing(vertex: Vertex, next: Vertex?): Int = when {
        next == null -> 0
        vertex.node != null && next.node != null -> NODE_GAP
        vertex.node == null && next.node == null -> TRACK_GAP
        else -> EDGE_CLEARANCE
    }

    private fun alignPaths(left: Int, right: Int) {
        for (path in paths.values.sortedByDescending { it.size }) {
            val first = path.first()
            val last = path.last()
            val lanes = buildList {
                add(portRange(first.from, first.fromX, first.from.children.size))
                for (index in 0 until path.lastIndex) {
                    val vertex = path[index].to
                    val layer = layers[vertex.rank]
                    val previous = layer.getOrNull(vertex.order - 1)
                    val next = layer.getOrNull(vertex.order + 1)
                    val minimum = if (previous == null) left else previous.x + footprint(previous) + spacing(previous, vertex)
                    val maximum = if (next == null) right else next.x - spacing(vertex, next)
                    add(minimum..maximum)
                }
                add(portRange(last.to, last.toX, last.to.parents.size))
            }

            // Keep the same lane through consecutive layers for as long as they share free space.
            val positions = IntArray(lanes.size)
            var start = 0
            var shared = lanes.first()
            var preferred = first.fromX
            for (index in 1..lanes.lastIndex) {
                val lane = lanes[index]
                val overlap = maxOf(shared.first, lane.first)..minOf(shared.last, lane.last)
                if (overlap.isEmpty()) {
                    preferred = preferred.coerceIn(shared.first, shared.last)
                    positions.fill(preferred, start, index)
                    start = index
                    shared = lane
                } else {
                    shared = overlap
                }
            }
            positions.fill(preferred.coerceIn(shared.first, shared.last), start)
            path.forEachIndexed { index, step ->
                step.fromX = positions[index]
                step.toX = positions[index + 1]
                if (index < path.lastIndex) step.to.x = step.toX
            }
        }
    }

    private fun portRange(vertex: Vertex, x: Int, connections: Int): IntRange {
        val adjustment = if (connections == 1) minOf(vertex.width / 4, TRACK_GAP) else 0
        return (x - adjustment)..(x + adjustment)
    }

    private fun assignPorts(steps: List<Step>) {
        steps.groupBy(Step::from).forEach { (vertex, departing) ->
            departing.sortedBy { it.to.centerX }.forEachIndexed { index, step ->
                step.fromX = port(vertex, index, departing.size)
            }
        }
        steps.groupBy(Step::to).forEach { (vertex, arriving) ->
            arriving.sortedBy { it.from.centerX }.forEachIndexed { index, step ->
                step.toX = port(vertex, index, arriving.size)
            }
        }
    }

    private fun port(vertex: Vertex, index: Int, count: Int): Int {
        if (count == 1) return vertex.centerX
        val span = minOf((count - 1L) * TRACK_GAP, 3L * vertex.width / 4)
        return vertex.centerX + ((2L * index - count + 1) * span / (2L * (count - 1))).toInt()
    }

    private fun placeAlongLayers(top: Int, stepsByGap: Map<Int, List<Step>>) {
        var y = top
        for ((gap, layer) in layers.withIndex()) {
            val steps = stepsByGap[gap].orEmpty()
            val bends = steps.filter { it.fromX != it.toX }
            val tracks = assignTracks(bends)
            val trackSpan = (tracks.maxOrNull() ?: 0) * TRACK_GAP
            val space = if (gap == 0) 0 else maxOf(LAYER_GAP, trackSpan + 2 * EDGE_CLEARANCE)
            steps.forEach { it.y = y + space / 2 }
            bends.forEachIndexed { index, step -> step.y = y + (space - trackSpan) / 2 + tracks[index] * TRACK_GAP }
            y += space
            val height = layer.maxOf(Vertex::height)
            layer.forEach { it.top = y + (height - it.height) / 2 }
            y += height
        }
    }

    /** Order bends before compacting them onto tracks. Two bends can share a
     * track if their spans are disjoint, but an early track assignment can force
     * a third bend to cross both of them.
     */
    private fun assignTracks(bends: List<Step>): IntArray {
        val tracks = IntArray(bends.size)
        val byLeft = bends.indices.sortedBy { bends[it].left }
        var start = 0
        while (start < byLeft.size) {
            var end = start + 1
            var right = bends[byLeft[start]].right
            while (end < byLeft.size && bends[byLeft[end]].left <= right + TRACK_GAP) {
                right = maxOf(right, bends[byLeft[end]].right)
                end++
            }
            if (end > start + 1) assignOverlappingTracks(bends, byLeft.subList(start, end), tracks)
            start = end
        }
        return tracks
    }

    private fun assignOverlappingTracks(bends: List<Step>, byLeft: List<Int>, tracks: IntArray) {
        val priority = byLeft.associateWith { 0 }.toMutableMap()
        for ((position, i) in byLeft.withIndex()) {
            val a = bends[i]
            for (k in position + 1 until byLeft.size) {
                val j = byLeft[k]
                val b = bends[j]
                if (b.left > a.right) break
                val preference = costAbove(b, a) - costAbove(a, b)
                priority[i] = priority.getValue(i) + preference
                priority[j] = priority.getValue(j) - preference
            }
        }
        val order = byLeft.sortedWith(compareByDescending<Int> { priority.getValue(it) }.thenBy { it }).toMutableList()
        // Insert each bend where it creates the fewest extra crossings with
        // earlier bends. Keeping the current order on ties makes this stable.
        for (i in order.indices) {
            val index = order[i]
            val step = bends[index]
            var gain = 0
            var bestGain = 0
            var best = i
            for (j in i - 1 downTo 0) {
                val other = bends[order[j]]
                gain += costAbove(other, step) - costAbove(step, other)
                if (gain > bestGain) {
                    best = j
                    bestGain = gain
                }
            }
            if (best != i) order.add(best, order.removeAt(i))
        }
        for ((position, i) in order.withIndex()) {
            val a = bends[i]
            var track = 0
            for (k in 0 until position) {
                val j = order[k]
                val b = bends[j]
                if (a.left <= b.right + TRACK_GAP && b.left <= a.right + TRACK_GAP) {
                    track = maxOf(track, tracks[j] + 1)
                }
            }
            tracks[i] = track
        }
    }

    private fun costAbove(a: Step, b: Step): Int =
        a.spans(b.fromX) + b.spans(a.toX) + if (a.toX == b.fromX) 2 else 0

    private fun simplify(points: List<Point>): List<Point> = buildList {
        for (point in points) {
            if (lastOrNull() == point) continue
            if (size >= 2) {
                val first = this[lastIndex - 1]
                val middle = last()
                val straight = first.x == middle.x && middle.x == point.x &&
                    middle.y in minOf(first.y, point.y)..maxOf(first.y, point.y) ||
                    first.y == middle.y && middle.y == point.y &&
                    middle.x in minOf(first.x, point.x)..maxOf(first.x, point.x)
                if (straight) removeAt(lastIndex)
            }
            add(point)
        }
    }

    private class Vertex(val node: Node?, val rank: Int) {
        val parents = mutableListOf<Vertex>()
        val children = mutableListOf<Vertex>()
        var order = 0
        var x = 0
        var top = 0
        val width get() = node?.width ?: 0
        val height get() = node?.height ?: 0
        val centerX get() = x + width / 2
        val centerY get() = top + height / 2
        val bottom get() = top + height
    }

    private class Step(val from: Vertex, val to: Vertex) {
        var fromX = 0
        var toX = 0
        var y = 0
        val left get() = minOf(fromX, toX)
        val right get() = maxOf(fromX, toX)

        fun spans(x: Int): Int = if (x > left && x < right) 1 else 0
    }

    private companion object {
        const val NODE_GAP = 48
        const val LAYER_GAP = 90
        const val TRACK_GAP = 12
        const val EDGE_CLEARANCE = 14
    }
}
