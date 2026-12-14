package com.reznik.krd.ssmdiagramplugin.ui

import com.intellij.openapi.application.impl.NonBlockingReadActionImpl
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.replaceService
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.PsiFile
import java.awt.Container
import javax.swing.JButton
import javax.swing.JComboBox

class ConfigRefreshTest : BasePlatformTestCase() {
    override fun setUp() {
        super.setUp()
        project.replaceService(SsmDiagramService::class.java, SsmDiagramService(), testRootDisposable)
        myFixture.addFileToProject(
            "org/springframework/statemachine/config/EnumStateMachineConfigurerAdapter.java",
            "package org.springframework.statemachine.config; public class EnumStateMachineConfigurerAdapter<S,E> {}"
        )
    }

    private fun Container.descendants(): List<java.awt.Component> =
        components.flatMap { listOf(it) + if (it is Container) it.descendants() else emptyList() }

    private fun panel(): SsmDiagramToolWindowPanel {
        val panel = SsmDiagramToolWindowPanel(project)
        NonBlockingReadActionImpl.waitForAsyncTaskCompletion()
        return panel
    }

    private fun Container.click(name: String) {
        val button = descendants().filterIsInstance<JButton>().single { it.text == name }
        assertTrue("$name should be enabled", button.isEnabled)
        button.doClick(0)
        NonBlockingReadActionImpl.waitForAsyncTaskCompletion()
    }

    private fun addConfig(name: String): PsiFile =
        myFixture.addFileToProject("demo/$name.java", """
            package demo;
            import org.springframework.statemachine.config.EnumStateMachineConfigurerAdapter;
            public class $name extends EnumStateMachineConfigurerAdapter<$name.S, $name.E> {
                enum S { A, B }
                enum E { START }
            }
        """.trimIndent())

    fun testRefreshFindsFirstConfigAndUpdatesAfterDeletion() {
        val panel = panel()
        val configs = panel.descendants().filterIsInstance<JComboBox<*>>().single { it.itemCount == 0 }
        val file = addConfig("First")
        panel.click("Refresh")
        assertEquals(1, configs.itemCount)
        assertNull(SsmDiagramService.getInstance(project).currentModel())
        WriteCommandAction.runWriteCommandAction(project) { file.delete() }
        panel.click("Refresh")
        assertEquals(0, configs.itemCount)
    }

    fun testRefreshRebuildsDisplayedConfigAfterListChanges() {
        addConfig("Second")
        val panel = panel()
        val configs = panel.descendants().filterIsInstance<JComboBox<*>>().single { it.itemCount == 1 }
        panel.click("Generate")
        val service = SsmDiagramService.getInstance(project)
        val before = service.currentModel()
        assertEquals("Second", before?.config?.configName)
        addConfig("First")
        panel.click("Refresh")
        // Поиск запускает вторую read action для построения модели.
        NonBlockingReadActionImpl.waitForAsyncTaskCompletion()
        assertEquals(2, configs.itemCount)
        assertEquals(1, configs.selectedIndex)
        assertNotSame(before, service.currentModel())
        assertEquals("Second", service.currentModel()?.config?.configName)
    }
}
