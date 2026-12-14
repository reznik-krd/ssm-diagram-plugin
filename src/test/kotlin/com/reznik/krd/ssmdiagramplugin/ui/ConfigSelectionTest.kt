package com.reznik.krd.ssmdiagramplugin.ui

import com.intellij.openapi.application.impl.NonBlockingReadActionImpl
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.replaceService
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.psi.PsiJavaFile
import com.reznik.krd.ssmdiagramplugin.analyzer.SsmConfigFinder
import com.reznik.krd.ssmdiagramplugin.analyzer.SsmConfigTarget
import java.awt.Container
import javax.swing.JButton
import javax.swing.JComboBox

class ConfigSelectionTest : BasePlatformTestCase() {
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

    private fun addConfigs(pkg: String) = myFixture.addFileToProject("$pkg/Container.java", """
        package $pkg;
        import org.springframework.statemachine.config.EnumStateMachineConfigurerAdapter;
        enum S { A, B }
        enum E { START }
        class First extends EnumStateMachineConfigurerAdapter<S,E> {}
        class Second extends EnumStateMachineConfigurerAdapter<S,E> {}
    """.trimIndent()) as PsiJavaFile

    fun testGenerateOpenAndRefreshUseSecondClass() {
        val file = addConfigs("demo")
        val panel = SsmDiagramToolWindowPanel(project)
        NonBlockingReadActionImpl.waitForAsyncTaskCompletion()
        val controls = panel.descendants()
        val configs = controls.filterIsInstance<JComboBox<*>>().single { it.selectedItem is SsmConfigTarget }
        assertEquals(2, configs.itemCount)
        configs.selectedIndex = 1

        fun click(name: String) {
            controls.filterIsInstance<JButton>().single { it.text == name }.doClick(0)
            NonBlockingReadActionImpl.waitForAsyncTaskCompletion()
        }
        click("Generate")
        val expected = file.classes.single { it.name == "Second" }
        val service = SsmDiagramService.getInstance(project)
        assertEquals(expected, service.currentModel()?.config?.configClass)
        assertEquals(1, configs.selectedIndex)
        click("Open")
        val editor = FileEditorManager.getInstance(project).selectedTextEditor
        assertEquals(expected.textOffset, editor?.caretModel?.offset)

        configs.selectedIndex = 0
        click("Refresh")
        NonBlockingReadActionImpl.waitForAsyncTaskCompletion()
        assertEquals(expected, service.currentModel()?.config?.configClass)
        assertEquals(1, configs.selectedIndex)
    }

    fun testFileChooserIsScopedAndProjectListDisambiguatesNames() {
        val file = addConfigs("demo")
        addConfigs("other")
        val finder = SsmConfigFinder()
        val choices = finder.findAll(project, file)
        assertEquals(listOf("First", "Second"), choices.map { it.label })
        assertTrue(choices.all { it.pointer.element?.containingFile == file })
        assertEquals(
            listOf("demo.First", "demo.Second", "other.First", "other.Second"),
            finder.findAll(project).map { it.label }
        )
    }
}
