package com.yszln.openinterminal

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentCommandBuilderTest {

    @Test
    fun parsesAgentsSkippingCommentsAndBlankLines() {
        val text = """
            # comment
            
            Kiro CLI = kiro-cli chat {ref}
            Gemini = gemini --model=x -i {ref}
            broken line without equals
            = no name
        """.trimIndent()

        val agents = AgentCommandBuilder.parseAgents(text)

        assertEquals(
            listOf(
                AgentSpec("Kiro CLI", "kiro-cli chat {ref}"),
                AgentSpec("Gemini", "gemini --model=x -i {ref}"),
            ),
            agents,
        )
    }

    @Test
    fun cmdQuotesReferenceAndEscapesPercent() {
        val line = AgentCommandBuilder.buildCommandLine(
            template = "kiro-cli chat {ref}",
            paths = listOf("C:\\my proj\\a%b.kt"),
            includeSelection = true,
            shell = ShellKind.CMD,
        )

        assertEquals("kiro-cli chat \"@C:\\my proj\\a%%b.kt\"", line)
    }

    @Test
    fun powerShellQuotesReferenceAndDoublesApostrophes() {
        val line = AgentCommandBuilder.buildCommandLine(
            template = "claude {ref}",
            paths = listOf("C:\\it's here\\x.md", "C:\\y.md"),
            includeSelection = true,
            shell = ShellKind.POWERSHELL,
        )

        assertEquals("claude '@C:\\it''s here\\x.md' '@C:\\y.md'", line)
    }

    @Test
    fun pathPlaceholderUsesPlainQuotedPaths() {
        val line = AgentCommandBuilder.buildCommandLine(
            template = "aider {path}",
            paths = listOf("C:\\a b.py"),
            includeSelection = true,
            shell = ShellKind.CMD,
        )

        assertEquals("aider \"C:\\a b.py\"", line)
    }

    @Test
    fun disabledSelectionRemovesAllPlaceholders() {
        val cmd = AgentCommandBuilder.buildCommandLine(
            template = "kiro-cli chat {ref}",
            paths = listOf("C:\\a.kt"),
            includeSelection = false,
            shell = ShellKind.CMD,
        )
        val aider = AgentCommandBuilder.buildCommandLine(
            template = "aider {path}",
            paths = listOf("C:\\a.kt"),
            includeSelection = false,
            shell = ShellKind.CMD,
        )

        assertEquals("kiro-cli chat", cmd)
        assertEquals("aider", aider)
    }

    @Test
    fun menuHidesDisabledBuiltinsAndAppendsCustomAgents() {
        val menu = AgentCommandBuilder.menuAgents(
            hiddenBuiltins = AgentCommandBuilder.BUILTIN_AGENTS.map { it.name } - "Codex",
            customText = "My Agent = my-agent {ref}",
        )

        assertEquals(
            listOf(AgentSpec("Codex", "codex {ref}"), AgentSpec("My Agent", "my-agent {ref}")),
            menu,
        )
    }

    @Test
    fun defaultMenuShowsOnlyTheDefaultVisibleBuiltins() {
        val hidden = AgentCommandBuilder.BUILTIN_AGENTS.map { it.name }
            .filter { it !in AgentCommandBuilder.DEFAULT_VISIBLE_BUILTINS }

        val names = AgentCommandBuilder.menuAgents(hidden, AgentCommandBuilder.CUSTOM_AGENTS_TEMPLATE)
            .map { it.name }

        assertEquals(AgentCommandBuilder.DEFAULT_VISIBLE_BUILTINS, names.toSet())
        assertEquals(4, names.size)
    }

    @Test
    fun buildsCmdScriptWithDirectoryAndCommand() {
        val script = AgentCommandBuilder.buildScript("C:\\src", "claude", ShellKind.CMD)

        assertEquals("@echo off\r\nchcp 65001 >nul\r\ncd /d \"C:\\src\"\r\nclaude\r\n", script)
    }

    @Test
    fun buildsPowerShellScriptWithoutCommandWhenEmpty() {
        val script = AgentCommandBuilder.buildScript("C:\\src", "", ShellKind.POWERSHELL)

        assertEquals("Set-Location -LiteralPath 'C:\\src'\r\n", script)
    }
}
