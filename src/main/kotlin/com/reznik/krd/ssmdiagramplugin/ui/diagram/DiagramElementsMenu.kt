package com.reznik.krd.ssmdiagramplugin.ui.diagram

import javax.swing.JCheckBoxMenuItem
import javax.swing.JMenuItem
import javax.swing.JPopupMenu

/** Управляет видимостью элементов текущей диаграммы. */
internal class DiagramElementsMenu(
    private val onChange: (DiagramDisplayOptions) -> Unit
) : JPopupMenu() {
    private val transitions = JCheckBoxMenuItem("Transitions", true)
    private val events = JCheckBoxMenuItem("Events", true)
    private val guards = JCheckBoxMenuItem("Guards", true)
    private val actions = JCheckBoxMenuItem("Actions", true)
    private val choiceNames = JCheckBoxMenuItem("Choice names", true)
    private val markers = JCheckBoxMenuItem("Start and end markers", true)
    private val showAll = JMenuItem("Show all")
    private val labelItems = listOf(events, guards, actions)
    private val elementItems = listOf(transitions, events, guards, actions, choiceNames, markers)

    init {
        elementItems.forEach { item ->
            add(item)
            item.addActionListener { applySelection() }
        }
        addSeparator()
        add(showAll)
        showAll.isEnabled = false
        showAll.addActionListener {
            elementItems.forEach { it.isSelected = true }
            applySelection()
        }
    }

    private fun applySelection() {
        labelItems.forEach { it.isEnabled = transitions.isSelected }
        showAll.isEnabled = elementItems.any { !it.isSelected }
        onChange(
            DiagramDisplayOptions(
                hideGuards = !guards.isSelected,
                hideActions = !actions.isSelected,
                hideEvents = !events.isSelected,
                hideTransitions = !transitions.isSelected,
                hideChoiceNames = !choiceNames.isSelected,
                hideMarkers = !markers.isSelected
            )
        )
    }
}
