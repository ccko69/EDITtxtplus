package com.ccko.edittxtplus.syntax;

import android.content.Context;
import android.content.res.Configuration;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.ccko.edittxtplus.settings.SettingsRepository;
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.model.DefaultGrammarDefinition;
import io.github.rosemoe.sora.langs.textmate.registry.model.GrammarDefinition;
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel;
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver;
import io.github.rosemoe.sora.widget.CodeEditor;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.eclipse.tm4e.core.registry.IGrammarSource;
import org.eclipse.tm4e.core.registry.IThemeSource;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
/**
 * Owns Sora TextMate initialization, language metadata, grammar loading, and
 * TextMate color-scheme selection. A TextMateLanguage instance is created for
 * each editor because Sora Language instances must not be shared between editors.
 */
public final class TextMateHelper {
  private static final String TAG = "TextMateHelper";
  private static final String LANGUAGES_ASSET = "textmate/languages.json";
  private static final String SCHEMES_ASSET = "textmate/schemes.json";
  private static final String FALLBACK_LANGUAGE = "markdown";
  private static final String AUTO_LANGUAGE = "auto";
  private static final String AUTO_COLOR_SCHEME = "auto";
  private static volatile TextMateHelper instance;
  private final Context appContext;
  private final Object initializationLock = new Object();
  private final Map<String, LanguageEntry> languagesByName = new LinkedHashMap<>();
  private final Map<String, LanguageEntry> languagesByExtension = new LinkedHashMap<>();
  private final Map<String, LanguageEntry> languagesByFileName = new LinkedHashMap<>();
  private final Map<String, ColorSchemeEntry> schemesByName = new LinkedHashMap<>();
  private final List<LanguageEntry> languages = new ArrayList<>();
  private final List<ColorSchemeEntry> colorSchemes = new ArrayList<>();
  private final CustomColorSchemeStore customSchemeStore;
  private boolean fileProviderRegistered;
  private volatile boolean initialized;
  private boolean appNightMode;
  @Nullable
  private String selectedColorSchemeName;
  @Nullable
  private String activeColorSchemeName;
  private String defaultLightSchemeName;
  private String defaultDarkSchemeName;

