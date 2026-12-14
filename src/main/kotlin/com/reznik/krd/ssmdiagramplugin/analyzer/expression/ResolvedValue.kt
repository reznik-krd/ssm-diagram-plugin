package com.reznik.krd.ssmdiagramplugin.analyzer.expression

import com.intellij.psi.PsiElement
import com.intellij.psi.PsiParameter

/**
 * Хранит разрешённое значение enum и PSI-элемент для последующей навигации в исходный код.
 */
data class ResolvedValue(
    val name: String,
    val source: PsiElement,
    val iterationParameter: PsiParameter? = null
)
