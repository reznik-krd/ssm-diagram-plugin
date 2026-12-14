package com.reznik.krd.ssmdiagramplugin.analyzer

import com.intellij.psi.PsiJavaFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.psi.PsiEnumConstant

class LoopEventTest : BasePlatformTestCase() {
    private fun transitions(body: String): List<com.reznik.krd.ssmdiagramplugin.model.SsmTransition> {
        myFixture.addFileToProject("org/springframework/statemachine/config/builders/StateMachineTransitionConfigurer.java", """
            package org.springframework.statemachine.config.builders;
            public interface StateMachineTransitionConfigurer<S, E> {
                StateMachineTransitionConfigurer<S, E> withExternal();
                StateMachineTransitionConfigurer<S, E> source(S s);
                StateMachineTransitionConfigurer<S, E> target(S s);
                StateMachineTransitionConfigurer<S, E> event(E e);
            }
        """.trimIndent())
        val file = myFixture.configureByText("Config.java", """
            import org.springframework.statemachine.config.builders.StateMachineTransitionConfigurer;
            class Config {
                enum S { A, B }
                enum E { START, STOP }
                E dynamic() { return E.START; }
                void configure(StateMachineTransitionConfigurer<S, E> t) { $body }
            }
        """.trimIndent()) as PsiJavaFile
        return SsmTransitionAnalyzer().analyze(file.classes.single())
    }

    fun testEventIterationRetainsNavigationForEveryConstant() {
        val edges = transitions("for (E e : E.values()) { t.withExternal().source(S.A).target(S.B).event(e); }")
        assertEquals(listOf("START", "STOP"), edges.map { it.event })
        for (edge in edges) assertEquals(edge.event, (edge.eventElement as PsiEnumConstant).name)
    }

    fun testMissingEventStillHasOneTransition() {
        val chain = "t.withExternal().source(S.A).target(S.B)"
        val noEvent = transitions("$chain;").single()
        assertNull(noEvent.event)
        assertNull(noEvent.eventElement)
    }

    fun testUnresolvedEventRetainsSourceExpression() {
        val edge = transitions("t.withExternal().source(S.A).target(S.B).event(dynamic());").single()
        assertEquals("dynamic()", edge.event)
        assertEquals("dynamic()", edge.eventElement?.text)
    }
}
