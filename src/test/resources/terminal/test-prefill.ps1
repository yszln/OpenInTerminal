param([Parameter(Mandatory = $true)][string]$ProjectRoot)
$ErrorActionPreference = 'Stop'
$directory = Join-Path $ProjectRoot ('build/native-tests/' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $directory | Out-Null
$executable = Join-Path $directory 'FakeAgent.exe'
Add-Type -OutputAssembly $executable -OutputType ConsoleApplication -TypeDefinition @'
using System;
using System.IO;
using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
public class FakeAgent {
    [DllImport("kernel32.dll")] static extern IntPtr GetStdHandle(int id);
    [DllImport("kernel32.dll")] static extern bool GetConsoleMode(IntPtr handle, out uint mode);
    [DllImport("kernel32.dll")] static extern bool SetConsoleMode(IntPtr handle, uint mode);
    public static void Main(string[] args) {
        uint mode;
        IntPtr input = GetStdHandle(-10);
        GetConsoleMode(input, out mode);
        SetConsoleMode(input, mode & ~7u);
        Thread.Sleep(500);
        if (args[0] == "bootstrap") {
            var bootstrap = Process.Start(new ProcessStartInfo("powershell.exe",
                "-NoProfile -ExecutionPolicy Bypass -File \"" + args[2] + "\" -InputFile \"" + args[3] + "\" -TimeoutMilliseconds 3500") {
                UseShellExecute = false
            });
            bootstrap.WaitForExit(10000);
        }
        Console.Write(args[0] == "trust" ? "Trust this workspace?\n> " : "Ask anything");
        DateTime deadline = DateTime.UtcNow.AddSeconds(6);
        var text = new StringBuilder();
        int tick = 0;
        while (DateTime.UtcNow < deadline) {
            if (Console.KeyAvailable) text.Append(Console.ReadKey(true).KeyChar);
            else Thread.Sleep(20);
            if (args[0] == "animated") {
                Console.SetCursorPosition(0, 1);
                Console.Write("Permissions (shift+tab) " + tick++);
                Console.SetCursorPosition(0, 0);
            }
        }
        File.WriteAllText(args[1], text.ToString(), Encoding.UTF8);
    }
}
'@
$helper = Join-Path $ProjectRoot 'src/main/resources/terminal/prefill.ps1'
$selection = '@"C:\my project\' + [char]0x4e2d + [char]0x6587 + '.kt" @C:\project\100%&test'
foreach ($scenario in @('ready', 'trust', 'animated', 'bootstrap')) {
    $inputFile = Join-Path $directory "$scenario-input.txt"
    $resultFile = Join-Path $directory "$scenario-result.txt"
    [System.IO.File]::WriteAllText($inputFile, $selection, [System.Text.Encoding]::UTF8)
    $agent = Start-Process -WindowStyle Hidden -FilePath $executable -ArgumentList @($scenario, "`"$resultFile`"", "`"$helper`"", "`"$inputFile`"") -PassThru
    try {
        if ($scenario -ne 'bootstrap') {
            & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $helper -InputFile $inputFile -ConsoleProcessId $agent.Id -TimeoutMilliseconds 3500
        }
        if (-not $agent.WaitForExit(15000)) { throw 'Fake agent timed out' }
        $actual = [System.IO.File]::ReadAllText($resultFile, [System.Text.Encoding]::UTF8)
        $expected = if ($scenario -eq 'trust') { '' } else { $selection }
        if ($actual -cne $expected) { throw "Unexpected input in $scenario. Expected [$expected], received [$actual]" }
        if ($scenario -ne 'trust' -and (Test-Path -LiteralPath "$inputFile.error.txt")) {
            throw [System.IO.File]::ReadAllText("$inputFile.error.txt")
        }
        Write-Output "Verified $scenario"
    } finally {
        if (-not $agent.HasExited) { Stop-Process -Id $agent.Id }
    }
}
