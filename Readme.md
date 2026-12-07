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
- Basic settings (font size, line numbers, word wrap, theme, etc.)
- Binary-file warning + open-as-read-only path

### In progress
- Proper TextMate syntax highlighting (replace the broken custom keyword highlighter)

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
        └── TextMateHelper    (planned) — themes, grammar on-demand, language apply
```

- Editor widget: `io.github.rosemoe.sora.widget.CodeEditor`
- Syntax: Sora `language-textmate` + assets under `app/src/main/assets/textmate/`
- Themes: TextMate themes (`quietlight`, `darcula`, …) follow app light/dark; language choice is independent

## Source layout

```
app/src/main/java/com/ccko/edittxtplus/
├── MainActivity.java
├── editor/          EditorFragment, TabManager, dirty watcher, search bridge
├── files/           FileRepository, type detection, recent stores
├── model/           TabModel, OpenedFile
├── settings/        SettingsFragment, SettingsRepository
├── syntax/          (to be replaced — TextMate helper)
└── .reference/      Sora sample snippets (TextMate wiring reference)
```

Assets: fonts + TextMate grammars/themes under `app/src/main/assets/textmate/`.

## Design notes

- Language catalog is driven by `assets/textmate/languages.json` so new languages can be added with minimal code changes.
- Grammars load on demand by file extension (or explicit menu choice). Themes load once at init.
- Unknown / plain files temporarily use Markdown grammar; a dedicated plain style will replace this later.
- App UI theme and TextMate highlight theme are separate concerns that only coordinate for light/dark pairing.

## Docs

| File        | Role                                      |
|-------------|-------------------------------------------|
| `spec.md`   | This document — product & architecture    |
| `tasks.md`  | Phased checklists                         |
| `logs.md`   | Dated delivery log per phase              |
| `Agent.md`  | Notes for the coding agent                |
