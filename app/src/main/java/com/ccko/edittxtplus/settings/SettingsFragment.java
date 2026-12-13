package com.ccko.edittxtplus.settings;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.ccko.edittxtplus.MainActivity;
import com.ccko.edittxtplus.R;
import com.ccko.edittxtplus.editor.EditorFragment;
import com.ccko.edittxtplus.files.RecentFilesStore;
import com.ccko.edittxtplus.files.RecentSearchesStore;
import com.ccko.edittxtplus.syntax.TextMateHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;
// import com.google.android.material.switchmaterial.SwitchMaterial;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
public class SettingsFragment extends Fragment {
  private static final String[] THEME_VALUES = { "system", "light", "dark" };
  private static final String[] ENCODING_VALUES = { "auto", "UTF-8", "UTF-16LE", "UTF-16BE" };
  private static final int MIN_TAB_WIDTH = 1;
  private static final int MAX_TAB_WIDTH = 16;
  private static final int MIN_RECENT_FILES = 1;
  private static final int MAX_RECENT_FILES = 100;
  private SettingsSwitch switchShowLineNumbers;
  private SettingsSwitch switchWordWrap;
  private SettingsSwitch switchUseMonospace;
  private SettingsSwitch switchAutoIndent;
  private SettingsSwitch switchHighlightCurrentBlock;
  private SettingsSwitch switchHighlightBracketPairs;
  private SettingsSwitch switchStickyScroll;
  private SettingsSwitch switchAutoSaveOnLeave;
  private SettingsSwitch switchRenderTabsAsSpaces;
  private SettingsSwitch switchRestoreSession;
  private SettingsSwitch switchDefaultReadOnly;
  private EditText editTabWidth;
  private TextView textFontSizeValue;
  private TextView buttonWhitespaceGuides;
  private Slider sliderFontSize;
  private Spinner spinnerTheme;
  private Spinner spinnerEditorColorScheme;
  private Spinner spinnerDefaultEncoding;
  private EditText editRecentFilesLimit;
  private Button buttonClearHistory;
  private Button buttonManageColorSchemes;
  private final List<String> colorSchemeValues = new ArrayList<>();
  private ActivityResultLauncher<String[]> importSchemeLauncher;
  private ActivityResultLauncher<String> exportSchemeLauncher;
  private String pendingExportJson;