  private TextMateHelper(@NonNull Context context) {
    appContext = context.getApplicationContext();
    customSchemeStore = new CustomColorSchemeStore(appContext);
    appNightMode = isNightMode(appContext);
  }
  @NonNull
  public static TextMateHelper getInstance(@NonNull Context context) {
    TextMateHelper result = instance;
    if (result == null) {
      synchronized (TextMateHelper.class) {
        result = instance;
        if (result == null) {
          result = new TextMateHelper(context);
          instance = result;
        }
      }
    }
    return result;
  }
  /** Ensures the editor uses Sora's TextMate-backed color scheme. */
  public synchronized void ensureColorScheme(@NonNull CodeEditor editor) {
    appNightMode = isNightMode(editor.getContext());
    ensureInitialized();
    applyResolvedColorScheme();
    if (!(editor.getColorScheme() instanceof TextMateColorScheme)) {
      refreshColorScheme(editor);
    }
  }
  /** Reattaches the shared TextMate palette to an editor to force a visual refresh. */
  public synchronized void refreshColorScheme(@NonNull CodeEditor editor) {
    ensureInitialized();
    applyResolvedColorScheme();
    editor.setColorScheme(TextMateColorScheme.create(ThemeRegistry.getInstance()));
  }
  /**
   * Applies a language to one editor. A null or "auto" language name detects
   * by filename; unmatched files use Markdown. Unknown explicit names also
   * fall back to Markdown so stale saved values do not break tab restoration.
   *
   * @return the stable language id that was applied
   */
  @NonNull
  public synchronized String applyLanguage(@NonNull CodeEditor editor, @Nullable String languageNameOrNull, @Nullable String fileName) {
    ensureInitialized();
    ensureColorScheme(editor);
    LanguageEntry language = resolveLanguage(languageNameOrNull, fileName);
    try {
      GrammarRegistry grammarRegistry = GrammarRegistry.getInstance();
      ThemeRegistry themeRegistry = ThemeRegistry.getInstance();
      TextMateLanguage textMateLanguage;
      if (grammarRegistry.findGrammar(language.scopeName) != null) {
        textMateLanguage = TextMateLanguage
          .create(language.scopeName, grammarRegistry, themeRegistry, true);
      } else {
        try (InputStream grammarInput = FileProviderRegistry
          .getInstance()
          .tryGetInputStream(language.grammarPath)) {
          if (grammarInput == null) {
            throw new IOException("Grammar asset not found: " + language.grammarPath);
          }
          IGrammarSource grammarSource = IGrammarSource
            .fromInputStream(grammarInput, language.grammarPath, StandardCharsets.UTF_8);
          GrammarDefinition definition = DefaultGrammarDefinition
            .withLanguageConfiguration(grammarSource, language.languageConfigurationPath,
              language.name, language.scopeName);
          /*
           * The resolved Sora API in this project does not expose
           * GrammarDefinition.withEmbeddedLanguages(Map<String, String>).
           * Keep the catalog metadata for a future supported registration path.
           */
          // Match the Sora sample: collect identifiers for TextMate completions.
          textMateLanguage = TextMateLanguage
            .create(definition, grammarRegistry, themeRegistry, true);
        }
      }
      editor.setEditorLanguage(textMateLanguage);
      return language.name;
    } catch (Exception e) {
      Log.e(TAG, "Unable to apply TextMate language '" + language.name + "'", e);
      throw new IllegalStateException("Unable to apply TextMate language '" + language.name + "'",
        e);
    }
  }
  /**
   * Updates the active TextMate palette when the application's UI theme changes.
   * A manually selected scheme uses its light/dark counterpart only when that
   * counterpart is declared in schemes.json; otherwise its original scheme stays active.
   */
  public synchronized void applyApplicationTheme(boolean nightMode) {
    appNightMode = nightMode;
    ensureInitialized();
    applyResolvedColorScheme();
  }
  /** Selects a named editor color scheme independently of the application theme. */
  public synchronized boolean setColorScheme(@NonNull String schemeName) {
    ensureInitialized();
    if (AUTO_COLOR_SCHEME.equalsIgnoreCase(schemeName.trim())) {
      selectedColorSchemeName = null;
      SettingsRepository.get(appContext).setEditorColorScheme(AUTO_COLOR_SCHEME);
      applyResolvedColorScheme();
      return true;
    }
    ColorSchemeEntry scheme = schemesByName.get(normalizeId(schemeName));
    if (scheme == null) {
      return false;
    }
    selectedColorSchemeName = scheme.name;
    SettingsRepository.get(appContext).setEditorColorScheme(scheme.name);
    applyResolvedColorScheme();
    return true;
  }
  /**
   * Reads the comment markers declared by the language configuration used for
   * the active TextMate language. A null result means the configuration has
   * no usable comment markers.
   */
  @Nullable
  public synchronized CommentConfiguration getCommentConfiguration(@Nullable String languageNameOrNull, @Nullable String fileName) {
    ensureInitialized();
    LanguageEntry language;
    if (languageNameOrNull == null || AUTO_LANGUAGE.equalsIgnoreCase(languageNameOrNull.trim())) {
      // Do not assign the Markdown fallback's HTML comment markers to arbitrary
      // text files whose extension has no language entry.
      language = findLanguageByFileName(fileName);
      if (language == null) {
        return null;
      }
    } else {
      language = languagesByName.get(normalizeId(languageNameOrNull));
      if (language == null) {
        return null;
      }
    }
    if (language.languageConfigurationPath == null) {
      return null;
    }
    try (InputStream input = appContext.getAssets().open(language.languageConfigurationPath);
      BufferedReader reader = new BufferedReader(
        new InputStreamReader(input, StandardCharsets.UTF_8))) {
      StringBuilder jsonText = new StringBuilder();
      String line;
      while ((line = reader.readLine()) != null) {
        jsonText.append(line);
      }
      JSONObject root = new JSONObject(jsonText.toString());
      JSONObject comments = root.optJSONObject("comments");
      if (comments == null) {
        return null;
      }
      String lineComment = comments.optString("lineComment", null);
      String blockStart = null;
      String blockEnd = null;
      JSONArray blockComment = comments.optJSONArray("blockComment");
      if (blockComment != null && blockComment.length() >= 2) {
        blockStart = blockComment.optString(0, null);
        blockEnd = blockComment.optString(1, null);
      }
      boolean hasLine = lineComment != null && !lineComment.trim().isEmpty();
      boolean hasBlock = blockStart != null && !blockStart.isEmpty() && blockEnd != null
        && !blockEnd.isEmpty();
      return hasLine || hasBlock
        ? new CommentConfiguration(hasLine ? lineComment : null, hasBlock ? blockStart : null,
          hasBlock ? blockEnd : null)
        : null;
    } catch (IOException | JSONException error) {
      Log.w(TAG, "Unable to read comment configuration for " + language.name, error);
      return null;
    }
  }

