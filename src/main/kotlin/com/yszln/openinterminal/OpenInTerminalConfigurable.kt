package com.yszln.openinterminal

import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.dsl.builder.*

class OpenInTerminalConfigurable : BoundConfigurable("OpenInTerminal") {

    override fun createPanel(): DialogPanel {
        val settings = OpenInTerminalSettings.getInstance().state
        return panel {
            group("Terminal") {
                row {
                    checkBox("Use Windows PowerShell instead of cmd.exe")
                        .bindSelected({ settings.usePowerShell }, { settings.usePowerShell = it })
                }
                row {
                    checkBox("Pass selected files and folders to the agent as @path")
                        .bindSelected({ settings.includeSelection }, { settings.includeSelection = it })
                }
            }
            group("Built-in Agents") {
                row {
                    comment("Checked agents appear in the right-click menu. Uncheck the ones you do not use.")
                }
                AgentCommandBuilder.BUILTIN_AGENTS.forEach { agent ->
                    row {
                        checkBox(agent.name)
                            .bindSelected(
                                { agent.name !in settings.hiddenBuiltinAgents },
                                { shown: Boolean ->
                                    if (shown) {
                                        settings.hiddenBuiltinAgents.remove(agent.name)
                                    } else if (agent.name !in settings.hiddenBuiltinAgents) {
                                        settings.hiddenBuiltinAgents.add(agent.name)
                                    }
                                },
                            )
                        comment(agent.template)
                    }
                }
            }
            group("Custom Agents") {
                row {
                    comment(
                        "One agent per line: <code>Name = command</code>. " +
                            "<code>{ref}</code> becomes @path references, <code>{path}</code> becomes quoted paths. " +
                            "Lines starting with # are ignored.",
                    )
                }
                row {
                    cell(JBTextArea(8, 60))
                        .align(AlignX.FILL)
                        .bindText({ settings.customAgents }, { settings.customAgents = it })
                }
            }
        }
    }
}
