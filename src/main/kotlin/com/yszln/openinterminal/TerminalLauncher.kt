package com.yszln.openinterminal

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import kotlin.io.path.createDirectories

/**
 * Opens Windows Terminal when available, with a standalone console as fallback.
 *
 * The command goes into a temporary script, so the command line never has to survive
 * two levels of quoting (ProcessBuilder argv, then cmd's own parser). The window is created
 * with `wt` or `start`, which gives the shell its own console.
 */
object TerminalLauncher {

    fun isSupported(): Boolean = System.getProperty("os.name").orEmpty().startsWith("Windows")

    fun launch(launch: AgentLaunch, shell: ShellKind) {
        val workDir = launch.workDir
        val extension = if (shell == ShellKind.CMD) ".cmd" else ".ps1"
        val scriptDir = Path.of(System.getProperty("java.io.tmpdir"), "OpenInTerminal").createDirectories()
        val script = Files.createTempFile(scriptDir, "session-", extension)

        val prefillCommand = launch.input.takeIf { it.isNotEmpty() }?.let { input ->
            val helper = Files.createTempFile(scriptDir, "prefill-", ".ps1")
            val resource = checkNotNull(javaClass.getResourceAsStream("/terminal/prefill.ps1"))
            resource.use { Files.write(helper, it.readBytes()) }
            val inputFile = Files.createTempFile(scriptDir, "selection-", ".txt")
            Files.writeString(inputFile, input, StandardCharsets.UTF_8)
            "powershell.exe -NoProfile -ExecutionPolicy Bypass -File " +
                "${AgentCommandBuilder.quote(helper.toString(), shell)} " +
                "-InputFile ${AgentCommandBuilder.quote(inputFile.toString(), shell)}"
        }
        val content = AgentCommandBuilder.buildScript(
            workDir.toString(), launch.commandLine, shell, prefillCommand,
        )
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        // Windows PowerShell 5.1 reads a script without a BOM as the ANSI code page,
        // which breaks non-ASCII paths. A UTF-8 BOM avoids that.
        Files.write(
            script,
            if (shell == ShellKind.POWERSHELL) byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + bytes else bytes,
        )

        val shellCommand = when (shell) {
            ShellKind.CMD -> listOf("cmd.exe", "/k", script.toString())
            ShellKind.POWERSHELL -> listOf(
                "powershell.exe", "-NoExit", "-ExecutionPolicy", "Bypass", "-File", script.toString(),
            )
        }
        val terminal = findWindowsTerminal()
        if (terminal != null) {
            try {
                val process = ProcessBuilder(
                    terminal.toString(), "-w", "new", "new-tab", "-d", workDir.toString(),
                    "--", *shellCommand.toTypedArray(),
                ).directory(workDir.toFile()).start()
                if (!process.waitFor(2, java.util.concurrent.TimeUnit.SECONDS) || process.exitValue() == 0) return
            } catch (_: java.io.IOException) {
                // A disabled app execution alias can exist without a usable Terminal installation.
            }
        }
        ProcessBuilder(listOf("cmd.exe", "/c", "start", "") + shellCommand)
            .directory(workDir.toFile()).start()
    }

    internal fun findWindowsTerminal(): Path? {
        val candidates = System.getenv("PATH").orEmpty().split(java.io.File.pathSeparator)
            .filter { it.isNotBlank() }.map { Path.of(it.trim('"'), "wt.exe") } +
            listOfNotNull(System.getenv("LOCALAPPDATA")?.let { Path.of(it, "Microsoft", "WindowsApps", "wt.exe") })
        // Store app execution aliases are reparse points that Java cannot follow as regular files.
        return candidates.firstOrNull { Files.exists(it, NOFOLLOW_LINKS) && !Files.isDirectory(it, NOFOLLOW_LINKS) }
    }
}
