param(
    [Parameter(Mandatory = $true)][string]$InputFile,
    [uint32]$ConsoleProcessId,
    [int]$TimeoutMilliseconds = 90000
)

$ErrorActionPreference = 'Stop'
$errorFile = "$InputFile.error.txt"
$deleteInput = $true
try {
    Add-Type -TypeDefinition @'
using System;
using System.ComponentModel;
using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;

public static class AgentInput {
    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)] struct ProcessEntry {
        public uint Size, Usage, ProcessId;
        public UIntPtr Heap;
        public uint ModuleId, Threads, ParentProcessId;
        public int Priority;
        public uint Flags;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 260)] public string Name;
    }
    [DllImport("kernel32.dll", SetLastError = true)] static extern IntPtr CreateToolhelp32Snapshot(uint flags, uint id);
    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)] static extern bool Process32First(IntPtr snapshot, ref ProcessEntry entry);
    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)] static extern bool Process32Next(IntPtr snapshot, ref ProcessEntry entry);

    public static uint ParentProcessId() {
        IntPtr snapshot = CreateToolhelp32Snapshot(2, 0);
        if (snapshot == new IntPtr(-1)) throw new Win32Exception();
        try {
            uint current = (uint)Process.GetCurrentProcess().Id;
            var entry = new ProcessEntry { Size = (uint)Marshal.SizeOf(typeof(ProcessEntry)) };
            if (Process32First(snapshot, ref entry)) {
                do { if (entry.ProcessId == current) return entry.ParentProcessId; }
                while (Process32Next(snapshot, ref entry));
            }
            throw new InvalidOperationException("Cannot find the launching shell process.");
        } finally { CloseHandle(snapshot); }
    }

    [StructLayout(LayoutKind.Sequential)] struct Coord { public short X, Y; }
    [StructLayout(LayoutKind.Sequential)] struct Rect { public short Left, Top, Right, Bottom; }
    [StructLayout(LayoutKind.Sequential)] struct BufferInfo {
        public Coord Size, Cursor;
        public short Attributes;
        public Rect Window;
        public Coord Maximum;
    }
    [StructLayout(LayoutKind.Explicit, CharSet = CharSet.Unicode, Size = 20)] struct InputRecord {
        [FieldOffset(0)] public ushort Type;
        [FieldOffset(4)] public int Down;
        [FieldOffset(8)] public ushort Repeat;
        [FieldOffset(10)] public ushort Key;
        [FieldOffset(12)] public ushort Scan;
        [FieldOffset(14)] public char Character;
        [FieldOffset(16)] public uint State;
    }
    [DllImport("kernel32.dll")] static extern bool FreeConsole();
    [DllImport("kernel32.dll", SetLastError = true)] static extern bool AttachConsole(uint id);
    [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    static extern IntPtr CreateFile(string name, uint access, uint share, IntPtr security, uint creation, uint flags, IntPtr template);
    [DllImport("kernel32.dll")] static extern bool CloseHandle(IntPtr handle);
    [DllImport("kernel32.dll")] static extern bool GetConsoleMode(IntPtr handle, out uint mode);
    [DllImport("kernel32.dll")] static extern bool GetConsoleScreenBufferInfo(IntPtr handle, out BufferInfo info);
    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)]
    static extern bool ReadConsoleOutputCharacter(IntPtr handle, StringBuilder text, uint length, Coord position, out uint read);
    [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    static extern bool WriteConsoleInput(IntPtr handle, InputRecord[] records, uint count, out uint written);
    [DllImport("kernel32.dll")] static extern bool GetNumberOfConsoleInputEvents(IntPtr handle, out uint count);

    public static void Prefill(uint processId, string text, int timeoutMs) {
        // A selection is a single editable line. Never inject a submit key, even for unusual filenames.
        if (text.IndexOfAny(new char[] { '\r', '\n', '\x1b', '\0' }) >= 0)
            throw new ArgumentException("The selection contains unsupported control characters.");
        FreeConsole();
        if (!AttachConsole(processId)) throw new Win32Exception();
        IntPtr input = CreateFile("CONIN$", 0xC0000000, 3, IntPtr.Zero, 3, 0, IntPtr.Zero);
        IntPtr output = CreateFile("CONOUT$", 0x80000000, 3, IntPtr.Zero, 3, 0, IntPtr.Zero);
        try {
            DateTime deadline = DateTime.UtcNow.AddMilliseconds(timeoutMs);
            string status = "Console not available";
            int stable = 0;
            while (DateTime.UtcNow < deadline) {
                uint mode, pending;
                BufferInfo info;
                bool hasMode = GetConsoleMode(input, out mode);
                bool hasScreen = GetConsoleScreenBufferInfo(output, out info);
                bool hasPending = GetNumberOfConsoleInputEvents(input, out pending);
                status = "mode=" + mode + ", screen=" + hasScreen + ", pending=" + pending;
                if (hasMode && (mode & 6) == 0 && hasScreen && hasPending && pending == 0) {
                    var screen = new StringBuilder();
                    uint read;
                    short start = (short)Math.Max(info.Window.Top, info.Cursor.Y - 8);
                    for (short row = start; row <= Math.Min(info.Window.Bottom, info.Cursor.Y + 3); row++) {
                        var line = new StringBuilder(info.Size.X + 1);
                        if (ReadConsoleOutputCharacter(output, line, (uint)info.Size.X, new Coord { X = 0, Y = row }, out read))
                            screen.AppendLine(line.ToString(0, (int)read).TrimEnd());
                    }
                    string current = screen.ToString();
                    // Wait for a recognizable empty composer. Trust/login/onboarding screens stay untouched.
                    bool blocked = Regex.IsMatch(current, @"(?i)trust (?:this|the) (?:workspace|folder|directory)|sign in to|log in to|select (?:a |your )?model|choose (?:an? )?engine|allow .{0,60}access|(?:permission|confirmation) required|(?:password|passphrase)\s*[:?]");
                    bool ready = Regex.IsMatch(current, @"(?im)^[ \t\u2502\u2503]*(?:[>\u276f\u203a][ \t]*)?(?:ask a question, or describe a task.*|ask anything(?:\.\.\.)?|type your message.*|send a message.*)[ \t\u2502\u2503]*$|^[ \t\u2502\u2503]*[>\u276f\u203a][ \t\u2502\u2503]*$");
                    status += ", ready=" + ready + ", blocked=" + blocked;
                    // Spinner/status updates outside the empty composer must not prevent prefilling.
                    stable = !blocked && ready ? stable + 1 : 0;
                    if (stable >= 5) {
                        // Key-down/up pairs only, with no Enter event and no clipboard or focus changes.
                        var records = new InputRecord[text.Length * 2];
                        for (int i = 0; i < text.Length; i++) {
                            records[i * 2] = new InputRecord { Type = 1, Down = 1, Repeat = 1, Character = text[i] };
                            records[i * 2 + 1] = new InputRecord { Type = 1, Repeat = 1, Character = text[i] };
                        }
                        uint written;
                        if (!WriteConsoleInput(input, records, (uint)records.Length, out written) || written != records.Length)
                            throw new Win32Exception();
                        return;
                    }
                } else { stable = 0; }
                Thread.Sleep(200);
            }
            throw new TimeoutException("The agent input was not ready. Selection was not sent. " + status);
        } finally {
            CloseHandle(input);
            CloseHandle(output);
            FreeConsole();
        }
    }
}
'@
    if ($ConsoleProcessId -eq 0) {
        # Run once in the launching shell to obtain its PID without WMI, then detach the worker.
        $consoleId = [AgentInput]::ParentProcessId()
        $arguments = '-NoProfile -ExecutionPolicy Bypass -File "' + $PSCommandPath +
            '" -InputFile "' + $InputFile + '" -ConsoleProcessId ' + $consoleId +
            ' -TimeoutMilliseconds ' + $TimeoutMilliseconds
        Start-Process -WindowStyle Hidden -FilePath powershell.exe -ArgumentList $arguments
        $deleteInput = $false
        return
    }
    $text = [System.IO.File]::ReadAllText($InputFile, [System.Text.Encoding]::UTF8)
    [AgentInput]::Prefill($ConsoleProcessId, $text, $TimeoutMilliseconds)
} catch {
    [System.IO.File]::WriteAllText($errorFile, $_.ToString(), [System.Text.Encoding]::UTF8)
} finally {
    if ($deleteInput) { Remove-Item -LiteralPath $InputFile -ErrorAction SilentlyContinue }
}
