package com.reznik.krd.ssmdiagramplugin.analyzer

import com.intellij.psi.PsiJavaFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class LoopEndpointTest : BasePlatformTestCase() {
    private fun endpoints(body: String): List<String> {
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
                enum S { A, B, C }
                void configure(StateMachineTransitionConfigurer<S, S> t) { $body }
            }
        """.trimIndent()) as PsiJavaFile
        return SsmTransitionAnalyzer().analyze(file.classes.single()).map { it.source + it.target }.sorted()
    }

    fun testOneBindingForRepeatedVariable() {
        val edges = endpoints("for (S s : S.values()) { t.withExternal().source(s).target(s); }")
        assertEquals(listOf("AA", "BB", "CC"), edges)
    }

    fun testLocalAliasPreservesBinding() {
        val edges = endpoints("for (S s : S.values()) { S alias = s; t.withExternal().source(s).target(alias); }")
        assertEquals(listOf("AA", "BB", "CC"), edges)
    }

    fun testIndependentLoopsKeepAllPairs() {
        val edges = endpoints("""
            for (S a : S.values()) {
                for (S b : S.values()) { t.withExternal().source(a).target(b); }
            }
        """)
        assertEquals(listOf("AA", "AB", "AC", "BA", "BB", "BC", "CA", "CB", "CC"), edges)
    }
}
