package com.ccko.edittxtplus.settings;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.ccko.edittxtplus.MainActivity;
import com.ccko.edittxtplus.R;
import com.ccko.edittxtplus.editor.EditorFragment;
import com.ccko.edittxtplus.files.RecentFilesStore;
import com.ccko.edittxtplus.files.RecentSearchesStore;
import com.ccko.edittxtplus.syntax.TextMateHelper;
import com.google.android.material.switchmaterial.SwitchMaterial;
import java.util.ArrayList;
import java.util.List;
public class SettingsFragment extends Fragment {
  private static final String[] THEME_VALUES = { "system", "light", "dark" };
  private static final String[] ENCODING_VALUES = { "auto", "UTF-8", "UTF-16LE", "UTF-16BE" };
  private static final int MIN_FONT_SIZE_SP = 8;
  private static final int MAX_FONT_SIZE_SP = 48;
  private static final int MIN_TAB_WIDTH = 1;
  private static final int MAX_TAB_WIDTH = 16;
  private static final int MIN_RECENT_FILES = 1;
  private static final int MAX_RECENT_FILES = 100;
  private SwitchMaterial switchShowLineNumbers;
  private SwitchMaterial switchWordWrap;
  private EditText editFontSize;
  private SwitchMaterial switchUseMonospace;
  private SwitchMaterial switchAutoSaveOnLeave;
  private EditText editTabWidth;
  private SwitchMaterial switchRestoreSession;
  private SwitchMaterial switchDefaultReadOnly;
  private Spinner spinnerTheme;
  private Spinner spinnerEditorColorScheme;
  private Spinner spinnerDefaultEncoding;
  private EditText editRecentFilesLimit;
  private Button buttonClearHistory;
  private final List<String> colorSchemeValues = new ArrayList<>();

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
    editFontSize = view.findViewById(R.id.edit_font_size);
    switchUseMonospace = view.findViewById(R.id.switch_use_monospace);
    switchAutoSaveOnLeave = view.findViewById(R.id.switch_auto_save_on_leave);
    editTabWidth = view.findViewById(R.id.edit_tab_width);
    switchRestoreSession = view.findViewById(R.id.switch_restore_session);
    switchDefaultReadOnly = view.findViewById(R.id.switch_default_read_only);
    spinnerTheme = view.findViewById(R.id.spinner_theme);
    spinnerEditorColorScheme = view.findViewById(R.id.spinner_editor_color_scheme);
    spinnerDefaultEncoding = view.findViewById(R.id.spinner_default_encoding);
    editRecentFilesLimit = view.findViewById(R.id.edit_recent_files_limit);
    buttonClearHistory = view.findViewById(R.id.button_clear_history);
    switchShowLineNumbers.setChecked(settings.isShowLineNumbers());
    switchWordWrap.setChecked(settings.isWordWrap());
    editFontSize.setText(String.valueOf(settings.getFontSizeSp()));
    switchUseMonospace.setChecked(settings.isUseMonospace());
    switchAutoSaveOnLeave.setChecked(settings.isAutoSaveOnLeave());
    editTabWidth.setText(String.valueOf(settings.getTabWidth()));
    switchRestoreSession.setChecked(settings.isRestoreSession());
    switchDefaultReadOnly.setChecked(settings.isDefaultReadOnly());
    editRecentFilesLimit.setText(String.valueOf(settings.getRecentFilesLimit()));
    setupThemeSpinner(settings);
    setupColorSchemeSpinner(settings);
    setupEncodingSpinner(settings);
    setupImmediatePreferenceListeners(settings);
    buttonClearHistory.setOnClickListener(v -> {
      RecentFilesStore.get(requireContext()).clearHistory();
      RecentSearchesStore.get(requireContext()).clearSearches();
      if (requireActivity() instanceof MainActivity) {
        ((MainActivity) requireActivity()).refreshDrawer();
      }
      android.widget.Toast.makeText(requireContext(), getString(R.string.history_cleared), android.widget.Toast.LENGTH_SHORT).show();
    });
  }
  private void setupThemeSpinner(@NonNull SettingsRepository settings) {
    String[] labels = { getString(R.string.theme_system), getString(R.string.theme_light), getString(R.string.theme_dark) };
    ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item, labels);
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
    ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item, labels);
    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    spinnerEditorColorScheme.setAdapter(adapter);
    spinnerEditorColorScheme.setSelection(indexOf(colorSchemeValues.toArray(new String[0]), settings.getEditorColorScheme(), 0), false);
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
  private void setupEncodingSpinner(@NonNull SettingsRepository settings) {
    String[] labels = { getString(R.string.encoding_auto), getString(R.string.encoding_utf8), getString(R.string.encoding_utf16le),
      getString(R.string.encoding_utf16be) };
    ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item, labels);
    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    spinnerDefaultEncoding.setAdapter(adapter);
    spinnerDefaultEncoding.setSelection(indexOf(ENCODING_VALUES, settings.getDefaultEncoding(), 0), false);
    spinnerDefaultEncoding.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override
      public void onItemSelected(AdapterView<?> parent, View itemView, int position, long id) {
        if (position >= 0 && position < ENCODING_VALUES.length && !ENCODING_VALUES[position].equals(settings.getDefaultEncoding())) {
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
    switchAutoSaveOnLeave.setOnCheckedChangeListener((button, checked) -> settings.setAutoSaveOnLeave(checked));
    switchRestoreSession.setOnCheckedChangeListener((button, checked) -> settings.setRestoreSession(checked));
    switchDefaultReadOnly.setOnCheckedChangeListener((button, checked) -> settings.setDefaultReadOnly(checked));
    editFontSize.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {
      }
      @Override
      public void onTextChanged(CharSequence s, int start, int before, int count) {
      }
      @Override
      public void afterTextChanged(Editable editable) {
        Float value = parseFloat(editable.toString());
        if (value != null && value >= MIN_FONT_SIZE_SP && value <= MAX_FONT_SIZE_SP) {
          settings.setFontSizeSp(value);
          refreshEditorSettings();
        }
      }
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
    settings.setAutoSaveOnLeave(switchAutoSaveOnLeave.isChecked());
    settings.setRestoreSession(switchRestoreSession.isChecked());
    settings.setDefaultReadOnly(switchDefaultReadOnly.isChecked());
    settings.setFontSizeSp(parseFloat(editFontSize.getText().toString(), settings.getFontSizeSp()));
    settings.setTabWidth(parseInt(editTabWidth.getText().toString(), settings.getTabWidth()));
    settings.setRecentFilesLimit(parseInt(editRecentFilesLimit.getText().toString(), settings.getRecentFilesLimit()));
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
  @Nullable
  private Float parseFloat(@NonNull String value) {
    try {
      return Float.parseFloat(value.trim());
    } catch (Exception ignored) {
      return null;
    }
  }
  private float parseFloat(@NonNull String value, float defaultValue) {
    Float parsed = parseFloat(value);
    return parsed == null ? defaultValue : parsed;
  }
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
