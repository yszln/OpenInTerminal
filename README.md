# OpenInTerminal

An IntelliJ Platform plugin that opens a terminal AI agent (Kiro CLI, Claude Code, Codex, Gemini CLI, and others)
in any folder of your project, from the right-click menu.

Works with IntelliJ IDEA and Android Studio (IntelliJ Platform 2025.2 and later, build 252+).

<img src="image\menu.png" width="400"/>
<br/>
<img src="image\cmd.png" width="500"/>
## Usage

1. Right-click a file or folder in the Project view, or right-click in the editor.
2. Choose **Open Agent in Terminal**, then the agent you want, for example **Kiro CLI**.
3. A new console window opens in that folder and starts the agent.

If you selected a file, the window opens in the folder that holds it. If you selected a folder, it opens in that folder.

When **Pass selected files and folders to the agent as @path** is on, the selected paths are added to the
start command as `@path` references. Turn it off and the agent starts with no content.

## Settings

**Settings | Tools | OpenInTerminal**

- **Use Windows PowerShell instead of cmd.exe**: choose the shell. Off means cmd.exe.
- **Pass selected files and folders to the agent as @path**: on or off.
- **Built-in Agents**: check the agents to show in the right-click menu. The default shows Kiro CLI, Claude Code, Codex and Gemini CLI.
- **Custom Agents**: one agent per line, in the form `Name = command template`.

```
Kiro CLI = kiro-cli chat {ref}
Claude Code = claude {ref}
Gemini CLI = gemini -i {ref}
Aider = aider {path}
```

Placeholders:

| Placeholder | Replaced with                                            |
|-------------|----------------------------------------------------------|
| `{ref}`     | `@path` references, one per selected item, quoted for the shell |
| `{path}`    | Plain quoted paths, for agents that take paths as arguments (e.g. `aider`) |

Both placeholders are removed when the selection option is off. To add another agent, add a line and make sure its
command is on your PATH.

## Limitations

- Windows only. Other operating systems show a warning.
- The default command lines are best-effort. Check the syntax your agent version uses for an initial prompt, and edit
  the line in settings if needed.
- Agents that do not accept `@path` in an initial argument need a `{path}` line or a custom command.
- Launch scripts are written to `%TEMP%\OpenInTerminal`. Old files are not removed automatically.

## Development

```
.\gradlew.bat runIde     # start a sandbox IDE with the plugin
.\gradlew.bat test       # unit tests
.\gradlew.bat buildPlugin
```

See the [IntelliJ Platform Plugin SDK docs][docs] for more on the build.

[docs]: https://plugins.jetbrains.com/docs/intellij/welcome.html
