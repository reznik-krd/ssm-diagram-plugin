package com.reznik.krd.ssmdiagramplugin.ui.diagram

import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramEdge
import com.reznik.krd.ssmdiagramplugin.ui.diagram.model.DiagramNode

/**
 * Настройки видимости элементов диаграммы.
 *
 * Не изменяют логическую модель StateMachine.
 */
data class DiagramDisplayOptions(
    val hideGuards: Boolean = false,
    val hideActions: Boolean = false,
    val hideEvents: Boolean = false,
    val hideTransitions: Boolean = false,
    val hideChoiceNames: Boolean = false,
    val hideMarkers: Boolean = false
) {
    internal fun shows(type: DiagramNode.Type): Boolean = when (type) {
        DiagramNode.Type.INITIAL_MARKER, DiagramNode.Type.END_MARKER -> !hideMarkers
        DiagramNode.Type.STATE, DiagramNode.Type.CHOICE -> true
    }

    internal fun shows(type: DiagramEdge.Type): Boolean = when (type) {
        DiagramEdge.Type.INITIAL, DiagramEdge.Type.END -> !hideMarkers
        DiagramEdge.Type.TRANSITION, DiagramEdge.Type.CHOICE_BRANCH -> !hideTransitions
    }
}
