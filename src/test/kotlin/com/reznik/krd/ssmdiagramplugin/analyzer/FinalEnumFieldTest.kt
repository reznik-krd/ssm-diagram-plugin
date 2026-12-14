package com.reznik.krd.ssmdiagramplugin.analyzer

import com.intellij.psi.PsiJavaFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.psi.PsiEnumConstant

class FinalEnumFieldTest : BasePlatformTestCase() {
    override fun setUp() {
        super.setUp()
        myFixture.addFileToProject("org/springframework/statemachine/config/builders/StateMachineTransitionConfigurer.java", """
            package org.springframework.statemachine.config.builders;
            public interface StateMachineTransitionConfigurer<S, E> {
                StateMachineTransitionConfigurer<S, E> withExternal();
                StateMachineTransitionConfigurer<S, E> source(S s);
                StateMachineTransitionConfigurer<S, E> target(S s);
                StateMachineTransitionConfigurer<S, E> event(E e);
            }
        """.trimIndent())
    }

    fun testChainedFieldsResolveToTheEnumDeclaration() {
        val file = myFixture.configureByText("Config.java", """
            import org.springframework.statemachine.config.builders.StateMachineTransitionConfigurer;
            class Config {
                enum S { A, C }
                static final S DEST = S.C;
                final S alias = DEST;
                interface StateMachineStateConfigurer {
                    StateMachineStateConfigurer initial(S s);
                    StateMachineStateConfigurer state(S s);
                }
                void configure(StateMachineStateConfigurer s) { s.initial(S.A).state(alias); }
                void configure(StateMachineTransitionConfigurer<S, S> t) {
                    t.withExternal().source(S.A).target(DEST);
                }
            }
        """.trimIndent()) as PsiJavaFile
        val config = file.classes.single()
        val states = SsmStateAnalyzer().analyze(config)
        assertEquals(setOf("A", "C"), states.map { it.name }.toSet())
        val edge = SsmTransitionAnalyzer().analyze(config).single()
        assertEquals("C", edge.target)
        assertEquals("C", (edge.targetElement as PsiEnumConstant).name)
        assertEquals(states.single { it.name == "C" }.source, edge.targetElement)
    }

    fun testMutableAndCyclicAliasesAreNotExpanded() {
        val file = myFixture.configureByText("Config.java", """
            import org.springframework.statemachine.config.builders.StateMachineTransitionConfigurer;
            class Config {
                enum S { A, B }
                static S mutable = S.B;
                static final S X = Config.Y;
                static final S Y = Config.X;
                void configure(StateMachineTransitionConfigurer<S, S> t) {
                    t.withExternal().source(S.A).target(mutable);
                    t.withExternal().source(S.A).target(X);
                    t.withExternal().source(S.A).target(S.B);
                }
            }
        """.trimIndent()) as PsiJavaFile
        assertEquals("B", SsmTransitionAnalyzer().analyze(file.classes.single()).single().target)
    }
}
