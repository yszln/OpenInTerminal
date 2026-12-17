package com.yszln.openinterminal

enum class ShellKind { CMD, POWERSHELL }

/** One agent entry from settings: a menu label and a command template. */
data class AgentSpec(val name: String, val template: String)

/**
 * Pure text logic: parses the agent list, fills placeholders, quotes values for the chosen shell
 * and builds the launch script. It has no IDE dependencies, so it can be unit tested directly.
 */
object AgentCommandBuilder {

    /** Placeholder replaced by `@path` references. */
    const val REF_PLACEHOLDER = "{ref}"

    /** Placeholder replaced by plain quoted paths, for agents that take paths as arguments (e.g. aider). */
    const val PATH_PLACEHOLDER = "{path}"

    /**
     * Built-in agents. Names follow cc-switch's supported tool list. Commands are the usual
     * binary names; check the initial-prompt syntax of each version and edit it in settings if needed.
     */
    val BUILTIN_AGENTS: List<AgentSpec> = listOf(
        AgentSpec("Kiro CLI", "kiro-cli chat {ref}"),
        AgentSpec("Claude Code", "claude {ref}"),
        AgentSpec("Codex", "codex {ref}"),
        AgentSpec("Gemini CLI", "gemini -i {ref}"),
        AgentSpec("OpenCode", "opencode {ref}"),
        AgentSpec("OpenClaw", "openclaw {ref}"),
        AgentSpec("Hermes Agent", "hermes {ref}"),
        AgentSpec("Pi", "pi {ref}"),
        AgentSpec("Kimi Code", "kimi {ref}"),
        AgentSpec("GitHub Copilot CLI", "copilot -i {ref}"),
        AgentSpec("CodeBuddy", "codebuddy {ref}"),
        AgentSpec("Grok Build", "grok {ref}"),
        AgentSpec("Qwen Code", "qwen -i {ref}"),
        AgentSpec("Cursor Agent", "cursor-agent {ref}"),
        AgentSpec("Droid", "droid {ref}"),
        AgentSpec("Aider", "aider {path}"),
    )

    /** Built-in agents shown in the menu by default. The rest are hidden until the user enables them. */
    val DEFAULT_VISIBLE_BUILTINS: Set<String> = setOf("Kiro CLI", "Claude Code", "Codex", "Gemini CLI")

    /** Template for user-defined agents. Lines starting with # are ignored. */
    const val CUSTOM_AGENTS_TEMPLATE: String =
        "# One agent per line: Name = command\n" +
            "# {ref} is replaced by @path references, {path} by plain quoted paths.\n"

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

    /**
     * Fills the template. When [includeSelection] is false both placeholders become empty, so the
     * agent starts with no content.
     */
    fun buildCommandLine(
        template: String,
        paths: List<String>,
        includeSelection: Boolean,
        shell: ShellKind,
    ): String {
        val refs = if (includeSelection) paths.joinToString(" ") { quote("@$it", shell) } else ""
        val plain = if (includeSelection) paths.joinToString(" ") { quote(it, shell) } else ""
        return template
            .replace(REF_PLACEHOLDER, refs)
            .replace(PATH_PLACEHOLDER, plain)
            .replace(Regex(" {2,}"), " ")
            .trim()
    }

    /** Full script text: enter the directory, then run the agent command. */
    fun buildScript(workDir: String, commandLine: String, shell: ShellKind): String {
        val lines = when (shell) {
            ShellKind.CMD -> listOf(
                "@echo off",
                "chcp 65001 >nul",
                "cd /d ${quote(workDir, shell)}",
            )
            ShellKind.POWERSHELL -> listOf("Set-Location -LiteralPath ${quote(workDir, shell)}")
        } + listOfNotNull(commandLine.takeIf { it.isNotEmpty() })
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
