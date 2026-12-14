package com.reznik.krd.ssmdiagramplugin.analyzer.expression

import com.intellij.openapi.util.RecursionManager
import com.intellij.psi.*
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.psi.util.PsiUtil

/**
 * Разрешает PSI-выражения состояний и событий в конкретные enum-константы.
 */
class ExpressionResolver {

    /**
     * Разрешает PSI-выражение в модельное значение или ссылку.
     */
    fun resolve(expression: PsiExpression): List<ResolvedValue> {
        return when (expression) {
            is PsiReferenceExpression -> resolveReference(expression)
            is PsiMethodCallExpression -> resolveMethodCall(expression)
            else -> emptyList()
        }
    }

    /**
     * Разрешает ссылочное PSI-выражение.
     */
    private fun resolveReference(expression: PsiReferenceExpression): List<ResolvedValue> {
        val resolved = expression.resolve()

        return when (resolved) {
            is PsiEnumConstant -> listOf(ResolvedValue(name = resolved.name, source = resolved))
            is PsiField -> resolveField(resolved)
            is PsiLocalVariable -> resolveLocalVariable(resolved)
            is PsiParameter -> resolveParameter(resolved)
            else -> emptyList()
        }
    }

    private fun resolveField(field: PsiField): List<ResolvedValue> {
        if (!field.hasModifierProperty(PsiModifier.FINAL)) return emptyList()
        val initializer = field.initializer ?: return emptyList()
        return RecursionManager.doPreventingRecursion(field, false) { resolve(initializer) }.orEmpty()
    }

    /**
     * Разрешает поддерживаемый вызов метода, например values() или collection of().
     */
    private fun resolveMethodCall(expression: PsiMethodCallExpression): List<ResolvedValue> {
        val methodName = expression.methodExpression.referenceName

        return when (methodName) {

            /*
             * CarState.values()
             *
             * Resolve qualifier CarState to PsiClass,
             * then return every enum constant.
             */
            "values" -> resolveEnumValues(expression)

            /*
             * Set.of(...)
             * List.of(...)
             * EnumSet.allOf(...)
             *
             * Each argument may itself resolve into
             * one or several values.
             *
             * Therefore:
             *
             * Set.of(CarState.values())
             *
             * becomes all CarState constants.
             */
            "of" -> expression.argumentList.expressions.flatMap(::resolve)
            "allOf" -> resolveEnumAllOf(expression)
            else -> emptyList()
        }
    }

    /**
     * Возвращает все константы enum для вызова values().
     */
    private fun resolveEnumValues(expression: PsiMethodCallExpression): List<ResolvedValue> {
        val qualifier = expression.methodExpression.qualifierExpression ?: return emptyList()
        val enumClass = resolveClass(qualifier) ?: return emptyList()

        if (!enumClass.isEnum) {
            return emptyList()
        }

        return enumClass.fields
            .filterIsInstance<PsiEnumConstant>()
            .map { constant ->
                ResolvedValue(
                    name = constant.name,
                    source = constant
                )
            }
    }

    /**
     * Возвращает все enum-константы из EnumSet.allOf(CarState.class).
     */
    private fun resolveEnumAllOf(
        expression: PsiMethodCallExpression
    ): List<ResolvedValue> {

        val argument = expression.argumentList
            .expressions
            .firstOrNull() as? PsiClassObjectAccessExpression
            ?: return emptyList()

        val enumClass = PsiUtil.resolveClassInClassTypeOnly(
            argument.operand.type
        ) ?: return emptyList()

        if (!enumClass.isEnum) {
            return emptyList()
        }

        return enumClass.fields
            .filterIsInstance<PsiEnumConstant>()
            .map { constant ->
                ResolvedValue(
                    name = constant.name,
                    source = constant
                )
            }
    }

    /**
     * Разрешает PSI-тип или выражение до соответствующего класса.
     */
    private fun resolveClass(expression: PsiExpression): PsiClass? {
        return when (expression) {
            is PsiReferenceExpression -> {
                when (val resolved = expression.resolve()) {
                    is PsiClass -> resolved
                    else -> null
                }
            }
            else -> null
        }
    }

    /**
     * Разрешает локальную переменную через её инициализатор.
     */
    private fun resolveLocalVariable(variable: PsiLocalVariable): List<ResolvedValue> {
        val initializer = variable.initializer ?: return emptyList()
        return resolve(initializer)
    }

    /**
     * Разрешает параметр foreach через коллекцию, по которой выполняется цикл.
     */
    private fun resolveParameter(parameter: PsiParameter): List<ResolvedValue> {
        val foreach = PsiTreeUtil.getParentOfType(
                parameter,
                PsiForeachStatement::class.java
        ) ?: return emptyList()

        if (foreach.iterationParameter != parameter) {
            return emptyList()
        }

        val iteratedValue = foreach.iteratedValue ?: return emptyList()
        return resolveCollection(iteratedValue).map { it.copy(iterationParameter = parameter) }
    }

    /**
     * Разрешает выражение коллекции в набор конкретных значений.
     */
    private fun resolveCollection(expression: PsiExpression): List<ResolvedValue> {

        /*
         * First try the generic resolver.
         *
         * This already understands:
         *
         * List.of(...)
         * Set.of(...)
         * CarState.values()
         */
        val directlyResolved = resolve(expression)
        if (directlyResolved.isNotEmpty()) {
            return directlyResolved
        }

        /*
         * Collection stored inside a local variable:
         *
         * List<CarState> states = List.of(...);
         *
         * for (CarState state : states) { ... }
         */
        if (expression is PsiReferenceExpression) {
            val resolved = expression.resolve()

            if (resolved is PsiLocalVariable) {
                val initializer = resolved.initializer ?: return emptyList()
                return resolveCollection(initializer)
            }
        }

        return emptyList()
    }
}