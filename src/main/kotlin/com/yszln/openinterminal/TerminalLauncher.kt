package com.yszln.openinterminal

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories

/**
 * Opens a new console window with the chosen shell and runs the agent command in it.
 *
 * The command goes into a temporary script, so the command line never has to survive
 * two levels of quoting (ProcessBuilder argv, then cmd's own parser). The window is created
 * with `start`, which gives the shell its own console.
 */
object TerminalLauncher {

    fun isSupported(): Boolean = System.getProperty("os.name").orEmpty().startsWith("Windows")

    fun launch(workDir: Path, agentCommand: String, shell: ShellKind) {
        val extension = if (shell == ShellKind.CMD) ".cmd" else ".ps1"
        val scriptDir = Path.of(System.getProperty("java.io.tmpdir"), "OpenInTerminal").createDirectories()
        val script = Files.createTempFile(scriptDir, "session-", extension)

        val content = AgentCommandBuilder.buildScript(workDir.toString(), agentCommand, shell)
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        // Windows PowerShell 5.1 reads a script without a BOM as the ANSI code page,
        // which breaks non-ASCII paths. A UTF-8 BOM avoids that.
        Files.write(
            script,
            if (shell == ShellKind.POWERSHELL) byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + bytes else bytes,
        )

        val command = when (shell) {
            ShellKind.CMD -> listOf("cmd.exe", "/c", "start", "", "cmd.exe", "/k", script.toString())
            ShellKind.POWERSHELL -> listOf(
                "cmd.exe", "/c", "start", "",
                "powershell.exe", "-NoExit", "-ExecutionPolicy", "Bypass", "-File", script.toString(),
            )
        }
        ProcessBuilder(command).directory(workDir.toFile()).start()
    }
}
