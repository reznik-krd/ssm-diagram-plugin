package com.reznik.krd.ssmdiagramplugin.analyzer

import com.intellij.psi.PsiJavaFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class LoopEndpointTest : BasePlatformTestCase() {
    private fun endpoints(body: String): List<String> {
        val file = myFixture.configureByText("Config.java", """
            class Config {
                enum S { A, B, C }
                interface StateMachineTransitionConfigurer {
                    StateMachineTransitionConfigurer withExternal();
                    StateMachineTransitionConfigurer source(S s);
                    StateMachineTransitionConfigurer target(S s);
                }
                void configure(StateMachineTransitionConfigurer t) { $body }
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
