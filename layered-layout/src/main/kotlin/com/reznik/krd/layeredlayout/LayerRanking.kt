package com.reznik.krd.layeredlayout

import com.reznik.krd.layeredlayout.LayeredLayout.Edge
import com.reznik.krd.layeredlayout.LayeredLayout.Node
import java.util.TreeSet

/** Orients cycles temporarily, then minimizes the total number of layers spanned by edges. */
internal class LayerRanking(private val nodes: List<Node>, edges: List<Edge>) {
    private val index = nodes.mapIndexed { i, node -> node.id to i }.toMap()
    private val arcs = edges.filter { it.source != it.target }.map {
        Arc(it.id, index.getValue(it.source), index.getValue(it.target))
    }
    private val incident = List(nodes.size) { mutableListOf<Int>() }
    private val rank = IntArray(nodes.size)

    init {
        arcs.forEachIndexed { i, arc ->
            incident[arc.from] += i
            incident[arc.to] += i
        }
    }

    fun assign(): Pair<Map<String, Int>, Set<String>> {
        val order = greedyOrder()
        val position = IntArray(nodes.size)
        order.forEachIndexed { i, node -> position[node] = i }
        val feedback = mutableSetOf<String>()
        for (arc in arcs) {
            if (position[arc.from] > position[arc.to]) {
                feedback += arc.id
                val source = arc.from
                arc.from = arc.to
                arc.to = source
            }
        }
        for (node in order) {
            for (i in incident[node]) {
                val arc = arcs[i]
                if (arc.from == node) rank[arc.to] = maxOf(rank[arc.to], rank[node] + 1)
            }
        }
        optimizeRanks()
        val minimum = rank.min()
        return nodes.indices.associate { nodes[it].id to rank[it] - minimum } to feedback
    }

    private fun greedyOrder(): List<Int> {
        val incoming = IntArray(nodes.size)
        val outgoing = IntArray(nodes.size)
        arcs.forEach {
            incoming[it.to]++
            outgoing[it.from]++
        }
        // Remove sinks and sources first. Inside a cycle, favor the vertex with the
        // largest excess of outgoing edges. The input order resolves ties consistently.
        fun priority(i: Int) = when {
            outgoing[i] == 0 -> 0
            incoming[i] == 0 -> 1
            else -> 2
        }
        // Break equal scores in the direction of the nearest original sink.
        // In particular, a reciprocal pair on a path should lead toward its exit.
        val distance = IntArray(nodes.size) { nodes.size }
        val queue = ArrayDeque<Int>()
        for (i in nodes.indices) if (outgoing[i] == 0) {
            distance[i] = 0
            queue.addLast(i)
        }
        while (queue.isNotEmpty()) {
            val i = queue.removeFirst()
            for (edge in incident[i]) {
                val arc = arcs[edge]
                if (arc.to == i && distance[arc.from] == nodes.size) {
                    distance[arc.from] = distance[i] + 1
                    queue.addLast(arc.from)
                }
            }
        }
        val pending = TreeSet(compareBy<Int>(::priority)
            .thenByDescending { outgoing[it] - incoming[it] }
            .thenByDescending { nodes[it].preferredRoot }
            .thenBy { if (outgoing[it] == 0) distance[it] else -distance[it] }
            .thenBy { it })
        pending.addAll(nodes.indices)
        val first = mutableListOf<Int>()
        val last = mutableListOf<Int>()
        while (pending.isNotEmpty()) {
            val node = pending.pollFirst()
            if (outgoing[node] == 0) last += node else first += node
            for (i in incident[node]) {
                val arc = arcs[i]
                val other = arc.other(node)
                if (!pending.remove(other)) continue
                if (node == arc.from) incoming[other]-- else outgoing[other]--
                pending.add(other)
            }
        }
        return first + last.asReversed()
    }

    private fun slack(arc: Arc) = rank[arc.to] - rank[arc.from] - 1

    /** A feasible tight spanning tree is a basis for the network simplex. */
    private fun tightTree(): BooleanArray {
        val tree = BooleanArray(arcs.size)
        val inside = BooleanArray(nodes.size)
        val queue = ArrayDeque<Int>()
        inside[0] = true
        queue.addLast(0)
        var count = 1
        while (true) {
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()
                for (i in incident[node]) {
                    val other = arcs[i].other(node)
                    if (inside[other] || slack(arcs[i]) != 0) continue
                    tree[i] = true
                    inside[other] = true
                    count++
                    queue.addLast(other)
                }
            }
            if (count == nodes.size) return tree
            val bridge = arcs.indices.filter { inside[arcs[it].from] != inside[arcs[it].to] }
                .minBy { slack(arcs[it]) }
            val arc = arcs[bridge]
            val delta = if (inside[arc.from]) slack(arc) else -slack(arc)
            for (node in nodes.indices) if (inside[node]) rank[node] += delta
            queue.addLast(if (inside[arc.from]) arc.from else arc.to)
        }
    }

    private fun optimizeRanks() {
        val tree = tightTree()
        val balance = IntArray(nodes.size)
        for (arc in arcs) {
            balance[arc.from]--
            balance[arc.to]++
        }
        // Pivot a tight edge out when shifting its whole subtree will shorten the
        // drawing. Stable edge indices break ties, including zero-slack pivots.
        while (true) {
            val parentEdge = IntArray(nodes.size) { -1 }
            val order = mutableListOf(0)
            var cursor = 0
            while (cursor < order.size) {
                val node = order[cursor++]
                for (i in incident[node]) if (tree[i] && i != parentEdge[node]) {
                    val child = arcs[i].other(node)
                    parentEdge[child] = i
                    order += child
                }
            }
            val cut = balance.copyOf()
            var leaving = -1
            var subtreeRoot = -1
            var sign = 0
            for (node in order.asReversed()) {
                val i = parentEdge[node]
                if (i < 0) continue
                val arc = arcs[i]
                val direction = if (arc.to == node) 1 else -1
                if (direction * cut[node] < 0 && (leaving < 0 || i < leaving)) {
                    leaving = i
                    subtreeRoot = node
                    sign = direction
                }
                cut[arc.other(node)] += cut[node]
            }
            if (leaving < 0) return
            val shift = IntArray(nodes.size)
            for (node in order.drop(1)) {
                shift[node] = if (node == subtreeRoot) sign else shift[arcs[parentEdge[node]].other(node)]
            }
            val entering = arcs.indices.filter { shift[arcs[it].from] > shift[arcs[it].to] }
                .minBy { slack(arcs[it]) }
            val delta = slack(arcs[entering])
            for (node in nodes.indices) rank[node] += delta * shift[node]
            tree[leaving] = false
            tree[entering] = true
        }
    }

    private data class Arc(val id: String, var from: Int, var to: Int) {
        fun other(node: Int) = if (from == node) to else from
    }
}
