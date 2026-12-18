package com.yszln.openinterminal

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.ActionGroup
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.vfs.VirtualFile
import java.nio.file.Paths

/** Selected local files or folders in the project tree or editor. */
private fun selectedLocalFiles(e: AnActionEvent): List<VirtualFile> =
    e.getData(CommonDataKeys.VIRTUAL_FILE_ARRAY)?.filter { it.isInLocalFileSystem }.orEmpty()

/**
 * Submenu under the project view and editor context menus. Each configured agent becomes one
 * entry, followed by a shortcut to the settings page.
 */
class OpenAgentActionGroup : ActionGroup() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isVisible = TerminalLauncher.isSupported() &&
            e.project?.basePath != null && selectedLocalFiles(e).isNotEmpty()
    }

    override fun getChildren(e: AnActionEvent?): Array<AnAction> {
        val settings = OpenInTerminalSettings.getInstance().state
        val agents = AgentCommandBuilder.menuAgents(
            settings.hiddenBuiltinAgents,
            settings.customAgents,
        )
        val items = agents.map { OpenAgentAction(it) }.toMutableList<AnAction>()
        if (items.isNotEmpty()) items.add(Separator.getInstance())
        items.add(OpenSettingsAction())
        return items.toTypedArray()
    }
}

/** Opens one agent at the project root and optionally prefills the selected paths. */
class OpenAgentAction(private val agent: AgentSpec) : AnAction(agent.name) {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = TerminalLauncher.isSupported() &&
            e.project?.basePath != null && selectedLocalFiles(e).isNotEmpty()
    }

    override fun actionPerformed(e: AnActionEvent) {
        val files = selectedLocalFiles(e)
        if (files.isEmpty()) return
        val project = e.project

        if (!TerminalLauncher.isSupported()) {
            notify(project, "OpenInTerminal currently supports Windows only.", NotificationType.WARNING)
            return
        }

        val projectRoot = project?.basePath
        if (projectRoot == null) {
            notify(project, "Cannot find the project root directory.", NotificationType.WARNING)
            return
        }

        val settings = OpenInTerminalSettings.getInstance().state
        val shell = if (settings.usePowerShell) ShellKind.POWERSHELL else ShellKind.CMD

        val launch = AgentCommandBuilder.buildLaunch(
            template = agent.template,
            paths = files.map { Paths.get(it.path).toString() },
            includeSelection = settings.includeSelection,
            projectRoot = projectRoot,
        )

        try {
            TerminalLauncher.launch(launch, shell)
        } catch (ex: Exception) {
            notify(project, "Failed to open ${agent.name}: ${ex.message}", NotificationType.ERROR)
        }
    }
}

private class OpenSettingsAction : AnAction("Configure Agents...") {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun actionPerformed(e: AnActionEvent) {
        ShowSettingsUtil.getInstance().showSettingsDialog(e.project, OpenInTerminalConfigurable::class.java)
    }
}

private fun notify(project: com.intellij.openapi.project.Project?, message: String, type: NotificationType) {
    NotificationGroupManager.getInstance()
        .getNotificationGroup("OpenInTerminal")
        .createNotification(message, type)
        .notify(project)
}
