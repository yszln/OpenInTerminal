package com.yszln.openinterminal

import java.nio.file.Paths
import org.junit.Assert.*
import org.junit.Test

class AgentCommandBuilderTest {
    @Test
    fun selectionIsEnabledByDefault() {
        assertTrue(OpenInTerminalSettings.Settings().includeSelection)
        assertFalse(OpenInTerminalSettings.Settings().usePowerShell)
    }

    @Test
    fun everySelectionStartsAtProjectRoot() {
        for (selection in listOf("C:/project", "C:/project/src", "C:/project/src/Main.kt")) {
            for (enabled in listOf(false, true)) {
                val launch = AgentCommandBuilder.buildLaunch(
                    "kiro-cli chat {ref}", listOf(selection), enabled, "C:/project",
                )
                assertEquals(Paths.get("C:/project"), launch.workDir)
                assertEquals("kiro-cli chat", launch.commandLine)
                assertEquals(if (enabled && selection != "C:/project") "@$selection" else "", launch.input)
            }
        }
    }

    @Test
    fun projectRootIsExcludedFromBothPlaceholders() {
        val launch = AgentCommandBuilder.buildLaunch(
            "agent {ref} {path}", listOf("C:/project/", "C:/project/src/.."), true, "C:/project",
        )
        assertEquals("agent", launch.commandLine)
        assertEquals("", launch.input)
    }

    @Test
    fun mixedSelectionPrefillsOnlyFilesAndSubfolders() {
        val launch = AgentCommandBuilder.buildLaunch(
            "kiro-cli chat {ref}",
            listOf("C:/project", "C:/project/src", "C:/project/README.md"), true, "C:/project",
        )
        assertEquals("kiro-cli chat", launch.commandLine)
        assertEquals("@C:/project/src @C:/project/README.md", launch.input)
    }

    @Test
    fun spacesAndShellCharactersAreInputText() {
        val launch = AgentCommandBuilder.buildLaunch(
            "kiro-cli chat {ref}", listOf("C:/my proj/it's 100% & 中文.kt"), true, "C:/my proj",
        )
        assertEquals("kiro-cli chat", launch.commandLine)
        assertEquals("@\"C:/my proj/it's 100% & 中文.kt\"", launch.input)
    }

    @Test
    fun pathPlaceholderPrefillsPlainPaths() {
        val launch = AgentCommandBuilder.buildLaunch(
            "aider {path}", listOf("C:/project/a b.py"), true, "C:/project",
        )
        assertEquals("aider", launch.commandLine)
        assertEquals("\"C:/project/a b.py\"", launch.input)
    }

    @Test
    fun disabledSelectionRemovesAllPlaceholders() {
        val launch = AgentCommandBuilder.buildLaunch(
            "agent {ref} {path}", listOf("C:/project/src"), false, "C:/project",
        )
        assertEquals("agent", launch.commandLine)
        assertEquals("", launch.input)
    }

    @Test
    fun noPlaceholderMeansNoPrefill() {
        assertEquals("", AgentCommandBuilder.buildLaunch(
            "agent --interactive", listOf("C:/project/src"), true, "C:/project",
        ).input)
    }

    @Test
    fun parsesAgentsSkippingCommentsAndBlankLines() {
        assertEquals(
            listOf(AgentSpec("Kiro CLI", "kiro-cli chat {ref}"), AgentSpec("Gemini", "gemini -i {ref}")),
            AgentCommandBuilder.parseAgents("# comment\n\nKiro CLI = kiro-cli chat {ref}\nGemini = gemini -i {ref}\nbroken\n= no name"),
        )
    }

    @Test
    fun menuHidesDisabledBuiltinsAndAppendsCustomAgents() {
        assertEquals(
            listOf(AgentSpec("Codex", "codex {ref}"), AgentSpec("My Agent", "my-agent {ref}")),
            AgentCommandBuilder.menuAgents(
                AgentCommandBuilder.BUILTIN_AGENTS.map { it.name } - "Codex", "My Agent = my-agent {ref}",
            ),
        )
    }

    @Test
    fun defaultMenuShowsOnlyTheDefaultVisibleBuiltins() {
        val hidden = AgentCommandBuilder.BUILTIN_AGENTS.map { it.name }
            .filter { it !in AgentCommandBuilder.DEFAULT_VISIBLE_BUILTINS }
        assertEquals(AgentCommandBuilder.DEFAULT_VISIBLE_BUILTINS,
            AgentCommandBuilder.menuAgents(hidden, AgentCommandBuilder.CUSTOM_AGENTS_TEMPLATE).map { it.name }.toSet())
    }

    @Test
    fun scriptsStartHelperBeforeAgentAndContainNoSelection() {
        val launch = AgentCommandBuilder.buildLaunch(
            "kiro-cli chat {ref}", listOf("C:/project/src"), true, "C:/project",
        )
        for (shell in ShellKind.entries) {
            val script = AgentCommandBuilder.buildScript(launch.workDir.toString(), launch.commandLine, shell, "prefill-helper")
            assertTrue(script.indexOf("prefill-helper") < script.indexOf("kiro-cli chat"))
            assertFalse(script.contains("@C:/project/src"))
        }
    }

    @Test
    fun buildsCmdScriptWithDirectoryAndCommand() {
        assertEquals("@echo off\r\nchcp 65001 >nul\r\ncd /d \"C:\\src\"\r\nclaude\r\n",
            AgentCommandBuilder.buildScript("C:\\src", "claude", ShellKind.CMD))
    }

    @Test
    fun buildsPowerShellScriptWithoutCommandWhenEmpty() {
        assertEquals("Set-Location -LiteralPath 'C:\\src'\r\n",
            AgentCommandBuilder.buildScript("C:\\src", "", ShellKind.POWERSHELL))
    }

    @Test
    fun quotesShellPaths() {
        assertEquals("\"C:\\a%%b\"", AgentCommandBuilder.quote("C:\\a%b", ShellKind.CMD))
        assertEquals("'C:\\it''s here'", AgentCommandBuilder.quote("C:\\it's here", ShellKind.POWERSHELL))
    }
}
