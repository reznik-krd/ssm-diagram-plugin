package com.reznik.krd.ssmdiagramplugin.analyzer

import com.intellij.psi.PsiJavaFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class ReachableTransitionsTest : BasePlatformTestCase() {
    private fun config(methods: String) = run {
        myFixture.addFileToProject("org/springframework/statemachine/config/builders/StateMachineTransitionConfigurer.java", """
            package org.springframework.statemachine.config.builders;
            public interface StateMachineTransitionConfigurer<S, E> {
                StateMachineTransitionConfigurer<S, E> withExternal();
                StateMachineTransitionConfigurer<S, E> source(S s);
                StateMachineTransitionConfigurer<S, E> target(S s);
                StateMachineTransitionConfigurer<S, E> withChoice();
                StateMachineTransitionConfigurer<S, E> last(S s);
            }
        """.trimIndent())
        val file = myFixture.configureByText("Config.java", """
            import org.springframework.statemachine.config.builders.StateMachineTransitionConfigurer;
            class Config {
                enum S { A, B, C }
                $methods
            }
        """.trimIndent()) as PsiJavaFile
        file.classes.single()
    }

    fun testUnusedAndUnrelatedCallsAreExcluded() {
        val config = config("""
            void configure(StateMachineTransitionConfigurer<S, S> t) {
                t.withExternal().source(S.A).target(S.B);
                new Other().withExternal().source(S.B).target(S.A);
            }
            void unused(StateMachineTransitionConfigurer<S, S> t) {
                t.withExternal().source(S.B).target(S.C);
                t.withChoice().source(S.B).last(S.C);
            }
            static class Other {
                Other withExternal() { return this; }
                Other source(S s) { return this; }
                Other target(S s) { return this; }
            }
        """)
        val edge = SsmTransitionAnalyzer().analyze(config).single()
        assertEquals("A", edge.source)
        assertEquals("B", edge.target)
        assertEmpty(SsmChoiceAnalyzer().analyze(config))
    }

    fun testReachableHelpersAreFollowedOnceEvenWithRecursion() {
        val config = config("""
            void configure(StateMachineTransitionConfigurer<S, S> t) { first(t); }
            void first(StateMachineTransitionConfigurer<S, S> t) {
                t.withExternal().source(S.A).target(S.B);
                second(t);
            }
            void second(StateMachineTransitionConfigurer<S, S> t) {
                t.withChoice().source(S.B).last(S.C);
                if (false) first(t);
            }
        """)
        assertEquals("B", SsmTransitionAnalyzer().analyze(config).single().target)
        assertEquals("C", SsmChoiceAnalyzer().analyze(config).single().branches.single().target)
    }
}
