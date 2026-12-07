package com.ccko.edittxtplus.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.ccko.edittxtplus.R;
import com.google.android.material.switchmaterial.SwitchMaterial;

public class SettingsFragment extends Fragment {
  private static final String[] THEME_VALUES = { "system", "light", "dark" };
  private static final String[] ENCODING_VALUES = { "auto", "UTF-8", "UTF-16LE", "UTF-16BE" };
  private SwitchMaterial switchShowLineNumbers;
  private SwitchMaterial switchWordWrap;
  private EditText editFontSize;
  private SwitchMaterial switchUseMonospace;
  private EditText editTabWidth;
  private SwitchMaterial switchInsertSpacesForTab;
  private SwitchMaterial switchPinchZoomPersists;
  private SwitchMaterial switchAutoSaveOnLeave;
  private SwitchMaterial switchRestoreSession;
  private SwitchMaterial switchDefaultReadOnly;
  private Spinner spinnerTheme;
  private SwitchMaterial switchSymbolBarEnabled;
  private Spinner spinnerDefaultEncoding;
  private EditText editRecentFilesLimit;
  private Button buttonClearHistory;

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
    editTabWidth = view.findViewById(R.id.edit_tab_width);
    switchInsertSpacesForTab = view.findViewById(R.id.switch_insert_spaces_for_tab);
    switchPinchZoomPersists = view.findViewById(R.id.switch_pinch_zoom_persists);
    switchAutoSaveOnLeave = view.findViewById(R.id.switch_auto_save_on_leave);
    switchRestoreSession = view.findViewById(R.id.switch_restore_session);
    switchDefaultReadOnly = view.findViewById(R.id.switch_default_read_only);
    spinnerTheme = view.findViewById(R.id.spinner_theme);
    switchSymbolBarEnabled = view.findViewById(R.id.switch_symbol_bar_enabled);
    spinnerDefaultEncoding = view.findViewById(R.id.spinner_default_encoding);
    editRecentFilesLimit = view.findViewById(R.id.edit_recent_files_limit);
    buttonClearHistory = view.findViewById(R.id.button_clear_history);
    switchShowLineNumbers.setChecked(settings.isShowLineNumbers());
    switchWordWrap.setChecked(settings.isWordWrap());
    editFontSize.setText(String.valueOf(settings.getFontSizeSp()));
    switchUseMonospace.setChecked(settings.isUseMonospace());
    editTabWidth.setText(String.valueOf(settings.getTabWidth()));
    switchInsertSpacesForTab.setChecked(settings.isInsertSpacesForTab());
    switchPinchZoomPersists.setChecked(settings.isPinchZoomPersists());
    switchAutoSaveOnLeave.setChecked(settings.isAutoSaveOnLeave());
    switchRestoreSession.setChecked(settings.isRestoreSession());
    switchDefaultReadOnly.setChecked(settings.isDefaultReadOnly());
    switchSymbolBarEnabled.setChecked(settings.isSymbolBarEnabled());
    editRecentFilesLimit.setText(String.valueOf(settings.getRecentFilesLimit()));
    setupThemeSpinner(settings);
    setupEncodingSpinner(settings);
    buttonClearHistory.setOnClickListener(v -> {
      settings.clearHistory();
      Toast.makeText(requireContext(), getString(R.string.history_cleared), Toast.LENGTH_SHORT).show();
    });
  }
  private void setupThemeSpinner(@NonNull SettingsRepository settings) {
    String[] labels = new String[] { getString(R.string.theme_system), getString(R.string.theme_light), getString(R.string.theme_dark) };
    ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, labels);
    spinnerTheme.setAdapter(adapter);
    spinnerTheme.setSelection(indexOf(THEME_VALUES, settings.getTheme(), 0));
    spinnerTheme.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override
      public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
        if (position >= 0 && position < THEME_VALUES.length) {
          SettingsRepository.applyTheme(THEME_VALUES[position]);
        }
      }
      @Override
      public void onNothingSelected(AdapterView<?> parent) {
      }
    });
  }
  private void setupEncodingSpinner(@NonNull SettingsRepository settings) {
    String[] labels = new String[] { getString(R.string.encoding_auto), getString(R.string.encoding_utf8), getString(R.string.encoding_utf16le),
        getString(R.string.encoding_utf16be) };
    ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, labels);
    spinnerDefaultEncoding.setAdapter(adapter);
    spinnerDefaultEncoding.setSelection(indexOf(ENCODING_VALUES, settings.getDefaultEncoding(), 0));
  }
  @Override
  public void onPause() {
    super.onPause();
    saveSettings();
  }
  private void saveSettings() {
    if (!isAdded())
      return;
    SettingsRepository settings = SettingsRepository.get(requireContext().getApplicationContext());
    settings.setShowLineNumbers(switchShowLineNumbers.isChecked());
    settings.setWordWrap(switchWordWrap.isChecked());
    settings.setFontSizeSp(parseFloat(editFontSize, settings.getFontSizeSp()));
    settings.setUseMonospace(switchUseMonospace.isChecked());
    settings.setTabWidth(parseInt(editTabWidth, settings.getTabWidth()));
    settings.setInsertSpacesForTab(switchInsertSpacesForTab.isChecked());
    settings.setPinchZoomPersists(switchPinchZoomPersists.isChecked());
    settings.setAutoSaveOnLeave(switchAutoSaveOnLeave.isChecked());
    settings.setRestoreSession(switchRestoreSession.isChecked());
    settings.setDefaultReadOnly(switchDefaultReadOnly.isChecked());
    int themePosition = spinnerTheme.getSelectedItemPosition();
    if (themePosition >= 0 && themePosition < THEME_VALUES.length) {
      settings.setTheme(THEME_VALUES[themePosition]);
    }
    settings.setSymbolBarEnabled(switchSymbolBarEnabled.isChecked());
    int encodingPosition = spinnerDefaultEncoding.getSelectedItemPosition();
    if (encodingPosition >= 0 && encodingPosition < ENCODING_VALUES.length) {
      settings.setDefaultEncoding(ENCODING_VALUES[encodingPosition]);
    }
    settings.setRecentFilesLimit(parseInt(editRecentFilesLimit, settings.getRecentFilesLimit()));
  }
  private float parseFloat(@NonNull EditText editText, float defaultValue) {
    try {
      return Float.parseFloat(editText.getText().toString().trim());
    } catch (Exception e) {
      return defaultValue;
    }
  }
  private int parseInt(@NonNull EditText editText, int defaultValue) {
    try {
      return Integer.parseInt(editText.getText().toString().trim());
    } catch (Exception e) {
      return defaultValue;
    }
  }
  private int indexOf(@NonNull String[] values, @NonNull String current, int fallback) {
    for (int i = 0; i < values.length; i++) {
      if (values[i].equals(current))
        return i;
    }
    return fallback;
  }
}
