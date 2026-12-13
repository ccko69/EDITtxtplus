package com.ccko.edittxtplus.settings;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
public final class SettingsRepository {
  private static final String PREFS_NAME = "editxtxt_settings";
  private static final String KEY_SHOW_LINE_NUMBERS = "show_line_numbers";
  private static final String KEY_WORD_WRAP = "word_wrap";
  private static final String KEY_FONT_SIZE = "font_size";
  private static final String KEY_USE_MONOSPACE = "use_monospace";
  private static final String KEY_TAB_WIDTH = "tab_width";
  private static final String KEY_INSERT_SPACES_FOR_TAB = "insert_spaces_for_tab";
  private static final String KEY_PINCH_ZOOM_PERSISTS = "pinch_zoom_persists";
  private static final String KEY_AUTO_INDENT = "auto_indent";
  private static final String KEY_SHOW_WHITESPACE = "show_whitespace";
  private static final String KEY_SHOW_LINE_SEPARATORS = "show_line_separators";
  private static final String KEY_SHOW_SOFT_WRAP_INDICATORS = "show_soft_wrap_indicators";
  private static final String KEY_SHOW_CODE_BLOCK_LINES = "show_code_block_lines";
  private static final String KEY_RENDER_TABS_AS_SPACES = "render_tabs_as_spaces";
  private static final String KEY_HIGHLIGHT_CURRENT_BLOCK = "highlight_current_block";
  private static final String KEY_HIGHLIGHT_BRACKET_PAIRS = "highlight_bracket_pairs";
  private static final String KEY_STICKY_SCROLL = "sticky_scroll";
  private static final String KEY_AUTO_SAVE_ON_LEAVE = "auto_save_on_leave";
  private static final String KEY_RESTORE_SESSION = "restore_session";
  private static final String KEY_DEFAULT_READ_ONLY = "default_read_only";
  private static final String KEY_THEME = "theme";
  private static final String KEY_EDITOR_COLOR_SCHEME = "editor_color_scheme";
  private static final String KEY_SYMBOL_BAR_ENABLED = "symbol_bar_enabled";
  private static final String KEY_DEFAULT_ENCODING = "default_encoding";
  private static final String KEY_RECENT_FILES_LIMIT = "recent_files_limit";
  private static volatile SettingsRepository instance;
  private final SharedPreferences prefs;

