# EDITtxt+

Lightweight Android text editor built on [Sora Editor](https://github.com/Rosemoe/sora-editor).

**Package:** `com.ccko.edittxtplus`  
**Min SDK:** 30 · **Target SDK:** 34 · **Compile SDK:** 36 · **Java 17**

## Purpose

Open and edit almost any file as text — including files that are not originally text — with usable syntax highlighting, tabs, find/replace, and a minimal UI.

Core idea: a fast, no-nonsense editor that stays out of the way.

## Features (current / planned)

### Working
- Multi-tab editing with dirty indicators
- Open via system file picker, VIEW/EDIT intents, and SHARE
- Save / Save As (SAF)
- Session restore (optional)
- Recent files & recent searches (drawer)
- Find / replace (match case, whole word)
- Read-only lock per tab
- Undo / redo
- Settings for editor appearance/behavior, application theme, editor color scheme, default encoding, and recent-file limit
- Settings persist as controls change, with a final save in `onPause()`
- New tabs receive a private recovery file; dirty buffers are snapshotted for session restore when the editor pauses
- Clear history removes both recent files and recent searches
- Binary-file warning + open-as-read-only path

### In progress
- TextMate helper and catalogs are wired into editor creation, tab switching, language selection, app-theme updates, and the Settings color-scheme selector; end-to-end runtime testing remains
- Settings layout and immediate persistence/application paths have been polished; device verification remains pending

### Planned / later
- More languages (easy to add via assets + `languages.json`)
- Custom plain-text style (currently falls back to Markdown)
- Optional AI-assisted editing (previously prototyped, currently deactivated)
- Polish, performance, and remaining glitches

## Architecture (high level)

```
MainActivity
  └── EditorFragment          (tabs + CodeEditor instances)
        ├── TabManager        (session persistence)
        ├── FileRepository    (load/save via ContentResolver)
        ├── SettingsRepository
        └── TextMateHelper    — catalogs, themes, on-demand grammar loading, language apply
```

- Editor widget: `io.github.rosemoe.sora.widget.CodeEditor`
- Syntax: Sora `language-textmate` + assets under `app/src/main/assets/textmate/`
- Themes: TextMate themes (`quietlight`, `darcula`, …) follow app light/dark in `Auto` mode; users can select a named editor color scheme independently of syntax language and app theme
- Files: new tabs receive a private file under the app's `unsaved_buffers/` directory; dirty buffers are written there on pause and restored from that snapshot when needed
- Encoding: BOMs take precedence; the configured default encoding is used for files without a recognized BOM, and saves use the tab's resolved charset. Binary detection is charset-aware so UTF-16 text is not flagged only because its encoded bytes contain NULs.

## Source layout

```
app/src/main/java/com/ccko/edittxtplus/
├── MainActivity.java
├── editor/          EditorFragment, TabManager, dirty watcher, search bridge
├── files/           FileRepository, type detection, recent stores
├── model/           TabModel, OpenedFile
├── settings/        SettingsFragment, SettingsRepository
├── syntax/          TextMateHelper
└── .reference/      Sora sample snippets (TextMate wiring reference)
```

Assets: fonts + TextMate grammars/themes under `app/src/main/assets/textmate/`.

## Design notes

- Language metadata is driven by `assets/textmate/languages.json` (stable id, display name, grammar/configuration paths, extensions, optional exact filenames, and embedded-language metadata).
- The highlight popup is generated from the language catalog. Grammars are created individually on demand; the full grammar catalog is not registered at startup.
- Embedded-language metadata is currently catalogued but not passed into Sora because the resolved `GrammarDefinition` API does not expose `withEmbeddedLanguages(Map<String, String>)`.
- Unknown / plain files temporarily use Markdown grammar; a dedicated plain style will replace this later.
- Editor color schemes are catalogued separately in `assets/textmate/schemes.json`; schemes load once at helper initialization.
- Application theme, syntax language, and editor color scheme are independent. The application theme selects the default light/dark pair in automatic scheme mode, or an explicitly declared variant of a manually selected scheme when available. Selecting `auto` restores the default pair.
- Settings persist supported values immediately; `onPause()` is also used as a final persistence safeguard. Values such as the default encoding, session restore, and read-only default affect subsequent file/session operations, while editor display options and the color scheme refresh open editors.
- The Settings screen omits legacy `insertSpacesForTab`, pinch-zoom persistence, and symbol-bar toggles until those options have actual runtime behavior; their existing preference keys remain for compatibility.
- The find/replace bar uses `colorSurface`; both day and night app themes now inherit from `Theme.Material3.DayNight.NoActionBar`. The original crash trace did not include the innermost exception, so this is a source-backed compatibility fix, not a device-confirmed root-cause reproduction.

## Docs

| File        | Role                                      |
|-------------|-------------------------------------------|
| `spec.md`   | This document — product & architecture    |
| `tasks.md`  | Phased checklists                         |
| `logs.md`   | Dated delivery log per phase              |
| `Agent.md`  | Notes for the coding agent                |
