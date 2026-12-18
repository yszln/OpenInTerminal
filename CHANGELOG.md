<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# OpenInTerminal Changelog

## [1.0.1] - 2026-12-18

### Added

- GitHub Actions workflow that builds the plugin on Windows with JDK 25 on pushes, pull requests and manual runs, and uploads the plugin ZIP as an artifact. The workflow skips tests.
- Explicit support for dynamic plugin installation and unloading without restarting the IDE.

### Changed

- Agents always start at the project root, regardless of the selected file or folder.
- Selected files and subfolders prefill the agent input instead of being passed as startup arguments. Press Enter to send.
- Selection prefilling is enabled by default. The project root is always excluded.
- Prefer Windows Terminal when available, with a standalone console window as fallback.

### Fixed

- Selecting the project root no longer adds an `@path` reference or triggers an initial request through a selection argument.

## [1.0.0] - 2026-12-17

### Added

- Right-click menu "Open Agent in Terminal" in the Project view, editor and editor tabs.
- Opens a new cmd.exe or Windows PowerShell window in the selected folder and starts a configured agent.
- Option to pass selected files and folders to the agent as `@path` references.
- Settings page under Tools: shell choice, reference option and an editable agent list.
- Compatible with IntelliJ Platform 2025.2 and later, including Android Studio.