  private SettingsRepository(@NonNull Context context) {
    prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
  }
  @NonNull
  public static SettingsRepository get(@NonNull Context context) {
    if (instance == null) {
      synchronized (SettingsRepository.class) {
        if (instance == null) {
          instance = new SettingsRepository(context);
        }
      }
    }
    return instance;
  }
  public static void applyTheme(@NonNull String theme) {
    switch (theme) {
      case "light":
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        break;
      case "dark":
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        break;
      default:
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        break;
    }
  }
  // Editor
  public boolean isShowLineNumbers() {
    return prefs.getBoolean(KEY_SHOW_LINE_NUMBERS, true);
  }
  public void setShowLineNumbers(boolean value) {
    prefs.edit().putBoolean(KEY_SHOW_LINE_NUMBERS, value).apply();
  }
  public boolean isWordWrap() {
    return prefs.getBoolean(KEY_WORD_WRAP, true);
  }
  public void setWordWrap(boolean value) {
    prefs.edit().putBoolean(KEY_WORD_WRAP, value).apply();
  }
  public float getFontSizeSp() {
    return prefs.getFloat(KEY_FONT_SIZE, 16f);
  }
  public void setFontSizeSp(float value) {
    float safeValue = Math.max(8f, Math.min(48f, value));
    prefs.edit().putFloat(KEY_FONT_SIZE, safeValue).apply();
  }
  public boolean isUseMonospace() {
    return prefs.getBoolean(KEY_USE_MONOSPACE, true);
  }
  public void setUseMonospace(boolean value) {
    prefs.edit().putBoolean(KEY_USE_MONOSPACE, value).apply();
  }
  public int getTabWidth() {
    return prefs.getInt(KEY_TAB_WIDTH, 4);
  }
  public void setTabWidth(int value) {
    int safeValue = Math.max(1, Math.min(16, value));
    prefs.edit().putInt(KEY_TAB_WIDTH, safeValue).apply();
  }
  public boolean isInsertSpacesForTab() {
    return prefs.getBoolean(KEY_INSERT_SPACES_FOR_TAB, true);
  }
  public void setInsertSpacesForTab(boolean value) {
    prefs.edit().putBoolean(KEY_INSERT_SPACES_FOR_TAB, value).apply();
  }
  public boolean isPinchZoomPersists() {
    return prefs.getBoolean(KEY_PINCH_ZOOM_PERSISTS, false);
  }
  public void setPinchZoomPersists(boolean value) {
    prefs.edit().putBoolean(KEY_PINCH_ZOOM_PERSISTS, value).apply();
  }
  public boolean isAutoIndent() {
    return prefs.getBoolean(KEY_AUTO_INDENT, true);
  }
  public void setAutoIndent(boolean value) {
    prefs.edit().putBoolean(KEY_AUTO_INDENT, value).apply();
  }
  public boolean isShowWhitespace() {
    return prefs.getBoolean(KEY_SHOW_WHITESPACE, false);
  }
  public void setShowWhitespace(boolean value) {
    prefs.edit().putBoolean(KEY_SHOW_WHITESPACE, value).apply();
  }
  public boolean isShowLineSeparators() {
    return prefs.getBoolean(KEY_SHOW_LINE_SEPARATORS, false);
  }
  public void setShowLineSeparators(boolean value) {
    prefs.edit().putBoolean(KEY_SHOW_LINE_SEPARATORS, value).apply();
  }
  public boolean isShowSoftWrapIndicators() {
    return prefs.getBoolean(KEY_SHOW_SOFT_WRAP_INDICATORS, false);
  }
  public void setShowSoftWrapIndicators(boolean value) {
    prefs.edit().putBoolean(KEY_SHOW_SOFT_WRAP_INDICATORS, value).apply();
  }
  public boolean isShowCodeBlockLines() {
    return prefs.getBoolean(KEY_SHOW_CODE_BLOCK_LINES, true);
  }
  public void setShowCodeBlockLines(boolean value) {
    prefs.edit().putBoolean(KEY_SHOW_CODE_BLOCK_LINES, value).apply();
  }
  public boolean isRenderTabsAsSpaces() {
    return prefs.getBoolean(KEY_RENDER_TABS_AS_SPACES, true);
  }
  public void setRenderTabsAsSpaces(boolean value) {
    prefs.edit().putBoolean(KEY_RENDER_TABS_AS_SPACES, value).apply();
  }
  public boolean isHighlightCurrentBlock() {
    return prefs.getBoolean(KEY_HIGHLIGHT_CURRENT_BLOCK, true);
  }
  public void setHighlightCurrentBlock(boolean value) {
    prefs.edit().putBoolean(KEY_HIGHLIGHT_CURRENT_BLOCK, value).apply();
  }
  public boolean isHighlightBracketPairs() {
    return prefs.getBoolean(KEY_HIGHLIGHT_BRACKET_PAIRS, true);
  }
  public void setHighlightBracketPairs(boolean value) {
    prefs.edit().putBoolean(KEY_HIGHLIGHT_BRACKET_PAIRS, value).apply();
  }
  public boolean isStickyScroll() {
    return prefs.getBoolean(KEY_STICKY_SCROLL, false);
  }
  public void setStickyScroll(boolean value) {
    prefs.edit().putBoolean(KEY_STICKY_SCROLL, value).apply();
  }
  // Behavior
  public boolean isAutoSaveOnLeave() {
    return prefs.getBoolean(KEY_AUTO_SAVE_ON_LEAVE, false);
  }
  public void setAutoSaveOnLeave(boolean value) {
    prefs.edit().putBoolean(KEY_AUTO_SAVE_ON_LEAVE, value).apply();
  }
  public boolean isRestoreSession() {
    return prefs.getBoolean(KEY_RESTORE_SESSION, true);
  }
  public void setRestoreSession(boolean value) {
    prefs.edit().putBoolean(KEY_RESTORE_SESSION, value).apply();
  }
  public boolean isDefaultReadOnly() {
    return prefs.getBoolean(KEY_DEFAULT_READ_ONLY, false);
  }
  public void setDefaultReadOnly(boolean value) {
    prefs.edit().putBoolean(KEY_DEFAULT_READ_ONLY, value).apply();
  }
  // UI
  @NonNull
  public String getTheme() {
    return prefs.getString(KEY_THEME, "system");
  }
  public void setTheme(@NonNull String value) {
    prefs.edit().putString(KEY_THEME, value).apply();
  }
  @NonNull
  public String getEditorColorScheme() {
    return prefs.getString(KEY_EDITOR_COLOR_SCHEME, "auto");
  }
  public void setEditorColorScheme(@NonNull String value) {
    prefs.edit().putString(KEY_EDITOR_COLOR_SCHEME, value).apply();
  }
  public boolean isSymbolBarEnabled() {
    return prefs.getBoolean(KEY_SYMBOL_BAR_ENABLED, true);
  }
  public void setSymbolBarEnabled(boolean value) {
    prefs.edit().putBoolean(KEY_SYMBOL_BAR_ENABLED, value).apply();
  }
  // Files
  @NonNull
  public String getDefaultEncoding() {
    return prefs.getString(KEY_DEFAULT_ENCODING, "auto");
  }
  public void setDefaultEncoding(@NonNull String value) {
    prefs.edit().putString(KEY_DEFAULT_ENCODING, value).apply();
  }
  @NonNull
  public String getResolvedDefaultEncoding() {
    String value = getDefaultEncoding();
    if ("UTF-16LE".equalsIgnoreCase(value)) {
      return "UTF-16LE";
    }
    if ("UTF-16BE".equalsIgnoreCase(value)) {
      return "UTF-16BE";
    }
    return "UTF-8";
  }
  public int getRecentFilesLimit() {
    return prefs.getInt(KEY_RECENT_FILES_LIMIT, 20);
  }
  public void setRecentFilesLimit(int value) {
    int safeValue = Math.max(1, Math.min(100, value));
    prefs.edit().putInt(KEY_RECENT_FILES_LIMIT, safeValue).apply();
  }
  // Data
}
