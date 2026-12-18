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
                    comment("Opens Windows Terminal when available, with a console window as fallback. Always starts at the project root.")
                }
                row {
                    checkBox("Use Windows PowerShell instead of cmd.exe")
                        .bindSelected({ settings.usePowerShell }, { settings.usePowerShell = it })
                }
                row {
                    checkBox("Prefill selected files and folders as @path")
                        .bindSelected({ settings.includeSelection }, { settings.includeSelection = it })
                        .comment("On by default. Excludes the project root. Press Enter in the agent to send.")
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
                            "<code>{ref}</code> prefills @path references, <code>{path}</code> prefills plain paths. " +
                            "Selections are never passed as startup arguments. " +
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
