package com.reznik.krd.ssmdiagramplugin.ui

import com.intellij.openapi.application.impl.NonBlockingReadActionImpl
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.replaceService
import java.awt.Container
import java.awt.Rectangle
import javax.swing.JButton
import javax.swing.SwingUtilities

class ConfigToolbarTest : BasePlatformTestCase() {
    private fun Container.descendants(): List<java.awt.Component> =
        components.flatMap { listOf(it) + if (it is Container) it.descendants() else emptyList() }

    fun testConfigurationButtonsFitNarrowAndWideToolWindows() {
        project.replaceService(SsmDiagramService::class.java, SsmDiagramService(), testRootDisposable)
        val panel = SsmDiagramToolWindowPanel(project)
        NonBlockingReadActionImpl.waitForAsyncTaskCompletion()
        val export = panel.descendants().filterIsInstance<JButton>().single { it.text == "Export SVG" }
        val row = export.parent
        for (width in listOf(500, 1400, 500)) {
            panel.setSize(width, 700)
            panel.doLayout()
            row.parent.doLayout()
            row.doLayout()
            for (button in row.components.filterIsInstance<JButton>()) {
                val area = SwingUtilities.convertRectangle(row, button.bounds, panel)
                assertTrue("${button.text} at $area outside ${panel.size}", Rectangle(panel.size).contains(area))
                assertTrue("${button.text} outside ${row.size}", Rectangle(row.size).contains(button.bounds))
            }
        }
    }
}
