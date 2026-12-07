# Agent notes (EDITtxt+)

## Working copy
- Source of truth for this session: `/home/workdir/artifacts/EDITtxtplus/` (from `EDITtxtplus-Original.zip`).
- Do **not** use the CodeAssist connector for bulk reads; it is expensive. Prefer local files.

## Current goal
Replace the broken custom keyword highlighter (`syntax/KeywordEditorLanguage` etc.) with proper Sora TextMate integration.

## Agreed rules
1. Catalog driven by `assets/textmate/languages.json` — easy to add languages later.
2. Unknown / plain → Markdown grammar for now (swap later to a custom plain style).
3. Language menu (Auto + languages) is independent of app UI theme.
4. App light/dark selects TextMate theme (`quietlight` / `darcula`) when available.
5. Init: static helper, first use. No Application subclass required.
6. Load strategy: themes once; **only the needed grammar** on open/Auto or when user picks a language. No bulk load of every grammar at startup. Optional background preload *after* first language is fine later.
7. Keep existing highlight menu structure; repoint to real catalog.

## Important touch points
- `editor/EditorFragment.java` — `createEditorView`, `applyHighlight`, `applyStoredHighlight`, `showHighlightMenu`, `applySettingsToAllEditors`
- `model/TabModel.java` — `highlightLanguage` field (`null` = Auto)
- `res/menu/menu_highlight.xml`
- `settings/SettingsRepository` + theme apply path
- Assets: `assets/textmate/languages.json` + per-language folders + theme JSONs
- Reference: `.reference/MainActivity.kt.txt` (setupTextmate, ensureTextmateTheme, TextMateLanguage.create)

## Sora TextMate (0.24.x) reminders
- Register `AssetsFileResolver` on `FileProviderRegistry` before loading themes/grammars.
- Prefer `TextMateColorScheme.create(ThemeRegistry.getInstance())` before setting a TextMate language.
- `TextMateLanguage.create(scopeName, true)` after the grammar is registered.
- Sample loads all grammars via `GrammarRegistry.getInstance().loadGrammars("textmate/languages.json")`. Prefer on-demand single registration if the API allows; otherwise load the JSON once but only *apply* the needed language.

## Package / deps (module.toml)
- `io.github.rosemoe:editor:0.24.7`
- `io.github.rosemoe:language-textmate:0.24.7`
- Related: language-java, language-monarch, language-treesitter, editor-lsp, oniguruma-native

## Docs maintenance
After each finished phase/stage:
1. Check off items in `tasks.md`
2. Append a dated section to `logs.md` with **Delivered** + **Key files touched** (paths relative to `app/src/main/` when possible)
3. Update `spec.md` if architecture or user-facing behaviour changed materially
