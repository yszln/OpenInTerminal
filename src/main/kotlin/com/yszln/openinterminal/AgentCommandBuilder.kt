package com.yszln.openinterminal

import java.nio.file.Path
import java.nio.file.Paths

enum class ShellKind { CMD, POWERSHELL }

/** One agent entry from settings: a menu label and a command template. */
data class AgentSpec(val name: String, val template: String)

/** The working directory, shell command and editable input for one agent session. */
data class AgentLaunch(val workDir: Path, val commandLine: String, val input: String)

/**
 * Pure text logic: parses the agent list, fills placeholders, quotes values for the chosen shell
 * and builds the launch script. It has no IDE dependencies, so it can be unit tested directly.
 */
object AgentCommandBuilder {

    /** Placeholder used to prefill `@path` references in the agent input. */
    const val REF_PLACEHOLDER = "{ref}"

    /** Placeholder used to prefill plain paths in the agent input. */
    const val PATH_PLACEHOLDER = "{path}"

    /**
     * Built-in agents. Placeholders populate the editable input after startup.
     */
    val BUILTIN_AGENTS: List<AgentSpec> = listOf(
        AgentSpec("Kiro CLI", "kiro-cli chat {ref}"),
        AgentSpec("Claude Code", "claude {ref}"),
        AgentSpec("Codex", "codex {ref}"),
        AgentSpec("Gemini CLI", "gemini {ref}"),
        AgentSpec("OpenCode", "opencode {ref}"),
        AgentSpec("OpenClaw", "openclaw {ref}"),
        AgentSpec("Hermes Agent", "hermes {ref}"),
        AgentSpec("Pi", "pi {ref}"),
        AgentSpec("Kimi Code", "kimi {ref}"),
        AgentSpec("GitHub Copilot CLI", "copilot {ref}"),
        AgentSpec("CodeBuddy", "codebuddy {ref}"),
        AgentSpec("Grok Build", "grok {ref}"),
        AgentSpec("Qwen Code", "qwen {ref}"),
        AgentSpec("Cursor Agent", "cursor-agent {ref}"),
        AgentSpec("Droid", "droid {ref}"),
        AgentSpec("Aider", "aider {path}"),
    )

    /** Built-in agents shown in the menu by default. The rest are hidden until the user enables them. */
    val DEFAULT_VISIBLE_BUILTINS: Set<String> = setOf("Kiro CLI", "Claude Code", "Codex", "Gemini CLI")

    /** Template for user-defined agents. Lines starting with # are ignored. */
    const val CUSTOM_AGENTS_TEMPLATE: String =
        "# One agent per line: Name = command\n" +
            "# {ref} prefills @path references, {path} prefills plain paths. Neither is sent automatically.\n"

    /** Menu entries: enabled built-in agents, then custom agents. */
    fun menuAgents(hiddenBuiltins: Collection<String>, customText: String): List<AgentSpec> =
        BUILTIN_AGENTS.filter { it.name !in hiddenBuiltins } + parseAgents(customText)

    fun parseAgents(text: String): List<AgentSpec> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .mapNotNull { line ->
            val eq = line.indexOf('=')
            if (eq <= 0) return@mapNotNull null
            val name = line.substring(0, eq).trim()
            val template = line.substring(eq + 1).trim()
            if (name.isEmpty() || template.isEmpty()) null else AgentSpec(name, template)
        }
        .toList()

    /** Starts at the project root. Selections are editable input and never command arguments. */
    fun buildLaunch(
        template: String,
        paths: List<String>,
        includeSelection: Boolean,
        projectRoot: String,
    ): AgentLaunch {
        val root = Paths.get(projectRoot).normalize()
        val selection = if (includeSelection) {
            paths.filter { Paths.get(it).normalize() != root }
        } else {
            emptyList()
        }
        val refs = selection.joinToString(" ") { "@${quoteInputPath(it)}" }
        val plain = selection.joinToString(" ", transform = ::quoteInputPath)
        val input = Regex("\\{ref}|\\{path}").findAll(template).map {
            if (it.value == REF_PLACEHOLDER) refs else plain
        }.filter { it.isNotEmpty() }.joinToString(" ")
        val commandLine = template
            .replace(REF_PLACEHOLDER, "")
            .replace(PATH_PLACEHOLDER, "")
            .replace(Regex(" {2,}"), " ")
            .trim()
        return AgentLaunch(root, commandLine, input)
    }

    private fun quoteInputPath(path: String): String =
        if (path.any { it.isWhitespace() }) "\"$path\"" else path

    /** Full script text: enter the directory, then run the agent command. */
    fun buildScript(
        workDir: String,
        commandLine: String,
        shell: ShellKind,
        prefillCommand: String? = null,
    ): String {
        val lines = when (shell) {
            ShellKind.CMD -> listOf(
                "@echo off",
                "chcp 65001 >nul",
                "cd /d ${quote(workDir, shell)}",
            )
            ShellKind.POWERSHELL -> listOf("Set-Location -LiteralPath ${quote(workDir, shell)}")
        } + listOfNotNull(prefillCommand, commandLine.takeIf { it.isNotEmpty() })
        return lines.joinToString(separator = "") { "$it\r\n" }
    }

    /**
     * Quotes one value so the shell passes it as a single argument.
     * cmd: double quotes, with `%` doubled so batch expansion leaves it alone.
     * PowerShell: single quotes, with every character PowerShell treats as a single quote doubled.
     */
    fun quote(value: String, shell: ShellKind): String = when (shell) {
        ShellKind.CMD -> "\"" + value.replace("%", "%%") + "\""
        ShellKind.POWERSHELL -> "'" + value.replace(PS_SINGLE_QUOTES) { it.value + it.value } + "'"
    }

    private val PS_SINGLE_QUOTES = Regex("['\u2018\u2019\u201A\u201B]")
}
