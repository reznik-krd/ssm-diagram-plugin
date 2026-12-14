package com.reznik.krd.ssmdiagramplugin.analyzer

import com.intellij.openapi.project.Project
import com.intellij.psi.JavaPsiFacade
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiJavaFile
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.searches.ClassInheritorsSearch

/** Файл различает модули, полное имя различает классы внутри одного файла. */
data class SsmConfigPath(val filePath: String, val qualifiedName: String) {
    companion object {
        fun from(psiClass: PsiClass): SsmConfigPath? {
            val file = psiClass.containingFile as? PsiJavaFile ?: return null
            return SsmConfigPath(file.virtualFile?.path ?: return null, psiClass.qualifiedName ?: return null)
        }
    }
}

data class SsmConfigTarget(
    val path: SsmConfigPath,
    val pointer: SmartPsiElementPointer<PsiClass>,
    val label: String
)

/** Ищет конфигурации Spring StateMachine в проекте или выбранном Java-файле. */
class SsmConfigFinder {
    fun findAll(project: Project, file: PsiJavaFile? = null): List<SsmConfigTarget> {
        val scope = if (file == null) GlobalSearchScope.projectScope(project) else GlobalSearchScope.fileScope(file)
        val configurerClass = JavaPsiFacade.getInstance(project)
            .findClass(CONFIGURER_CLASS, GlobalSearchScope.allScope(project))
            ?: return emptyList()

        val targets = ClassInheritorsSearch.search(configurerClass, scope, true).findAll()
            .mapNotNull { psiClass ->
                val path = SsmConfigPath.from(psiClass) ?: return@mapNotNull null
                val name = psiClass.name ?: return@mapNotNull null
                SsmConfigTarget(path, SmartPointerManager.createPointer(psiClass), name)
            }
            .distinctBy { it.path }
        val names = targets.groupingBy { it.label }.eachCount()
        val qualifiedNames = targets.groupingBy { it.path.qualifiedName }.eachCount()
        return targets.map { target ->
            when {
                names[target.label] == 1 -> target
                qualifiedNames[target.path.qualifiedName] == 1 -> target.copy(label = target.path.qualifiedName)
                else -> target.copy(label = "${target.path.qualifiedName} (${target.path.filePath})")
            }
        }.sortedBy { it.label }
    }

    private companion object {
        const val CONFIGURER_CLASS = "org.springframework.statemachine.config.EnumStateMachineConfigurerAdapter"
    }
}