  @Override
  public void onCreate(@Nullable Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    importSchemeLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(),
      uri -> {
        if (uri == null || !isAdded())
          return;
        try (InputStream input = requireContext().getContentResolver().openInputStream(uri)) {
          if (input == null)
            throw new IllegalStateException("Unable to open selected theme.");
          ByteArrayOutputStream output = new ByteArrayOutputStream();
          byte[] buffer = new byte[8192];
          int count;
          while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > 1024 * 1024)
              throw new IllegalArgumentException("Theme exceeds 1 MiB.");
            output.write(buffer, 0, count);
          }
          showCustomSchemeEditor(SettingsRepository.get(requireContext()), null,
            new String(output.toByteArray(), StandardCharsets.UTF_8), "");
        } catch (Exception error) {
          Toast
            .makeText(requireContext(), R.string.custom_scheme_invalid, Toast.LENGTH_LONG)
            .show();
        }
      });
    exportSchemeLauncher = registerForActivityResult(
      new ActivityResultContracts.CreateDocument("application/json"), uri -> {
        if (uri == null || pendingExportJson == null || !isAdded()) {
          pendingExportJson = null;
          return;
        }
        try (
          OutputStream output = requireContext().getContentResolver().openOutputStream(uri, "wt")) {
          if (output == null)
            throw new IllegalStateException("Unable to create export document.");
          output.write(pendingExportJson.getBytes(StandardCharsets.UTF_8));
          Toast
            .makeText(requireContext(), R.string.custom_scheme_exported, Toast.LENGTH_SHORT)
            .show();
        } catch (Exception error) {
          Toast
            .makeText(requireContext(), R.string.custom_scheme_invalid, Toast.LENGTH_LONG)
            .show();
        } finally {
          pendingExportJson = null;
        }
      });
  }
  @Nullable
  @Override
  public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
    return inflater.inflate(R.layout.fragment_settings, container, false);
  }
  @Override
  public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
    super.onViewCreated(view, savedInstanceState);
    SettingsRepository settings = SettingsRepository.get(requireContext().getApplicationContext());
    switchShowLineNumbers = view.findViewById(R.id.switch_show_line_numbers);
    switchWordWrap = view.findViewById(R.id.switch_word_wrap);
    sliderFontSize = view.findViewById(R.id.slider_font_size);
    textFontSizeValue = view.findViewById(R.id.text_font_size_value);
    switchUseMonospace = view.findViewById(R.id.switch_use_monospace);
    switchAutoIndent = view.findViewById(R.id.switch_auto_indent);
    switchHighlightCurrentBlock = view.findViewById(R.id.switch_highlight_current_block);
    switchHighlightBracketPairs = view.findViewById(R.id.switch_highlight_bracket_pairs);
    switchStickyScroll = view.findViewById(R.id.switch_sticky_scroll);
    switchAutoSaveOnLeave = view.findViewById(R.id.switch_auto_save_on_leave);
    editTabWidth = view.findViewById(R.id.edit_tab_width);
    switchRenderTabsAsSpaces = view.findViewById(R.id.switch_render_tabs_as_spaces);
    buttonWhitespaceGuides = view.findViewById(R.id.button_non_symbol);
    switchRestoreSession = view.findViewById(R.id.switch_restore_session);
    switchDefaultReadOnly = view.findViewById(R.id.switch_default_read_only);
    spinnerTheme = view.findViewById(R.id.spinner_theme);
    spinnerEditorColorScheme = view.findViewById(R.id.spinner_editor_color_scheme);
    spinnerDefaultEncoding = view.findViewById(R.id.spinner_default_encoding);
    editRecentFilesLimit = view.findViewById(R.id.edit_recent_files_limit);
    buttonClearHistory = view.findViewById(R.id.button_clear_history);
    buttonManageColorSchemes = view.findViewById(R.id.button_manage_color_schemes);
    switchShowLineNumbers.setChecked(settings.isShowLineNumbers());
    switchWordWrap.setChecked(settings.isWordWrap());
    // Older versions accepted decimal font sizes; normalize them to the Slider's 1sp steps.
    float fontSize = Math
      .round(Math
        .max(sliderFontSize.getValueFrom(),
          Math.min(sliderFontSize.getValueTo(), settings.getFontSizeSp())));
    sliderFontSize.setValue(fontSize);
    settings.setFontSizeSp(fontSize);
    updateFontSizeLabel(fontSize);
    switchUseMonospace.setChecked(settings.isUseMonospace());
    switchAutoIndent.setChecked(settings.isAutoIndent());
    switchHighlightCurrentBlock.setChecked(settings.isHighlightCurrentBlock());
    switchHighlightBracketPairs.setChecked(settings.isHighlightBracketPairs());
    switchStickyScroll.setChecked(settings.isStickyScroll());
    switchAutoSaveOnLeave.setChecked(settings.isAutoSaveOnLeave());
    editTabWidth.setText(String.valueOf(settings.getTabWidth()));
    switchRenderTabsAsSpaces.setChecked(settings.isRenderTabsAsSpaces());
    buttonWhitespaceGuides.setOnClickListener(v -> showWhitespaceGuidesDialog(settings));
    switchRestoreSession.setChecked(settings.isRestoreSession());
    switchDefaultReadOnly.setChecked(settings.isDefaultReadOnly());
    editRecentFilesLimit.setText(String.valueOf(settings.getRecentFilesLimit()));
    setupThemeSpinner(settings);
    setupColorSchemeSpinner(settings);
    buttonManageColorSchemes.setOnClickListener(v -> showCustomSchemesDialog(settings));
    setupEncodingSpinner(settings);
    setupImmediatePreferenceListeners(settings);
    buttonClearHistory.setOnClickListener(v -> {
      RecentFilesStore.get(requireContext()).clearHistory();
      RecentSearchesStore.get(requireContext()).clearSearches();
      if (requireActivity() instanceof MainActivity) {
        ((MainActivity) requireActivity()).refreshDrawer();
      }
      android.widget.Toast
        .makeText(requireContext(), getString(R.string.history_cleared),
          android.widget.Toast.LENGTH_SHORT)
        .show();
    });
  }
  private void setupThemeSpinner(@NonNull SettingsRepository settings) {
    String[] labels = { getString(R.string.theme_system), getString(R.string.theme_light),
      getString(R.string.theme_dark) };
    ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
      android.R.layout.simple_spinner_item, labels);
    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    spinnerTheme.setAdapter(adapter);
    spinnerTheme.setSelection(indexOf(THEME_VALUES, settings.getTheme(), 0), false);
    spinnerTheme.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override
      public void onItemSelected(AdapterView<?> parent, View itemView, int position, long id) {
        if (position < 0 || position >= THEME_VALUES.length) {
          return;
        }
        String selected = THEME_VALUES[position];
        if (!selected.equals(settings.getTheme())) {
          settings.setTheme(selected);
          SettingsRepository.applyTheme(selected);
        }
      }
      @Override
      public void onNothingSelected(AdapterView<?> parent) {
      }
    });
  }
  private void setupColorSchemeSpinner(@NonNull SettingsRepository settings) {
    TextMateHelper helper = TextMateHelper.getInstance(requireContext());
    List<String> labels = new ArrayList<>();
    colorSchemeValues.clear();
    colorSchemeValues.add("auto");
    labels.add(getString(R.string.color_scheme_auto));
    for (TextMateHelper.ColorSchemeEntry entry : helper.getColorSchemes()) {
      colorSchemeValues.add(entry.name);
      labels.add(entry.displayName);
    }
    ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
      android.R.layout.simple_spinner_item, labels);
    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    spinnerEditorColorScheme.setAdapter(adapter);
    spinnerEditorColorScheme
      .setSelection(
        indexOf(colorSchemeValues.toArray(new String[0]), settings.getEditorColorScheme(), 0),
        false);
    spinnerEditorColorScheme.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override
      public void onItemSelected(AdapterView<?> parent, View itemView, int position, long id) {
        if (position < 0 || position >= colorSchemeValues.size()) {
          return;
        }
        String selected = colorSchemeValues.get(position);
        if (!selected.equals(settings.getEditorColorScheme()) && helper.setColorScheme(selected)) {
          refreshEditorColorSchemes();
        }
      }
      @Override
      public void onNothingSelected(AdapterView<?> parent) {
      }
    });
  }
  private void showCustomSchemesDialog(@NonNull SettingsRepository settings) {
    TextMateHelper helper = TextMateHelper.getInstance(requireContext());
    List<TextMateHelper.ColorSchemeEntry> custom = new ArrayList<>();
    for (TextMateHelper.ColorSchemeEntry entry : helper.getColorSchemes()) {
      if (entry.isCustom)
        custom.add(entry);
    }
    String[] labels = new String[custom.size()];
    for (int i = 0; i < custom.size(); i++)
      labels[i] = custom.get(i).displayName;
    MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
      .setTitle(R.string.custom_schemes_title)
      .setItems(labels, (dialog, which) -> showCustomSchemeEditor(settings, custom.get(which)))
      .setPositiveButton(R.string.custom_scheme_new,
        (dialog, which) -> showCustomSchemeEditor(settings, null))
      .setNeutralButton(R.string.custom_scheme_import,
        (dialog, which) -> importSchemeLauncher
          .launch(new String[] { "application/json", "text/*" }))
      .setNegativeButton(android.R.string.cancel, null);
    if (custom.isEmpty())
      builder.setMessage(R.string.custom_scheme_empty);
    builder.show();
  }
  private void showCustomSchemeEditor(@NonNull SettingsRepository settings, @Nullable TextMateHelper.ColorSchemeEntry existing) {
    showCustomSchemeEditor(settings, existing, null, null);
  }
  private void showCustomSchemeEditor(@NonNull SettingsRepository settings, @Nullable TextMateHelper.ColorSchemeEntry existing, @Nullable String importedJson, @Nullable String importedName) {
    TextMateHelper helper = TextMateHelper.getInstance(requireContext());
    LinearLayout content = new LinearLayout(requireContext());
    content.setOrientation(LinearLayout.VERTICAL);
    int horizontal = (int) (24 * getResources().getDisplayMetrics().density);
    content.setPadding(horizontal, 0, horizontal, 0);
    EditText name = new EditText(requireContext());
    name.setSingleLine(true);
    name.setHint(R.string.custom_scheme_name);
    name
      .setText(
        existing != null ? existing.displayName : (importedName == null ? "" : importedName));
    EditText json = new EditText(requireContext());
    json.setHint(R.string.custom_scheme_json);
    json.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
    json
      .setInputType(
        android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
          | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    json.setMinLines(8);
    json.setMaxLines(14);
    json.setText(existing != null ? helper.getCustomColorSchemeJson(existing.name) : importedJson);
    CheckBox dark = new CheckBox(requireContext());
    dark.setText(R.string.custom_scheme_dark);
    dark.setChecked(existing != null && existing.dark);
    CheckBox duplicate = new CheckBox(requireContext());
    duplicate.setText(R.string.custom_scheme_duplicate);
    duplicate.setVisibility(existing == null ? View.GONE : View.VISIBLE);
    content.addView(name);
    content.addView(json);
    content.addView(dark);
    content.addView(duplicate);
    MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
      // .setTitle(existing == null ? R.string.custom_scheme_new : existing.displayName)
      .setTitle(existing == null ? getString(R.string.custom_scheme_new) : existing.displayName)
      .setView(content)
      .setNegativeButton(android.R.string.cancel, null)
      .setPositiveButton(R.string.custom_scheme_save, null);
    if (existing != null) {
      builder.setNeutralButton(R.string.custom_scheme_export, null);
    }
    androidx.appcompat.app.AlertDialog dialog = builder.create();
    dialog.setOnShowListener(ignored -> {
      dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
        String displayName = name.getText().toString().trim();
        boolean saveCopy = existing != null && duplicate.isChecked();
        if (saveCopy && displayName.equals(existing.displayName))
          displayName = displayName + " Copy";
        String id = existing == null || saveCopy
          ? createSchemeId(displayName + (saveCopy ? "-" + System.currentTimeMillis() : ""))
          : existing.name;
        try {
          if (!helper
            .saveCustomColorScheme(id, displayName, dark.isChecked(), json.getText().toString())) {
            throw new IllegalArgumentException("Scheme could not be registered");
          }
          helper.setColorScheme(id);
          setupColorSchemeSpinner(settings);
          refreshEditorColorSchemes();
          Toast.makeText(requireContext(), R.string.custom_scheme_saved, Toast.LENGTH_SHORT).show();
          dialog.dismiss();
        } catch (Exception error) {
          Toast
            .makeText(requireContext(), R.string.custom_scheme_invalid, Toast.LENGTH_LONG)
            .show();
        }
      });
      if (existing != null) {
        dialog
          .getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL)
          .setOnClickListener(v -> {
            pendingExportJson = helper.getCustomColorSchemeJson(existing.name);
            if (pendingExportJson != null)
              exportSchemeLauncher.launch(existing.name + ".json");
          });
      }
    });
    dialog.show();
    if (existing != null) {
      dialog
        .setButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE,
          getString(R.string.custom_scheme_delete), (d, which) -> {
            if (helper.deleteCustomColorScheme(existing.name)) {
              if ("auto".equals(settings.getEditorColorScheme()))
                setupColorSchemeSpinner(settings);
              else if (existing.name.equals(settings.getEditorColorScheme())) {
                helper.setColorScheme("auto");
                setupColorSchemeSpinner(settings);
              }
              refreshEditorColorSchemes();
              Toast
                .makeText(requireContext(), R.string.custom_scheme_deleted, Toast.LENGTH_SHORT)
                .show();
            }
          });
    }
  }
  @NonNull
  private String createSchemeId(@NonNull String displayName) {
    String id = displayName
      .toLowerCase(java.util.Locale.ROOT)
      .replaceAll("[^a-z0-9_-]+", "-")
      .replaceAll("^-+|-+$", "");
    if (id.isEmpty() || !Character.isLetterOrDigit(id.charAt(0)))
      id = "custom-" + id;
    if (id.length() > 40)
      id = id.substring(0, 40);
    return id;
  }
  private void setupEncodingSpinner(@NonNull SettingsRepository settings) {
    String[] labels = { getString(R.string.encoding_auto), getString(R.string.encoding_utf8),
      getString(R.string.encoding_utf16le), getString(R.string.encoding_utf16be) };
    ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
      android.R.layout.simple_spinner_item, labels);
    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    spinnerDefaultEncoding.setAdapter(adapter);
    spinnerDefaultEncoding
      .setSelection(indexOf(ENCODING_VALUES, settings.getDefaultEncoding(), 0), false);
    spinnerDefaultEncoding.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override
      public void onItemSelected(AdapterView<?> parent, View itemView, int position, long id) {
        if (position >= 0 && position < ENCODING_VALUES.length
          && !ENCODING_VALUES[position].equals(settings.getDefaultEncoding())) {
          settings.setDefaultEncoding(ENCODING_VALUES[position]);
        }
      }
      @Override
      public void onNothingSelected(AdapterView<?> parent) {
      }
    });
  }
  private void setupImmediatePreferenceListeners(@NonNull SettingsRepository settings) {
    switchShowLineNumbers.setOnCheckedChangeListener((button, checked) -> {
      settings.setShowLineNumbers(checked);
      refreshEditorSettings();
    });
    switchWordWrap.setOnCheckedChangeListener((button, checked) -> {
      settings.setWordWrap(checked);
      refreshEditorSettings();
    });
    switchUseMonospace.setOnCheckedChangeListener((button, checked) -> {
      settings.setUseMonospace(checked);
      refreshEditorSettings();
    });
    switchAutoIndent.setOnCheckedChangeListener((button, checked) -> {
      settings.setAutoIndent(checked);
      refreshEditorSettings();
    });
    switchHighlightCurrentBlock.setOnCheckedChangeListener((button, checked) -> {
      settings.setHighlightCurrentBlock(checked);
      refreshEditorSettings();
    });
    switchHighlightBracketPairs.setOnCheckedChangeListener((button, checked) -> {
      settings.setHighlightBracketPairs(checked);
      refreshEditorSettings();
    });
    switchStickyScroll.setOnCheckedChangeListener((button, checked) -> {
      settings.setStickyScroll(checked);
      refreshEditorSettings();
    });
    switchAutoSaveOnLeave
      .setOnCheckedChangeListener((button, checked) -> settings.setAutoSaveOnLeave(checked));
    switchRestoreSession
      .setOnCheckedChangeListener((button, checked) -> settings.setRestoreSession(checked));
    switchDefaultReadOnly
      .setOnCheckedChangeListener((button, checked) -> settings.setDefaultReadOnly(checked));
    switchRenderTabsAsSpaces.setOnCheckedChangeListener((button, checked) -> {
      settings.setRenderTabsAsSpaces(checked);
      refreshEditorSettings();
    });
    sliderFontSize.addOnChangeListener((slider, value, fromUser) -> {
      if (!fromUser) {
        return;
      }
      settings.setFontSizeSp(value);
      updateFontSizeLabel(value);
      refreshEditorSettings();
    });
    editTabWidth.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {
      }
      @Override
      public void onTextChanged(CharSequence s, int start, int before, int count) {
      }
      @Override
      public void afterTextChanged(Editable editable) {
        Integer value = parseInt(editable.toString());
        if (value != null && value >= MIN_TAB_WIDTH && value <= MAX_TAB_WIDTH) {
          settings.setTabWidth(value);
          refreshEditorSettings();
        }
      }
    });
    editRecentFilesLimit.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {
      }
      @Override
      public void onTextChanged(CharSequence s, int start, int before, int count) {
      }
      @Override
      public void afterTextChanged(Editable editable) {
        Integer value = parseInt(editable.toString());
        if (value != null && value >= MIN_RECENT_FILES && value <= MAX_RECENT_FILES) {
          settings.setRecentFilesLimit(value);
        }
      }
    });
    editRecentFilesLimit.setOnFocusChangeListener((view, hasFocus) -> {
      if (!hasFocus) {
        applyRecentFilesLimit();
      }
    });
  }
  private void showWhitespaceGuidesDialog(@NonNull SettingsRepository settings) {
    LinearLayout content = new LinearLayout(requireContext());
    content.setOrientation(LinearLayout.VERTICAL);
    int horizontal = (int) (24 * getResources().getDisplayMetrics().density);
    content.setPadding(horizontal, 0, horizontal, 0);
    CheckBox whitespace = new CheckBox(requireContext());
    whitespace.setText(R.string.dialog_title_leading);
    whitespace.setChecked(settings.isShowWhitespace());
    CheckBox separators = new CheckBox(requireContext());
    separators.setText(R.string.dialog_title_line_break);
    separators.setChecked(settings.isShowLineSeparators());
    CheckBox wraps = new CheckBox(requireContext());
    wraps.setText(R.string.dialog_title_soft_wrap);
    wraps.setChecked(settings.isShowSoftWrapIndicators());
    CheckBox blocks = new CheckBox(requireContext());
    blocks.setText(R.string.dialog_title_inner_block);
    blocks.setChecked(settings.isShowCodeBlockLines());
    content.addView(whitespace);
    content.addView(separators);
    content.addView(wraps);
    content.addView(blocks);
    new MaterialAlertDialogBuilder(requireContext())
      .setTitle(R.string.dialog_title_non_symbol)
      .setView(content)
      .setNegativeButton(android.R.string.cancel, null)
      .setPositiveButton(android.R.string.ok, (dialog, which) -> {
        settings.setShowWhitespace(whitespace.isChecked());
        settings.setShowLineSeparators(separators.isChecked());
        settings.setShowSoftWrapIndicators(wraps.isChecked());
        settings.setShowCodeBlockLines(blocks.isChecked());
        refreshEditorSettings();
      })
      .show();
  }
  private void updateFontSizeLabel(float value) {
    if (textFontSizeValue != null) {
      textFontSizeValue.setText(getString(R.string.val_font_size, Math.round(value)));
    }
  }
  @Override
  public void onPause() {
    saveSettings();
    super.onPause();
  }
  private void saveSettings() {
    if (!isAdded() || switchShowLineNumbers == null) {
      return;
    }
    SettingsRepository settings = SettingsRepository.get(requireContext().getApplicationContext());
    settings.setShowLineNumbers(switchShowLineNumbers.isChecked());
    settings.setWordWrap(switchWordWrap.isChecked());
    settings.setUseMonospace(switchUseMonospace.isChecked());
    settings.setAutoIndent(switchAutoIndent.isChecked());
    settings.setHighlightCurrentBlock(switchHighlightCurrentBlock.isChecked());
    settings.setHighlightBracketPairs(switchHighlightBracketPairs.isChecked());
    settings.setStickyScroll(switchStickyScroll.isChecked());
    settings.setAutoSaveOnLeave(switchAutoSaveOnLeave.isChecked());
    settings.setRestoreSession(switchRestoreSession.isChecked());
    settings.setDefaultReadOnly(switchDefaultReadOnly.isChecked());
    settings.setFontSizeSp(sliderFontSize.getValue());
    settings.setTabWidth(parseInt(editTabWidth.getText().toString(), settings.getTabWidth()));
    settings.setRenderTabsAsSpaces(switchRenderTabsAsSpaces.isChecked());
    settings
      .setRecentFilesLimit(
        parseInt(editRecentFilesLimit.getText().toString(), settings.getRecentFilesLimit()));
    applyRecentFilesLimit();
    int themePosition = spinnerTheme.getSelectedItemPosition();
    if (themePosition >= 0 && themePosition < THEME_VALUES.length) {
      settings.setTheme(THEME_VALUES[themePosition]);
    }
    int encodingPosition = spinnerDefaultEncoding.getSelectedItemPosition();
    if (encodingPosition >= 0 && encodingPosition < ENCODING_VALUES.length) {
      settings.setDefaultEncoding(ENCODING_VALUES[encodingPosition]);
    }
    int schemePosition = spinnerEditorColorScheme.getSelectedItemPosition();
    if (schemePosition >= 0 && schemePosition < colorSchemeValues.size()) {
      settings.setEditorColorScheme(colorSchemeValues.get(schemePosition));
    }
  }
  private void applyRecentFilesLimit() {
    if (!isAdded()) {
      return;
    }
    RecentFilesStore.get(requireContext()).trimToLimit();
    if (requireActivity() instanceof MainActivity) {
      ((MainActivity) requireActivity()).refreshDrawer();
    }
  }
  private void refreshEditorSettings() {
    Fragment fragment = getParentFragmentManager().findFragmentByTag("editor_fragment");
    if (fragment instanceof EditorFragment) {
      ((EditorFragment) fragment).applySettingsToAllEditors();
    }
  }
  private void refreshEditorColorSchemes() {
    Fragment fragment = getParentFragmentManager().findFragmentByTag("editor_fragment");
    if (fragment instanceof EditorFragment) {
      ((EditorFragment) fragment).refreshColorSchemeForAllEditors();
    }
  }
  // Empty or partial integer input is expected while a user is typing; these parsers are intentionally silent.
  @Nullable
  private Integer parseInt(@NonNull String value) {
    try {
      return Integer.parseInt(value.trim());
    } catch (Exception ignored) {
      return null;
    }
  }
  private int parseInt(@NonNull String value, int defaultValue) {
    Integer parsed = parseInt(value);
    return parsed == null ? defaultValue : parsed;
  }
  private int indexOf(@NonNull String[] values, @NonNull String current, int fallback) {
    for (int i = 0; i < values.length; i++) {
      if (values[i].equals(current)) {
        return i;
      }
    }
    return fallback;
  }
}