  /** Comment markers declared by a TextMate language configuration. */
  public static final class CommentConfiguration {
    @Nullable
    public final String lineComment;
    @Nullable
    public final String blockCommentStart;
    @Nullable
    public final String blockCommentEnd;

    private CommentConfiguration(@Nullable String lineComment, @Nullable String blockCommentStart,
      @Nullable String blockCommentEnd) {
      this.lineComment = lineComment;
      this.blockCommentStart = blockCommentStart;
      this.blockCommentEnd = blockCommentEnd;
    }
  }

  /** Returns the stable language ids currently available in the catalog. */
  @NonNull
  public List<LanguageEntry> getLanguages() {
    ensureInitialized();
    return Collections.unmodifiableList(languages);
  }
  /** Returns the color schemes currently available in the catalog. */
  @NonNull
  public List<ColorSchemeEntry> getColorSchemes() {
    ensureInitialized();
    return Collections.unmodifiableList(colorSchemes);
  }
  /** Creates or updates a user theme and registers it with the TextMate theme registry. */
  public synchronized boolean saveCustomColorScheme(@NonNull String id, @NonNull String displayName, boolean dark, @NonNull String json)
    throws IOException, JSONException {
    ensureInitialized();
    if (!id.matches("[a-z0-9][a-z0-9_-]{0,47}") || displayName.trim().isEmpty())
      return false;
    if (schemesByName.containsKey(normalizeId(id)) && !schemesByName.get(normalizeId(id)).isCustom)
      return false;
    CustomColorSchemeStore.Scheme previous = customSchemeStore.get(id);
    try {
      customSchemeStore.save(id, displayName, dark, json);
      CustomColorSchemeStore.Scheme stored = customSchemeStore.get(id);
      if (stored == null)
        throw new IOException("Saved custom scheme could not be read back.");
      registerCustomScheme(stored);
    } catch (IOException | JSONException | RuntimeException error) {
      if (previous == null)
        customSchemeStore.delete(id);
      else
        customSchemeStore.save(previous.id, previous.displayName, previous.dark, previous.json);
      throw error;
    }
    activeColorSchemeName = null;
    applyResolvedColorScheme();
    return true;
  }
  public synchronized boolean deleteCustomColorScheme(@NonNull String id) {
    ensureInitialized();
    ColorSchemeEntry entry = schemesByName.get(normalizeId(id));
    if (entry == null || !entry.isCustom || !customSchemeStore.delete(id))
      return false;
    schemesByName.remove(normalizeId(id));
    colorSchemes.remove(entry);
    if (id.equalsIgnoreCase(selectedColorSchemeName)) {
      selectedColorSchemeName = null;
      SettingsRepository.get(appContext).setEditorColorScheme(AUTO_COLOR_SCHEME);
    }
    applyResolvedColorScheme();
    return true;
  }
  @Nullable
  public synchronized String getCustomColorSchemeJson(@NonNull String id) {
    CustomColorSchemeStore.Scheme scheme = customSchemeStore.get(id);
    return scheme == null ? null : scheme.json;
  }
  private void registerCustomScheme(@NonNull CustomColorSchemeStore.Scheme custom)
    throws IOException, JSONException {
    try (
      InputStream input = new ByteArrayInputStream(custom.json.getBytes(StandardCharsets.UTF_8))) {
      IThemeSource source = IThemeSource
        .fromInputStream(input, "custom-scheme/" + custom.id + ".json", null);
      ThemeModel model = new ThemeModel(source, custom.id);
      model.setDark(custom.dark);
      try {
        ThemeRegistry.getInstance().loadTheme(model, false);
      } catch (Exception error) {
        throw new IOException("Unable to register custom color scheme.", error);
      }
    }
    ColorSchemeEntry entry = new ColorSchemeEntry(custom.id, custom.displayName, null, custom.dark,
      null, null, true);
    ColorSchemeEntry previous = schemesByName.put(normalizeId(custom.id), entry);
    if (previous != null)
      colorSchemes.remove(previous);
    colorSchemes.add(entry);
  }
  /** Returns the catalog entry selected by a filename, or Markdown as fallback. */
  @NonNull
  public LanguageEntry detectLanguage(@Nullable String fileName) {
    ensureInitialized();
    LanguageEntry detected = findLanguageByFileName(fileName);
    return detected != null ? detected : languagesByName.get(FALLBACK_LANGUAGE);
  }
  /** Returns the active scheme id, or null before initialization. */
  @Nullable
  public String getActiveColorSchemeName() {
    ensureInitialized();
    return activeColorSchemeName;
  }
  /** Returns the explicit user selection, or "auto" when app theme chooses the default pair. */
  @NonNull
  public String getSelectedColorSchemeName() {
    ensureInitialized();
    return selectedColorSchemeName == null ? AUTO_COLOR_SCHEME : selectedColorSchemeName;
  }
  private LanguageEntry resolveLanguage(@Nullable String languageNameOrNull, @Nullable String fileName) {
    if (languageNameOrNull == null || AUTO_LANGUAGE.equalsIgnoreCase(languageNameOrNull.trim())) {
      LanguageEntry detected = findLanguageByFileName(fileName);
      return detected != null ? detected : requireFallbackLanguage();
    }
    LanguageEntry explicit = languagesByName.get(normalizeId(languageNameOrNull));
    return explicit != null ? explicit : requireFallbackLanguage();
  }
  @Nullable
  private LanguageEntry findLanguageByFileName(@Nullable String fileName) {
    if (fileName == null || fileName.trim().isEmpty()) {
      return null;
    }
    String cleanName = fileName.replace('\\', '/');
    int slash = cleanName.lastIndexOf('/');
    String baseName = normalizeId(slash >= 0 ? cleanName.substring(slash + 1) : cleanName);
    LanguageEntry byExactName = languagesByFileName.get(baseName);
    if (byExactName != null) {
      return byExactName;
    }
    int dot = baseName.lastIndexOf('.');
    if (dot <= 0 || dot == baseName.length() - 1) {
      return null;
    }
    return languagesByExtension.get(baseName.substring(dot + 1));
  }
  @NonNull
  private LanguageEntry requireFallbackLanguage() {
    LanguageEntry fallback = languagesByName.get(FALLBACK_LANGUAGE);
    if (fallback == null) {
      throw new IllegalStateException("The language catalog must contain 'markdown'");
    }
    return fallback;
  }
  private void ensureInitialized() {
    if (initialized) {
      return;
    }
    synchronized (initializationLock) {
      if (initialized) {
        return;
      }
      try {
        if (!fileProviderRegistered) {
          FileProviderRegistry
            .getInstance()
            .addFileProvider(new AssetsFileResolver(appContext.getAssets()));
          fileProviderRegistered = true;
        }
        loadLanguageCatalog();
        loadColorSchemeCatalog();
        loadColorSchemes();
        String savedScheme = SettingsRepository.get(appContext).getEditorColorScheme();
        ColorSchemeEntry savedEntry = schemesByName.get(normalizeId(savedScheme));
        selectedColorSchemeName = savedEntry == null ? null : savedEntry.name;
        applyResolvedColorScheme();
        initialized = true;
      } catch (Exception e) {
        Log.e(TAG, "Unable to initialize Sora TextMate", e);
        throw new IllegalStateException("Unable to initialize Sora TextMate", e);
      }
    }
  }
  private void loadLanguageCatalog() throws IOException, JSONException {
    languagesByName.clear();
    languagesByExtension.clear();
    languagesByFileName.clear();
    languages.clear();
    JSONObject root = readJsonAsset(LANGUAGES_ASSET);
    JSONArray entries = root.getJSONArray("languages");
    for (int i = 0; i < entries.length(); i++) {
      JSONObject item = entries.getJSONObject(i);
      String name = requiredString(item, "name");
      String displayName = optionalString(item, "displayName", name);
      String scopeName = requiredString(item, "scopeName");
      String grammarPath = requiredString(item, "grammar");
      String configurationPath = optionalString(item, "languageConfiguration", null);
      List<String> extensions = readStringArray(item.optJSONArray("extensions"), true);
      List<String> fileNames = readStringArray(item.optJSONArray("fileNames"), false);
      Map<String, String> embeddedLanguages = readStringMap(
        item.optJSONObject("embeddedLanguages"));
      LanguageEntry entry = new LanguageEntry(name, displayName, scopeName, grammarPath,
        configurationPath, extensions, fileNames, embeddedLanguages);
      String key = normalizeId(name);
      if (languagesByName.containsKey(key)) {
        throw new JSONException("Duplicate language id: " + name);
      }
      languagesByName.put(key, entry);
      languages.add(entry);
      for (String extension : extensions) {
        LanguageEntry previous = languagesByExtension.put(extension, entry);
        if (previous != null) {
          throw new JSONException("Duplicate file extension '" + extension + "' in languages.json");
        }
      }
      for (String fileName : fileNames) {
        LanguageEntry previous = languagesByFileName.put(fileName, entry);
        if (previous != null) {
          throw new JSONException("Duplicate filename '" + fileName + "' in languages.json");
        }
      }
    }
    requireFallbackLanguage();
  }
  private void loadColorSchemeCatalog() throws IOException, JSONException {
    schemesByName.clear();
    colorSchemes.clear();
    JSONObject root = readJsonAsset(SCHEMES_ASSET);
    defaultLightSchemeName = requiredString(root, "defaultLight");
    defaultDarkSchemeName = requiredString(root, "defaultDark");
    JSONArray entries = root.getJSONArray("schemes");
    for (int i = 0; i < entries.length(); i++) {
      JSONObject item = entries.getJSONObject(i);
      String name = requiredString(item, "name");
      ColorSchemeEntry entry = new ColorSchemeEntry(name, optionalString(item, "displayName", name),
        requiredString(item, "asset"), item.optBoolean("dark", false),
        optionalString(item, "lightVariant", null), optionalString(item, "darkVariant", null));
      String key = normalizeId(name);
      if (schemesByName.containsKey(key)) {
        throw new JSONException("Duplicate color scheme id: " + name);
      }
      schemesByName.put(key, entry);
      colorSchemes.add(entry);
    }
    for (CustomColorSchemeStore.Scheme custom : customSchemeStore.list()) {
      String key = normalizeId(custom.id);
      if (schemesByName.containsKey(key))
        continue;
      ColorSchemeEntry entry = new ColorSchemeEntry(custom.id, custom.displayName, null,
        custom.dark, null, null, true);
      schemesByName.put(key, entry);
      colorSchemes.add(entry);
    }
    ColorSchemeEntry lightDefault = schemesByName.get(normalizeId(defaultLightSchemeName));
    ColorSchemeEntry darkDefault = schemesByName.get(normalizeId(defaultDarkSchemeName));
    if (lightDefault == null || darkDefault == null) {
      throw new JSONException("Default light/dark scheme ids must exist in schemes.json");
    }
    defaultLightSchemeName = lightDefault.name;
    defaultDarkSchemeName = darkDefault.name;
    for (ColorSchemeEntry entry : colorSchemes) {
      validateSchemeVariant(entry.lightVariant);
      validateSchemeVariant(entry.darkVariant);
    }
  }
  private void validateSchemeVariant(@Nullable String variantName) throws JSONException {
    if (variantName != null && !schemesByName.containsKey(normalizeId(variantName))) {
      throw new JSONException("Unknown color scheme variant: " + variantName);
    }
  }
  private void loadColorSchemes() throws Exception {
    ThemeRegistry registry = ThemeRegistry.getInstance();
    for (ColorSchemeEntry scheme : colorSchemes) {
      if (scheme.isCustom)
        continue;
      InputStream input = FileProviderRegistry.getInstance().tryGetInputStream(scheme.assetPath);
      if (input == null) {
        throw new IOException("Color scheme asset not found: " + scheme.assetPath);
      }
      try (InputStream stream = input) {
        IThemeSource source = IThemeSource.fromInputStream(stream, scheme.assetPath, null);
        ThemeModel model = new ThemeModel(source, scheme.name);
        model.setDark(scheme.dark);
        registry.loadTheme(model, false);
      }
    }
    for (CustomColorSchemeStore.Scheme custom : customSchemeStore.list()) {
      try {
        registerCustomScheme(custom);
      } catch (IOException | JSONException | RuntimeException error) {
        schemesByName.remove(normalizeId(custom.id));
        colorSchemes.removeIf(entry -> entry.isCustom && entry.name.equalsIgnoreCase(custom.id));
        Log.w(TAG, "Skipping invalid custom color scheme: " + custom.id, error);
      }
    }
  }
  private void applyResolvedColorScheme() {
    String resolvedName;
    if (selectedColorSchemeName == null) {
      resolvedName = appNightMode ? defaultDarkSchemeName : defaultLightSchemeName;
    } else {
      ColorSchemeEntry selected = schemesByName.get(normalizeId(selectedColorSchemeName));
      if (selected == null) {
        throw new IllegalStateException(
          "Selected color scheme is missing: " + selectedColorSchemeName);
      }
      String variant = appNightMode ? selected.darkVariant : selected.lightVariant;
      ColorSchemeEntry variantEntry = variant == null ? null
        : schemesByName.get(normalizeId(variant));
      resolvedName = variantEntry != null ? variantEntry.name : selected.name;
    }
    if (!resolvedName.equals(activeColorSchemeName)) {
      if (!ThemeRegistry.getInstance().setTheme(resolvedName)) {
        throw new IllegalStateException("TextMate color scheme is not registered: " + resolvedName);
      }
      activeColorSchemeName = resolvedName;
    }
  }
  private JSONObject readJsonAsset(String path) throws IOException, JSONException {
    try (InputStream input = appContext.getAssets().open(path);
      BufferedReader reader = new BufferedReader(
        new InputStreamReader(input, StandardCharsets.UTF_8))) {
      StringBuilder content = new StringBuilder();
      char[] buffer = new char[4096];
      int count;
      while ((count = reader.read(buffer)) != -1) {
        content.append(buffer, 0, count);
      }
      return new JSONObject(content.toString());
    }
  }
  private static List<String> readStringArray(@Nullable JSONArray array, boolean extensions)
    throws JSONException {
    if (array == null) {
      return Collections.emptyList();
    }
    List<String> values = new ArrayList<>();
    for (int i = 0; i < array.length(); i++) {
      String value = array.getString(i).trim();
      if (value.isEmpty()) {
        continue;
      }
      if (extensions) {
        value = value.startsWith(".") ? value.substring(1) : value;
        value = value.toLowerCase(Locale.ROOT);
      } else {
        value = normalizeId(value);
      }
      if (!values.contains(value)) {
        values.add(value);
      }
    }
    return Collections.unmodifiableList(values);
  }
  private static Map<String, String> readStringMap(@Nullable JSONObject object)
    throws JSONException {
    if (object == null) {
      return Collections.emptyMap();
    }
    Map<String, String> values = new LinkedHashMap<>();
    for (String key : iterableKeys(object)) {
      String value = object.getString(key).trim();
      if (!value.isEmpty()) {
        values.put(key, value);
      }
    }
    return Collections.unmodifiableMap(values);
  }
  private static Iterable<String> iterableKeys(JSONObject object) {
    List<String> keys = new ArrayList<>();
    java.util.Iterator<String> iterator = object.keys();
    while (iterator.hasNext()) {
      keys.add(iterator.next());
    }
    return keys;
  }
  private static String requiredString(JSONObject object, String key) throws JSONException {
    String value = optionalString(object, key, null);
    if (value == null || value.trim().isEmpty()) {
      throw new JSONException("Missing required field: " + key);
    }
    return value.trim();
  }
  @Nullable
  private static String optionalString(JSONObject object, String key, @Nullable String fallback) {
    if (!object.has(key) || object.isNull(key)) {
      return fallback;
    }
    String value = object.optString(key, fallback);
    if (value == null || value.trim().isEmpty()) {
      return fallback;
    }
    return value.trim();
  }
  private static String normalizeId(String value) {
    return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
  }
  private static boolean isNightMode(Context context) {
    int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
    return mode == Configuration.UI_MODE_NIGHT_YES;
  }

