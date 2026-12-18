package com.yszln.openinterminal

import java.nio.file.Path
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class TerminalPrefillTest {
    @Test
    fun nativePrefillWritesTextWithoutEnterAndSkipsTrustPrompt() {
        assumeTrue(TerminalLauncher.isSupported())
        val root = Path.of(System.getProperty("user.dir"))
        val process = ProcessBuilder(
            "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File",
            root.resolve("src/test/resources/terminal/test-prefill.ps1").toString(),
            "-ProjectRoot", root.toString(),
        ).redirectErrorStream(true).start()
        assertTrue("Native prefill test timed out", process.waitFor(75, TimeUnit.SECONDS))
        val output = process.inputStream.bufferedReader().readText()
        assertEquals(output, 0, process.exitValue())
    }
}
