package com.reznik.krd.ssmdiagramplugin.analyzer

import com.intellij.psi.PsiClass
import com.intellij.psi.PsiExpression
import com.intellij.psi.PsiMethodCallExpression
import com.intellij.psi.PsiReferenceExpression
import com.reznik.krd.ssmdiagramplugin.analyzer.psi.collectFluentChain
import com.reznik.krd.ssmdiagramplugin.analyzer.psi.findCall
import com.intellij.psi.util.PsiTreeUtil
import com.reznik.krd.ssmdiagramplugin.analyzer.expression.ComponentReferenceResolver
import com.reznik.krd.ssmdiagramplugin.analyzer.expression.ExpressionResolver
import com.reznik.krd.ssmdiagramplugin.analyzer.expression.ResolvedValue
import com.reznik.krd.ssmdiagramplugin.model.SsmTransition
import com.reznik.krd.ssmdiagramplugin.model.SsmAction
import com.reznik.krd.ssmdiagramplugin.model.SsmComponentReference

/**
 * Извлекает внешние переходы, события, guards и actions из конфигурации StateMachine.
 */
class SsmTransitionAnalyzer {

    private val expressionResolver = ExpressionResolver()

    private val componentResolver = ComponentReferenceResolver()

    /**
     * Анализирует переданный PSI-элемент и возвращает соответствующую модель.
     */
    fun analyze(configClass: PsiClass): List<SsmTransition> {
        val transitions = mutableListOf<SsmTransition>()

        val calls = PsiTreeUtil.findChildrenOfType(configClass, PsiMethodCallExpression::class.java)

        calls
            .filter { it.methodExpression.referenceName == "withExternal" }
            .forEach { withExternal -> transitions += parseExternalTransition(withExternal) }

        return transitions
    }

    /** Разбирает внешний переход конфигурации Spring StateMachine. */
    private fun parseExternalTransition(withExternal: PsiMethodCallExpression): List<SsmTransition> {
        /*
         * Собираем ТОЛЬКО текущий transition.
         *
         * Например:
         *
         * withExternal()
         *   .source(...)
         *   .target(...)
         *   .event(...)
         *   .guard(...)
         *   .action(...)
         *
         * Как только встречаем .and(),
         * текущий transition закончился.
         */
        val chain = collectFluentChain(withExternal)
        val sourceCall = chain.findCall("source") ?: return emptyList()
        val targetCall = chain.findCall("target") ?: return emptyList()

        val sourceExpression = sourceCall
            .argumentList
            .expressions
            .firstOrNull()
            ?: return emptyList()

        val targetExpression = targetCall
            .argumentList
            .expressions
            .firstOrNull()
            ?: return emptyList()

        val sources = resolve(sourceExpression)
        val targets = resolve(targetExpression)

        if (sources.isEmpty() || targets.isEmpty()) {
            return emptyList()
        }

        val eventExpression = chain
            .findCall("event")
            ?.argumentList
            ?.expressions
            ?.firstOrNull()

        val guardExpression = chain
            .findCall("guard")
            ?.argumentList
            ?.expressions
            ?.firstOrNull()

        val actions = chain
            .filter { it.methodExpression.referenceName == "action" }
            .mapNotNull(::parseAction)

        val guard = guardExpression?.let(componentResolver::resolve)
        val events = eventExpression?.let { expression ->
            resolve(expression).ifEmpty {
                listOf(ResolvedValue(resolveReferenceName(expression) ?: expression.text, expression))
            }
        } ?: listOf(null)

        return events.flatMap { event -> transitionsForEvent(sources, targets, event, guard, actions) }
    }

    private fun transitionsForEvent(
        sources: List<ResolvedValue>,
        targets: List<ResolvedValue>,
        event: ResolvedValue?,
        guard: SsmComponentReference?,
        actions: List<SsmAction>
    ): List<SsmTransition> {
        return sources.flatMap { source ->
            // Повторная ссылка на одну переменную в рамках итерации имеет то же значение.
            val sameIteration = source.iterationParameter != null &&
                source.iterationParameter == targets.first().iterationParameter
            val destinations = if (sameIteration) listOf(source) else targets
            destinations.map { target ->
                SsmTransition(
                    source = source.name,
                    target = target.name,
                    event = event?.name,
                    guard = guard,
                    actions = actions,
                    sourceElement = source.source,
                    targetElement = target.source,
                    eventElement = event?.source
                )
            }
        }
    }

    /** Извлекает action из выражения конфигурации перехода. */
    private fun parseAction(call: PsiMethodCallExpression): SsmAction? {
        val arguments = call.argumentList.expressions
        val actionExpression = arguments.getOrNull(0) ?: return null
        val errorActionExpression = arguments.getOrNull(1)
        val action = componentResolver.resolve(actionExpression) ?: return null
        val errorAction = errorActionExpression?.let(componentResolver::resolve)
        return SsmAction(
            action = action,
            errorAction = errorAction
        )
    }

    /** Преобразует выражение PSI в разрешённое значение. */
    private fun resolve(expression: PsiExpression): List<ResolvedValue> {
        return expressionResolver.resolve(expression)
    }

    /** Определяет имя ссылки на компонент. */
    private fun resolveReferenceName(expression: PsiExpression): String? {
        return when (expression) {
            is PsiReferenceExpression -> expression.referenceName
            else -> expression.text
        }
    }
}
