package com.reznik.krd.ssmdiagramplugin.analyzer

import com.intellij.psi.PsiJavaFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class NestedConfigTest : BasePlatformTestCase() {
    private fun analyze(source: String) = run {
        myFixture.addFileToProject(
            "org/springframework/statemachine/config/EnumStateMachineConfigurerAdapter.java",
            "package org.springframework.statemachine.config; public class EnumStateMachineConfigurerAdapter<S,E> {}"
        )
        val file = myFixture.addFileToProject("demo/Container.java", """
            package demo;
            import org.springframework.statemachine.config.EnumStateMachineConfigurerAdapter;
            enum S { A, B }
            enum E { START }
            $source
        """.trimIndent()) as PsiJavaFile
        SsmPsiAnalyzer().analyze(file)?.config
    }

    fun testFindsConfigurationInsideNestedContainer() {
        val config = analyze("""
            public class Container {
                static class Unrelated {}
                public static class Group {
                    public static class Nested extends EnumStateMachineConfigurerAdapter<S,E> {}
                }
            }
        """)
        assertEquals("demo.Container.Group.Nested", config?.configClass?.qualifiedName)
        assertEquals("S", config?.stateName)
        assertEquals("E", config?.eventName)
    }

    fun testTopLevelConfigurationRetainsPriority() {
        val config = analyze("""
            public class Container {
                static class Inner extends EnumStateMachineConfigurerAdapter<S,E> {}
            }
            class TopLevel extends EnumStateMachineConfigurerAdapter<S,E> {}
        """)
        assertEquals("TopLevel", config?.configName)
    }
}
