package com.yszln.openinterminal

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

@Service(Service.Level.APP)
@State(name = "OpenInTerminalSettings", storages = [Storage("OpenInTerminal.xml")])
class OpenInTerminalSettings : PersistentStateComponent<OpenInTerminalSettings.Settings> {

    class Settings {
        /** false opens cmd.exe, true opens Windows PowerShell. */
        var usePowerShell: Boolean = false

        /** When true, selected files and folders are passed to the agent as @path references. */
        var includeSelection: Boolean = true

        /** Built-in agents the user has hidden from the menu. */
        var hiddenBuiltinAgents: MutableList<String> = AgentCommandBuilder.BUILTIN_AGENTS
            .map { it.name }
            .filter { it !in AgentCommandBuilder.DEFAULT_VISIBLE_BUILTINS }
            .toMutableList()

        /** User-defined agents, one per line in the form `Name = command template`. */
        var customAgents: String = AgentCommandBuilder.CUSTOM_AGENTS_TEMPLATE
    }

    private var settings = Settings()

    override fun getState(): Settings = settings

    override fun loadState(state: Settings) {
        settings = state
    }

    companion object {
        fun getInstance(): OpenInTerminalSettings =
            ApplicationManager.getApplication().getService(OpenInTerminalSettings::class.java)
    }
}
