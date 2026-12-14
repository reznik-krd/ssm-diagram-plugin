package com.reznik.krd.ssmdiagramplugin.analyzer.psi

import com.intellij.psi.PsiClass
import com.intellij.psi.PsiMethod
import com.intellij.psi.PsiMethodCallExpression
import com.intellij.psi.util.InheritanceUtil
import com.intellij.psi.util.PsiTreeUtil

private const val TRANSITION_CONFIGURER =
    "org.springframework.statemachine.config.builders.StateMachineTransitionConfigurer"

/** Обходит configure и вызванные из него методы этого класса, не заходя в другие конфигурации. */
internal fun reachableTransitionCalls(configClass: PsiClass): List<PsiMethodCallExpression> {
    val pending = ArrayDeque<PsiMethod>()
    configClass.findMethodsByName("configure", false).filterTo(pending) { method ->
        val parameter = method.parameterList.parameters.singleOrNull() ?: return@filterTo false
        InheritanceUtil.isInheritor(parameter.type, TRANSITION_CONFIGURER)
    }
    val visited = mutableSetOf<PsiMethod>()
    val result = mutableListOf<PsiMethodCallExpression>()
    while (pending.isNotEmpty()) {
        val method = pending.removeFirst()
        if (!visited.add(method)) continue
        val body = method.body ?: continue
        for (call in PsiTreeUtil.findChildrenOfType(body, PsiMethodCallExpression::class.java)) {
            if (PsiTreeUtil.getParentOfType(call, PsiClass::class.java) != configClass) continue
            val reference = call.methodExpression
            if (reference.referenceName == "withExternal" || reference.referenceName == "withChoice") {
                val receiver = reference.qualifierExpression?.type ?: continue
                if (InheritanceUtil.isInheritor(receiver, TRANSITION_CONFIGURER)) result += call
            } else {
                val helper = call.resolveMethod() ?: continue
                if (helper.containingClass == configClass) pending.addLast(helper)
            }
        }
    }
    return result
}
