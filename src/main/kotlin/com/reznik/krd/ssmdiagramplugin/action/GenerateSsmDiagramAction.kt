package com.reznik.krd.ssmdiagramplugin.action

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.psi.PsiJavaFile
import com.intellij.psi.PsiManager
import com.reznik.krd.ssmdiagramplugin.service.SsmBackgroundTaskService
import com.reznik.krd.ssmdiagramplugin.ui.SsmDiagramService

/**
 * Запускает построение диаграммы StateMachine из контекстного меню IntelliJ IDEA.
 */
class GenerateSsmDiagramAction : AnAction() {

    /**
     * Запускает анализ выбранного файла и показывает построенную диаграмму.
     */
    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val virtualFile = event.getData(CommonDataKeys.VIRTUAL_FILE) ?: return
        val psiFile = PsiManager.getInstance(project).findFile(virtualFile)

        if (psiFile !is PsiJavaFile) {
            Messages.showWarningDialog(
                project,
                "Selected file is not a Java file.",
                DIALOG_TITLE
            )
            return
        }

        ToolWindowManager.getInstance(project).getToolWindow(TOOL_WINDOW_ID)?.show()

        val backgroundTaskService = SsmBackgroundTaskService(project)
        val onError: (Throwable) -> Unit = { error ->
            val detail = error.message?.takeIf { it.isNotBlank() }?.let { "\n\n$it" }.orEmpty()
            Messages.showErrorDialog(project, "Failed to generate StateMachine diagram.$detail", DIALOG_TITLE)
        }
        fun notFound() = Messages.showWarningDialog(
            project, "Spring StateMachine configuration was not found.", DIALOG_TITLE
        )

        backgroundTaskService.findConfigurations(
            file = psiFile,
            onSuccess = { configs ->
                if (configs.isEmpty()) {
                    notFound()
                    return@findConfigurations
                }
                val target = configs.singleOrNull() ?: run {
                    val labels = configs.map { it.label }.toTypedArray()
                    val index = Messages.showChooseDialog(
                        project, "Select a StateMachine configuration", DIALOG_TITLE,
                        Messages.getQuestionIcon(), labels, labels.first()
                    )
                    configs.getOrNull(index) ?: return@findConfigurations
                }
                backgroundTaskService.analyze(
                    target = target,
                    onSuccess = { model ->
                        if (model == null) notFound() else SsmDiagramService.getInstance(project).show(model)
                    },
                    onError = onError
                )
            },
            onError = onError
        )
    }

    private companion object {
        const val TOOL_WINDOW_ID = "SSM Diagram"
        const val DIALOG_TITLE = "Spring StateMachine Diagram"
    }
}