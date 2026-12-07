# Tasks

## Phase 0 — Project docs & baseline
- [x] Create `spec.md`, `tasks.md`, `logs.md`, `Agent.md`
- [x] Confirm TextMate assets + reference samples present
- [x] Agree architecture for TextMate integration

## Phase 1 — Remove broken custom syntax
- [ ] Delete `app/src/main/java/com/ccko/edittxtplus/syntax/KeywordEditorLanguage.java`
- [ ] Delete `app/src/main/java/com/ccko/edittxtplus/syntax/LanguageDefinition.java`
- [ ] Delete `app/src/main/java/com/ccko/edittxtplus/syntax/SyntaxProvider.java`
- [ ] Remove all imports / references to the above from `EditorFragment` (and anywhere else)
- [ ] Project still compiles (editors open without a language / with EmptyLanguage temporarily)

## Phase 2 — TextMate helper foundation
- [ ] Add `TextMateHelper` (or equivalent) under `syntax/` or `editor/`
- [ ] One-time init: `FileProviderRegistry` + load TextMate themes only
- [ ] Parse `assets/textmate/languages.json` into an in-memory catalog (name, scope, paths, extensions)
- [ ] Extension → language lookup + display-name map
- [ ] On-demand grammar registration for a single language
- [ ] `ensureColorScheme(CodeEditor)` → `TextMateColorScheme`
- [ ] `applyLanguage(CodeEditor, languageNameOrNull, fileName)`  
      - Auto / null → detect by extension; unknown → Markdown  
      - Explicit name → that language (load if needed)
- [ ] App light/dark → `ThemeRegistry.setTheme(quietlight | darcula)`
- [ ] Unit-level smoke: helper can be called without crashing

## Phase 3 — Wire into EditorFragment
- [ ] On editor creation / tab switch / restore: call helper to apply language
- [ ] `applyHighlight` / highlight menu → helper (Auto + catalog languages)
- [ ] Persist `TabModel.highlightLanguage` as today (`null` = Auto)
- [ ] Theme changes (settings / night mode) update TextMate theme without resetting language
- [ ] Align or trim `menu_highlight.xml` with catalog (Auto + available languages)
- [ ] Remove temporary EmptyLanguage-only path

## Phase 4 — Polish & verification
- [ ] Open files of each supported extension → correct highlighting
- [ ] Unknown extension → Markdown
- [ ] Manual language switch via menu works and is restored with session
- [ ] Light/dark app theme switches TextMate theme correctly
- [ ] No bulk load of every grammar on cold start
- [ ] Update `spec.md` / `logs.md` / `tasks.md`

## Later (not this milestone)
- [ ] Custom plain-text style (replace Markdown fallback)
- [ ] Additional languages (lua assets already present; JSON, TypeScript, etc.)
- [ ] Remaining UI / behaviour glitches
- [ ] Optional AI features (currently deactivated)