  /** Immutable metadata for one TextMate language. */
  public static final class LanguageEntry {
    public final String name;
    public final String displayName;
    public final String scopeName;
    public final String grammarPath;
    @Nullable
    public final String languageConfigurationPath;
    public final List<String> extensions;
    public final List<String> fileNames;
    public final Map<String, String> embeddedLanguages;

    private LanguageEntry(String name, String displayName, String scopeName, String grammarPath,
      @Nullable String languageConfigurationPath, List<String> extensions, List<String> fileNames,
      Map<String, String> embeddedLanguages) {
      this.name = name;
      this.displayName = displayName;
      this.scopeName = scopeName;
      this.grammarPath = grammarPath;
      this.languageConfigurationPath = languageConfigurationPath;
      this.extensions = extensions;
      this.fileNames = fileNames;
      this.embeddedLanguages = embeddedLanguages;
    }
  }

  /** Immutable metadata for one TextMate editor color scheme. */
  public static final class ColorSchemeEntry {
    public final String name;
    public final String displayName;
    public final String assetPath;
    public final boolean dark;
    @Nullable
    public final String lightVariant;
    @Nullable
    public final String darkVariant;
    public final boolean isCustom;

    private ColorSchemeEntry(String name, String displayName, String assetPath, boolean dark,
      @Nullable String lightVariant, @Nullable String darkVariant) {
      this(name, displayName, assetPath, dark, lightVariant, darkVariant, false);
    }
    private ColorSchemeEntry(String name, String displayName, @Nullable String assetPath,
      boolean dark, @Nullable String lightVariant, @Nullable String darkVariant, boolean isCustom) {
      this.name = name;
      this.displayName = displayName;
      this.assetPath = assetPath;
      this.dark = dark;
      this.lightVariant = lightVariant;
      this.darkVariant = darkVariant;
      this.isCustom = isCustom;
    }
  }
}
