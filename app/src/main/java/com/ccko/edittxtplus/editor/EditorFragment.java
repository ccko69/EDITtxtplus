package com.ccko.edittxtplus.editor;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import android.widget.PopupMenu;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import com.ccko.edittxtplus.MainActivity;
import com.ccko.edittxtplus.R;
import com.ccko.edittxtplus.files.FileRepository;
import com.ccko.edittxtplus.files.FileRepository.LoadResult;
import com.ccko.edittxtplus.files.RecentFilesStore;
import com.ccko.edittxtplus.files.RecentSearchesStore;
import com.ccko.edittxtplus.model.TabModel;
import com.ccko.edittxtplus.settings.SettingsRepository;
import com.ccko.edittxtplus.syntax.TextMateHelper;
import com.google.android.material.tabs.TabLayout;
import io.github.rosemoe.sora.widget.CodeEditor;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
public class EditorFragment extends Fragment {
  private TabLayout tabLayout;
  private FrameLayout editorContainer;
  private TextView statusBar;
  private View findBar;
  private EditText findInput;
  private EditText replaceInput;
  private CheckBox checkMatchCase;
  private CheckBox checkWholeWord;
  private TabManager tabManager;
  private CodeEditor lastActiveEditor; // track for undo/redo state
  private View findExtendedSection;
  private ImageButton findToggleExpand;
  private TextView findResultCount;
  private boolean isFindExpanded = false;
  private final Map<String, CodeEditor> editorViews = new HashMap<>();
  @Nullable
  private TabModel currentFile;
  private boolean programmaticChange;
  private boolean loading;
  private boolean searchActive;
  @Nullable
  private String lastQuery;
  private ActivityResultLauncher<String[]> openDocumentLauncher;
  private ActivityResultLauncher<String> createDocumentLauncher;
  private final ExecutorService executor = Executors.newSingleThreadExecutor();
  private final Handler mainHandler = new Handler(Looper.getMainLooper());
  @Nullable
  private Typeface monospaceTypeface;

  @Override
  public void onCreate(@Nullable Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    openDocumentLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onDocumentOpened);
    createDocumentLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("*/*"), this::onDocumentCreated);
  }
  @Nullable
  @Override
  public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
    return inflater.inflate(R.layout.fragment_editor, container, false);
  }
  @Override
  public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
    super.onViewCreated(view, savedInstanceState);
    tabLayout = view.findViewById(R.id.tab_layout);
    editorContainer = view.findViewById(R.id.editor_container);
    statusBar = view.findViewById(R.id.status_bar);
    tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
      @Override
      public void onTabSelected(TabLayout.Tab tab) {
        switchToTab((String) tab.getTag());
      }
      @Override
      public void onTabUnselected(TabLayout.Tab tab) {
      }
      @Override
      public void onTabReselected(TabLayout.Tab tab) {
      }
    });
    findBar = view.findViewById(R.id.find_bar);
    findInput = view.findViewById(R.id.find_input);
    replaceInput = view.findViewById(R.id.replace_input);
    findExtendedSection = view.findViewById(R.id.find_extended_section);
    findToggleExpand = view.findViewById(R.id.find_toggle_expand);
    findResultCount = view.findViewById(R.id.find_result_count);
    findToggleExpand.setOnClickListener(v -> {
      isFindExpanded = !isFindExpanded;
      findExtendedSection.setVisibility(isFindExpanded ? View.VISIBLE : View.GONE);
      findToggleExpand.setImageResource(isFindExpanded ? R.drawable.ic_expand_less : R.drawable.ic_expand_more);
    });
    checkMatchCase = view.findViewById(R.id.check_match_case);
    checkWholeWord = view.findViewById(R.id.check_whole_word);
    view.findViewById(R.id.find_close).setOnClickListener(v -> closeFindBar());
    view.findViewById(R.id.find_prev).setOnClickListener(v -> findPrevious());
    view.findViewById(R.id.find_next).setOnClickListener(v -> findNext());
    view.findViewById(R.id.replace_button).setOnClickListener(v -> replaceCurrent());
    view.findViewById(R.id.replace_all_button).setOnClickListener(v -> replaceAll());
    tabManager = new TabManager(requireContext().getApplicationContext());
    setupMenu();
    Bundle args = getArguments();
    Uri pendingUri = null;
    if (args != null) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pendingUri = args.getParcelable("pending_uri", Uri.class);
      } else {
        pendingUri = args.getParcelable("pending_uri");
      }
    }
    if (pendingUri != null) {
      tabManager.clearSavedSession();
      openUriFromIntent(pendingUri);
    } else {
      SettingsRepository settings = SettingsRepository.get(requireContext().getApplicationContext());
      if (tabManager.hasSavedSession() && settings.isRestoreSession()) {
        showRestoreSessionDialog();
      } else {
        tabManager.clearSavedSession();
        createNewEmptyTab();
      }
    }
  }
  @Override
  public void onResume() {
    super.onResume();
    applySettingsToAllEditors();
    updateStatusBar();
  }
  @Override
  public void onPause() {
    super.onPause();
    saveDirtyBuffersToTemp();
    SettingsRepository settings = SettingsRepository.get(requireContext().getApplicationContext());
    if (!isHidden() && settings.isAutoSaveOnLeave()) {
      autoSaveDirtyFileTabs();
    }
    if (tabManager != null) {
      tabManager.saveSession();
    }
  }
  @Override
  public void onHiddenChanged(boolean hidden) {
    super.onHiddenChanged(hidden);
    if (hidden) {
      closeFindBar();
    } else {
      applySettingsToAllEditors();
      updateStatusBar();
    }
    if (isAdded()) {
      requireActivity().invalidateOptionsMenu();
    }
  }
  private void showRestoreSessionDialog() {
    new AlertDialog.Builder(
      requireContext()).setTitle(getString(R.string.restore_session_title)).setMessage(getString(R.string.restore_session_message)).setPositiveButton(getString(R.string.restore), (
        dialog, which) -> {
        tabManager.restoreSession();
        if (tabManager.getTabs().isEmpty()) {
          createNewEmptyTab();
        } else {
          setupTabsUI();
          String activeId = tabManager.getActiveTabId();
          if (activeId == null || tabManager.getTab(activeId) == null) {
            activeId = tabManager.getTabs().get(0).id;
          }
          selectTab(activeId);
        }
      }).setNegativeButton(getString(R.string.start_fresh), (dialog, which) -> {
        tabManager.clearSavedSession();
        createNewEmptyTab();
      }).setCancelable(false).show();
  }
  private void setupTabsUI() {
    tabLayout.removeAllTabs();
    for (TabModel tab : tabManager.getTabs()) {
      TabLayout.Tab t = tabLayout.newTab();
      t.setTag(tab.id);
      bindTabView(t, tab);
      tabLayout.addTab(t, false);
    }
  }
  private void bindTabView(TabLayout.Tab tab, TabModel model) {
    View customView = tab.getCustomView();
    if (customView == null) {
      customView = LayoutInflater.from(requireContext()).inflate(R.layout.view_tab, null);
      tab.setCustomView(customView);
    }
    TextView title = customView.findViewById(R.id.tab_title);
    View dirtyDot = customView.findViewById(R.id.tab_dirty_dot);
    ImageButton closeBtn = customView.findViewById(R.id.tab_close);
    title.setText(model.displayName);
    dirtyDot.setVisibility(model.dirty ? View.VISIBLE : View.GONE);
    closeBtn.setOnClickListener(v -> closeTab(model.id));
  }
  private void updateTabDirtyState(TabModel tab) {
    for (int i = 0; i < tabLayout.getTabCount(); i++) {
      TabLayout.Tab t = tabLayout.getTabAt(i);
      if (t != null && tab.id.equals(t.getTag())) {
        View customView = t.getCustomView();
        if (customView != null) {
          customView.findViewById(R.id.tab_dirty_dot).setVisibility(tab.dirty ? View.VISIBLE : View.GONE);
        }
        break;
      }
    }
  }
  // --- Undo / Redo ---
  private void undo() {
    CodeEditor editor = currentEditor();
    if (editor != null && editor.canUndo()) {
      editor.undo();
      if (isAdded())
        requireActivity().invalidateOptionsMenu();
    }
  }
  private void redo() {
    CodeEditor editor = currentEditor();
    if (editor != null && editor.canRedo()) {
      editor.redo();
      if (isAdded())
        requireActivity().invalidateOptionsMenu();
    }
  }
  // --- Syntax Highlighting ---
  private void showHighlightMenu() {
    if (currentFile == null)
      return;
    View toolbar = requireActivity().findViewById(R.id.toolbar);
    if (toolbar == null)
      return;
    TextMateHelper helper = TextMateHelper.getInstance(requireContext());
    List<TextMateHelper.LanguageEntry> languages = helper.getLanguages();
    PopupMenu popup = new PopupMenu(requireContext(), toolbar);
    popup.getMenu().add(Menu.NONE, 0, 0, getString(R.string.highlight_auto_detect));
    for (int i = 0; i < languages.size(); i++) {
      TextMateHelper.LanguageEntry language = languages.get(i);
      popup.getMenu().add(Menu.NONE, i + 1, i + 1, language.displayName);
    }
    popup.setOnMenuItemClickListener(item -> {
      int itemId = item.getItemId();
      if (itemId == 0) {
        applyHighlight(null);
      } else if (itemId > 0 && itemId <= languages.size()) {
        applyHighlight(languages.get(itemId - 1).name);
      }
      return true;
    });
    popup.show();
  }
  private void applyHighlight(@Nullable String languageName) {
    if (currentFile == null)
      return;
    CodeEditor editor = currentEditor();
    if (editor == null)
      return;
    TextMateHelper helper = TextMateHelper.getInstance(requireContext());
    String appliedLanguageId = helper.applyLanguage(editor, languageName, currentFile.displayName);
    currentFile.highlightLanguage = languageName == null ? null : appliedLanguageId;
    String selectedLanguage = getString(R.string.highlight_auto_detect);
    if (languageName != null) {
      for (TextMateHelper.LanguageEntry entry : helper.getLanguages()) {
        if (entry.name.equals(appliedLanguageId)) {
          selectedLanguage = entry.displayName;
          break;
        }
      }
    }
    toast(getString(R.string.highlight_applied, selectedLanguage));
  }
  private void applyStoredHighlight() {
    if (currentFile == null)
      return;
    if (currentFile.highlightLanguage != null) {
      applyHighlight(currentFile.highlightLanguage);
    } else {
      applyHighlight(null); // auto-detect
    }
  }
  // --- Drawer integration ---
  public void openFileFromDrawer(@NonNull Uri uri, @NonNull String displayName) {
    // Check if already open
    for (TabModel t : tabManager.getTabs()) {
      if (uri.equals(t.uri)) {
        selectTab(t.id);
        return;
      }
    }
    removeDefaultUntitledIfEmpty();
    tryTakePersistablePermissions(uri);
    loading = true;
    FileRepository.get().loadTextAsync(requireContext().getApplicationContext(), uri, new FileRepository.LoadCallback() {
      @Override
      public void onLoaded(@NonNull FileRepository.LoadResult result) {
        if (!isAdded())
          return;
        loading = false;
        if (result.isBinary) {
          new AlertDialog.Builder(
            requireContext()).setTitle(getString(R.string.binary_warning_title)).setMessage(getString(R.string.binary_warning_message)).setPositiveButton(getString(R.string.open_read_only), (
              d, w) -> {
              createNewTabForUri(result.uri, result.displayName, result.charsetName, result.text, true);
            }).setNegativeButton(getString(R.string.cancel), (d, w) -> {
              if (tabManager.getTabs().isEmpty())
                createNewEmptyTab();
            }).setCancelable(false).show();
        } else {
          SettingsRepository settings = SettingsRepository.get(requireContext().getApplicationContext());
          createNewTabForUri(result.uri, result.displayName, result.charsetName, result.text, settings.isDefaultReadOnly());
        }
        // Record in recent files
        RecentFilesStore.get(requireContext()).addFile(result.uri, result.displayName);
        if (requireActivity() instanceof MainActivity) {
          ((MainActivity) requireActivity()).refreshDrawer();
        }
      }
      @Override
      public void onError(@NonNull String message) {
        if (!isAdded())
          return;
        loading = false;
        toast(message);
        if (tabManager.getTabs().isEmpty())
          createNewEmptyTab();
        // Remove from recent files if it failed
        RecentFilesStore.get(requireContext()).removeFile(uri);
        if (requireActivity() instanceof MainActivity) {
          ((MainActivity) requireActivity()).refreshDrawer();
        }
      }
    });
  }
  public void setFindQueryFromDrawer(@NonNull String query) {
    showFindBar();
    if (findInput != null) {
      findInput.setText(query);
      findInput.selectAll();
    }
  }
  private void setupMenu() {
    requireActivity().addMenuProvider(new MenuProvider() {
      @Override
      public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
        menuInflater.inflate(R.menu.menu_main, menu);
      }
      @Override
      public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
        int id = menuItem.getItemId();
        if (id == R.id.action_undo) {
          undo();
          return true;
        }
        if (id == R.id.action_redo) {
          redo();
          return true;
        }
        if (id == R.id.action_new_tab) {
          createNewEmptyTab();
          return true;
        }
        if (id == R.id.action_open) {
          openDocument();
          return true;
        }
        if (id == R.id.action_save) {
          saveDocument();
          return true;
        }
        if (id == R.id.action_save_as) {
          saveDocumentAs();
          return true;
        }
        if (id == R.id.action_find) {
          showFindBar();
          return true;
        }
        if (id == R.id.action_highlight) {
          showHighlightMenu();
          return true;
        }
        if (id == R.id.action_toggle_readonly) {
          toggleReadOnly();
          return true;
        }
        if (id == R.id.action_settings) {
          if (requireActivity() instanceof MainActivity) {
            ((MainActivity) requireActivity()).openSettings();
          }
          return true;
        }
        return false;
      }
      @Override
      public void onPrepareMenu(@NonNull Menu menu) {
        if (isHidden()) {
          menu.clear();
          return;
        }
        MenuItem saveItem = menu.findItem(R.id.action_save);
        if (saveItem != null) {
          boolean canSave = currentFile != null && currentFile.dirty && !currentFile.locked;
          saveItem.setEnabled(canSave);
          if (saveItem.getIcon() != null) {
            saveItem.getIcon().setAlpha(canSave ? 255 : 100);
          }
        }
        MenuItem lockItem = menu.findItem(R.id.action_toggle_readonly);
        if (lockItem != null) {
          if (currentFile == null) {
            lockItem.setEnabled(false);
          } else {
            lockItem.setEnabled(true);
            boolean locked = currentFile.locked;
            lockItem.setIcon(locked ? R.drawable.ic_lock : R.drawable.ic_unlock);
            lockItem.setTitle(locked ? R.string.action_unlock : R.string.action_lock);
          }
        }
        MenuItem undoItem = menu.findItem(R.id.action_undo);
        MenuItem redoItem = menu.findItem(R.id.action_redo);
        if (undoItem != null && redoItem != null) {
          CodeEditor editor = currentEditor();
          if (editor != null) {
            boolean canUndo = editor.canUndo();
            boolean canRedo = editor.canRedo();
            undoItem.setEnabled(canUndo);
            redoItem.setEnabled(canRedo);
            if (undoItem.getIcon() != null)
              undoItem.getIcon().setAlpha(canUndo ? 255 : 100);
            if (redoItem.getIcon() != null)
              redoItem.getIcon().setAlpha(canRedo ? 255 : 100);
          } else {
            undoItem.setEnabled(false);
            redoItem.setEnabled(false);
          }
        }
        MenuItem findItem = menu.findItem(R.id.action_find);
        if (findItem != null) {
          findItem.setEnabled(currentFile != null);
        }
      }
    }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
  }
  private void createNewEmptyTab() {
    SettingsRepository settings = SettingsRepository.get(requireContext().getApplicationContext());
    TabModel tab = new TabModel(null, generateUntitledName());
    tab.charsetName = settings.getResolvedDefaultEncoding();
    tab.locked = settings.isDefaultReadOnly();
    createRecoveryFile(tab);
    tabManager.addTab(tab);
    TabLayout.Tab t = tabLayout.newTab();
    t.setTag(tab.id);
    bindTabView(t, tab);
    tabLayout.addTab(t, true);
  }
  private void createRecoveryFile(@NonNull TabModel tab) {
    try {
      tab.tempFile = tabManager.createTempFileForTab(tab.id);
    } catch (IOException e) {
      android.util.Log.e("EditorFragment", "Unable to create tab recovery file", e);
      toast(getString(R.string.temp_file_create_failed));
    }
  }
  private String generateUntitledName() {
    Set<String> names = new HashSet<>();
    for (TabModel tab : tabManager.getTabs()) {
      names.add(tab.displayName.toLowerCase(Locale.ROOT));
    }
    String base = getString(R.string.untitled_file).toLowerCase(Locale.ROOT);
    if (!names.contains(base)) {
      return getString(R.string.untitled_file);
    }
    int index = 1;
    while (names.contains(base + index)) {
      index++;
    }
    return getString(R.string.untitled_file) + index;
  }
  private void createNewTabForUri(@NonNull Uri uri, @NonNull String displayName, @NonNull String charset, @NonNull String text, boolean locked) {
    TabModel tab = new TabModel(uri, displayName);
    tab.charsetName = charset;
    tab.locked = locked;
    createRecoveryFile(tab);
    tabManager.addTab(tab);
    TabLayout.Tab t = tabLayout.newTab();
    t.setTag(tab.id);
    bindTabView(t, tab);
    tabLayout.addTab(t, true);
    CodeEditor editor = createEditorView(tab);
    editorViews.put(tab.id, editor);
    applyTextToEditor(tab, editor, text);
  }
  public void openUriFromIntent(@NonNull Uri uri) {
    for (TabModel t : tabManager.getTabs()) {
      if (uri.equals(t.uri)) {
        selectTab(t.id);
        return;
      }
    }
    removeDefaultUntitledIfEmpty();
    tryTakePersistablePermissions(uri);
    loading = true;
    FileRepository.get().loadTextAsync(requireContext().getApplicationContext(), uri, new FileRepository.LoadCallback() {
      @Override
      public void onLoaded(@NonNull FileRepository.LoadResult result) {
        if (!isAdded())
          return;
        loading = false;
        if (result.isBinary) {
          new AlertDialog.Builder(
            requireContext()).setTitle(getString(R.string.binary_warning_title)).setMessage(getString(R.string.binary_warning_message)).setPositiveButton(getString(R.string.open_read_only), (
              dialog, which) -> {
              createNewTabForUri(result.uri, result.displayName, result.charsetName, result.text, true);
            }).setNegativeButton(getString(R.string.cancel), (dialog, which) -> {
              RecentFilesStore.get(requireContext()).addFile(result.uri, result.displayName);
              if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).refreshDrawer();
              }
              if (tabManager.getTabs().isEmpty()) {
                createNewEmptyTab();
              }
            }).setCancelable(false).show();
        } else {
          SettingsRepository settings = SettingsRepository.get(requireContext().getApplicationContext());
          createNewTabForUri(result.uri, result.displayName, result.charsetName, result.text, settings.isDefaultReadOnly());
        }
      }
      @Override
      public void onError(@NonNull String message) {
        if (!isAdded())
          return;
        loading = false;
        toast(message);
        if (tabManager.getTabs().isEmpty()) {
          createNewEmptyTab();
        }
      }
    });
  }
  private void removeDefaultUntitledIfEmpty() {
    if (tabManager.getTabs().size() != 1)
      return;
    TabModel tab = tabManager.getTabs().get(0);
    if (tab.uri == null && !tab.dirty && isUntitledName(tab.displayName)) {
      removeTabInternal(tab.id, false);
    }
  }
  private boolean isUntitledName(@NonNull String name) {
    String base = getString(R.string.untitled_file).toLowerCase(Locale.ROOT);
    String lower = name.toLowerCase(Locale.ROOT);
    if (lower.equals(base))
      return true;
    if (lower.startsWith(base)) {
      String suffix = lower.substring(base.length());
      if (suffix.isEmpty())
        return false;
      for (int i = 0; i < suffix.length(); i++) {
        if (!Character.isDigit(suffix.charAt(i)))
          return false;
      }
      return true;
    }
    return false;
  }
  private void switchToTab(String tabId) {
    TabModel tab = tabManager.getTab(tabId);
    if (tab == null)
      return;
    tabManager.setActiveTabId(tabId);
    currentFile = tab;
    CodeEditor editor = editorViews.get(tabId);
    if (editor == null) {
      editor = createEditorView(tab);
      editorViews.put(tabId, editor);
    }
    editorContainer.removeAllViews();
    editorContainer.addView(editor);
    if (!tab.isContentLoaded) {
      loadTabContent(tab, editor);
    } else {
      updateStatusBar();
      requireActivity().invalidateOptionsMenu();
      applyStoredHighlight();
    }
  }
  private void selectTab(String tabId) {
    for (int i = 0; i < tabLayout.getTabCount(); i++) {
      TabLayout.Tab t = tabLayout.getTabAt(i);
      if (t != null && tabId.equals(t.getTag())) {
        t.select();
        return;
      }
    }
  }
  private void closeTab(String tabId) {
    TabModel tab = tabManager.getTab(tabId);
    if (tab == null)
      return;
    if (tab.dirty) {
      new AlertDialog.Builder(
        requireContext()).setTitle(getString(R.string.unsaved_changes_title)).setMessage(getString(R.string.unsaved_changes_message, tab.displayName)).setPositiveButton(getString(R.string.discard), (
          dialog, which) -> performCloseTab(tabId)).setNegativeButton(getString(R.string.cancel), null).show();
    } else {
      performCloseTab(tabId);
    }
  }
  private void performCloseTab(String tabId) {
    removeTabInternal(tabId, true);
  }
  private void removeTabInternal(String tabId, boolean autoCreateIfEmpty) {
    int index = -1;
    for (int i = 0; i < tabManager.getTabs().size(); i++) {
      if (tabManager.getTabs().get(i).id.equals(tabId)) {
        index = i;
        break;
      }
    }
    if (index == -1)
      return;
    tabManager.removeTab(tabId);
    editorViews.remove(tabId);
    for (int i = 0; i < tabLayout.getTabCount(); i++) {
      TabLayout.Tab t = tabLayout.getTabAt(i);
      if (t != null && tabId.equals(t.getTag())) {
        tabLayout.removeTabAt(i);
        break;
      }
    }
    if (tabManager.getTabs().isEmpty()) {
      editorContainer.removeAllViews();
      currentFile = null;
      if (autoCreateIfEmpty) {
        createNewEmptyTab();
      } else {
        updateStatusBar();
      }
    } else {
      int newIndex = Math.min(index, tabManager.getTabs().size() - 1);
      selectTab(tabManager.getTabs().get(newIndex).id);
    }
    if (isAdded()) {
      requireActivity().invalidateOptionsMenu();
    }
  }
  private CodeEditor createEditorView(TabModel tab) {
    CodeEditor editor = new CodeEditor(requireContext());
    SettingsRepository settings = SettingsRepository.get(requireContext().getApplicationContext());
    applyEditorSettings(editor, settings);
    editor.setEditable(!tab.locked);
    EditorDirtyWatcher.attach(editor, () -> programmaticChange || loading, () -> {
      if (!tab.dirty) {
        tab.dirty = true;
        updateTabDirtyState(tab);
        updateStatusBar();
        if (isAdded())
          requireActivity().invalidateOptionsMenu();
      }
    });
    TextMateHelper.getInstance(requireContext()).applyLanguage(editor, tab.highlightLanguage, tab.displayName);
    return editor;
  }
  private void loadTabContent(TabModel tab, CodeEditor editor) {
    loading = true;
    updateStatusBar();
    if (tab.dirty && tab.tempFile != null && tab.tempFile.exists()) {
      executor.execute(() -> {
        try {
          String text = new String(java.nio.file.Files.readAllBytes(tab.tempFile.toPath()), StandardCharsets.UTF_8);
          mainHandler.post(() -> applyTextToEditor(tab, editor, text));
        } catch (IOException e) {
          mainHandler.post(() -> applyTextToEditor(tab, editor, ""));
        }
      });
    } else if (tab.uri != null) {
      FileRepository.get().loadTextAsync(requireContext().getApplicationContext(), tab.uri, new FileRepository.LoadCallback() {
        @Override
        public void onLoaded(@NonNull FileRepository.LoadResult result) {
          tab.charsetName = result.charsetName;
          applyTextToEditor(tab, editor, result.text);
        }
        @Override
        public void onError(@NonNull String message) {
          applyTextToEditor(tab, editor, "");
          toast(message);
        }
      });
    } else {
      applyTextToEditor(tab, editor, "");
    }
  }
  private void applyTextToEditor(TabModel tab, CodeEditor editor, String text) {
    programmaticChange = true;
    editor.setText(text);
    editor.post(() -> {
      programmaticChange = false;
      tab.isContentLoaded = true;
      loading = false;
      updateStatusBar();
      if (isAdded())
        requireActivity().invalidateOptionsMenu();
    });
  }
  private void autoSaveDirtyFileTabs() {
    for (TabModel tab : tabManager.getTabs()) {
      if (!tab.dirty || tab.uri == null || tab.locked) {
        continue;
      }
      CodeEditor editor = editorViews.get(tab.id);
      if (editor == null) {
        continue;
      }
      String text = editor.getText().toString();
      FileRepository.get().saveTextAsync(requireContext().getApplicationContext(), tab.uri, text, tab.charsetName, new FileRepository.SaveCallback() {
        @Override
        public void onSaved(@Nullable String displayName) {
          tab.dirty = false;
          if (tab.tempFile != null && tab.tempFile.exists()) {
            tab.tempFile.delete();
          }
          tab.tempFile = null;
          if (tabManager != null) {
            tabManager.saveSession();
          }
          if (isAdded()) {
            updateTabDirtyState(tab);
            if (currentFile == tab) {
              updateStatusBar();
            }
            requireActivity().invalidateOptionsMenu();
          }
        }
        @Override
        public void onError(@NonNull String message) {
          // The dirty flag and recovery file remain intact for the next restore.
        }
      });
    }
  }
  private void saveDirtyBuffersToTemp() {
    for (TabModel tab : tabManager.getTabs()) {
      if (tab.dirty && editorViews.containsKey(tab.id)) {
        CodeEditor editor = editorViews.get(tab.id);
        if (editor != null) {
          String text = editor.getText().toString();
          if (tab.tempFile == null) {
            try {
              tab.tempFile = tabManager.createTempFileForTab(tab.id);
            } catch (IOException e) {
              android.util.Log.e("EditorFragment", "Unable to create tab recovery file", e);
              continue;
            }
          }
          try (java.io.OutputStreamWriter writer = new java.io.OutputStreamWriter(new java.io.FileOutputStream(tab.tempFile, false),
            java.nio.charset.StandardCharsets.UTF_8)) {
            writer.write(text);
          } catch (IOException e) {
            e.printStackTrace();
          }
        }
      }
    }
  }
  public void openDocument() {
    if (openDocumentLauncher != null) {
      openDocumentLauncher.launch(new String[] { "*/*" });
    }
  }
  private void onDocumentOpened(@Nullable Uri uri) {
    if (uri != null) {
      openUriFromIntent(uri);
      FileRepository.get().loadTextAsync(requireContext().getApplicationContext(), uri, new FileRepository.LoadCallback() {
        @Override
        public void onLoaded(@NonNull FileRepository.LoadResult result) {
          if (!isAdded())
            return;
          RecentFilesStore.get(requireContext()).addFile(result.uri, result.displayName);
          if (requireActivity() instanceof MainActivity) {
            ((MainActivity) requireActivity()).refreshDrawer();
          }
        }
        @Override
        public void onError(@NonNull String message) {
          toast(message);
        }
      });
    }
  }
  public void saveDocument() {
    if (currentFile == null) {
      saveDocumentAs();
      return;
    }
    if (currentFile.locked) {
      toast("File is read-only");
      return;
    }
    CodeEditor editor = editorViews.get(currentFile.id);
    if (editor == null || currentFile.uri == null) {
      saveDocumentAs();
      return;
    }
    final String text = editor.getText().toString();
    statusBar.setText(getString(R.string.status_saving));
    FileRepository.get().saveTextAsync(requireContext().getApplicationContext(), currentFile.uri, text, currentFile.charsetName, new FileRepository.SaveCallback() {
      @Override
      public void onSaved(@Nullable String displayName) {
        if (!isAdded())
          return;
        currentFile.dirty = false;
        if (currentFile.tempFile != null && currentFile.tempFile.exists()) {
          currentFile.tempFile.delete();
        }
        currentFile.tempFile = null;
        updateTabDirtyState(currentFile);
        updateStatusBar();
        requireActivity().invalidateOptionsMenu();
        toast(getString(R.string.file_saved));
      }
      @Override
      public void onError(@NonNull String message) {
        if (!isAdded())
          return;
        updateStatusBar();
        toast(message);
      }
    });
  }
  public void saveDocumentAs() {
    String suggestedName = currentFile != null ? currentFile.displayName : getString(R.string.untitled_file);
    if (createDocumentLauncher != null) {
      createDocumentLauncher.launch(suggestedName);
    }
  }
  private void onDocumentCreated(@Nullable Uri uri) {
    if (uri == null || currentFile == null)
      return;
    tryTakePersistablePermissions(uri);
    CodeEditor editor = editorViews.get(currentFile.id);
    if (editor == null)
      return;
    currentFile.uri = uri;
    final String text = editor.getText().toString();
    statusBar.setText(getString(R.string.status_saving));
    FileRepository.get().saveTextAsync(requireContext().getApplicationContext(), uri, text, currentFile.charsetName, new FileRepository.SaveCallback() {
      @Override
      public void onSaved(@Nullable String displayName) {
        if (!isAdded())
          return;
        currentFile.displayName = displayName != null ? displayName : uri.getLastPathSegment();
        currentFile.dirty = false;
        if (currentFile.tempFile != null && currentFile.tempFile.exists()) {
          currentFile.tempFile.delete();
        }
        currentFile.tempFile = null;
        updateTabDirtyState(currentFile);
        for (int i = 0; i < tabLayout.getTabCount(); i++) {
          TabLayout.Tab t = tabLayout.getTabAt(i);
          if (t != null && currentFile.id.equals(t.getTag())) {
            View v = t.getCustomView();
            if (v != null) {
              TextView title = v.findViewById(R.id.tab_title);
              title.setText(currentFile.displayName);
            }
            break;
          }
        }
        updateStatusBar();
        requireActivity().invalidateOptionsMenu();
        toast(getString(R.string.file_saved));
      }
      @Override
      public void onError(@NonNull String message) {
        if (!isAdded())
          return;
        updateStatusBar();
        toast(message);
      }
    });
  }
  public void toggleReadOnly() {
    if (currentFile == null)
      return;
    currentFile.locked = !currentFile.locked;
    CodeEditor editor = editorViews.get(currentFile.id);
    if (editor != null) {
      editor.setEditable(!currentFile.locked);
    }
    updateStatusBar();
    requireActivity().invalidateOptionsMenu();
    toast(currentFile.locked ? "Read-only enabled" : "Read-only disabled");
  }
  private void tryTakePersistablePermissions(@NonNull Uri uri) {
    try {
      int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
      requireContext().getContentResolver().takePersistableUriPermission(uri, flags);
    } catch (SecurityException ignored) {
    }
  }
  private void updateStatusBar() {
    if (statusBar == null || !isAdded() || currentFile == null) {
      if (statusBar != null && isAdded()) {
        statusBar.setText(getString(R.string.status_ready));
      }
      return;
    }
    String dirtyMark = currentFile.dirty ? " •" : "";
    String lockMark = currentFile.locked ? " [RO]" : "";
    statusBar.setText(currentFile.displayName + dirtyMark + lockMark + " | " + currentFile.charsetName);
  }
  private void toast(@NonNull String message) {
    if (isAdded()) {
      Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
    }
  }
  public void applySettingsToAllEditors() {
    if (!isAdded()) {
      return;
    }
    SettingsRepository settings = SettingsRepository.get(requireContext().getApplicationContext());
    TextMateHelper textMateHelper = TextMateHelper.getInstance(requireContext());
    int nightMode = getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
    textMateHelper.applyApplicationTheme(nightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES);
    for (CodeEditor editor : editorViews.values()) {
      applyEditorSettings(editor, settings);
      textMateHelper.refreshColorScheme(editor);
    }
  }
  public void refreshColorSchemeForAllEditors() {
    if (!isAdded()) {
      return;
    }
    TextMateHelper helper = TextMateHelper.getInstance(requireContext());
    for (CodeEditor editor : editorViews.values()) {
      helper.refreshColorScheme(editor);
    }
  }
  private void applyEditorSettings(@NonNull CodeEditor editor, @NonNull SettingsRepository settings) {
    editor.setLineNumberEnabled(settings.isShowLineNumbers());
    editor.setWordwrap(settings.isWordWrap());
    editor.setTextSize(settings.getFontSizeSp());
    editor.setTabWidth(settings.getTabWidth());
    editor.setTypefaceText(settings.isUseMonospace() ? getMonospaceTypeface() : Typeface.DEFAULT);
  }
  @NonNull
  private Typeface getMonospaceTypeface() {
    if (monospaceTypeface == null) {
      monospaceTypeface = Typeface.createFromAsset(requireContext().getAssets(), "JetBrainsMono-Regular.ttf");
    }
    return monospaceTypeface;
  }
  // --- Find / Replace ---
  private void showFindBar() {
    if (findBar == null || currentFile == null)
      return;
    findBar.setVisibility(View.VISIBLE);
    findInput.requestFocus();
    if (isAdded()) {
      requireActivity().invalidateOptionsMenu();
    }
  }
  private void closeFindBar() {
    if (findBar == null || findBar.getVisibility() != View.VISIBLE)
      return;
    CodeEditor editor = currentEditor();
    if (editor != null) {
      EditorSearchBridge.stop(editor);
    }
    findBar.setVisibility(View.GONE);
    searchActive = false;
    lastQuery = null;
    hideKeyboard();
    if (isAdded()) {
      requireActivity().invalidateOptionsMenu();
    }
  }
  public boolean handleBackBeforeExit() {
    if (findBar != null && findBar.getVisibility() == View.VISIBLE) {
      closeFindBar();
      return true;
    }
    return false;
  }
  private void findNext() {
    CodeEditor editor = currentEditor();
    if (editor == null)
      return;
    String query = findInput.getText().toString();
    if (query.isEmpty())
      return;
    if (!searchActive || !query.equals(lastQuery)) {
      boolean ok = EditorSearchBridge.search(editor, query, checkMatchCase.isChecked(), checkWholeWord.isChecked());
      if (!ok) {
        toast(getString(R.string.search_not_available));
        return;
      }
      searchActive = true;
      lastQuery = query;
      RecentSearchesStore.get(requireContext()).addSearch(query);
      if (requireActivity() instanceof MainActivity) {
        ((MainActivity) requireActivity()).refreshDrawer();
      }
    } else {
      EditorSearchBridge.next(editor);
    }
  }
  private void findPrevious() {
    CodeEditor editor = currentEditor();
    if (editor == null)
      return;
    String query = findInput.getText().toString();
    if (query.isEmpty())
      return;
    if (!searchActive || !query.equals(lastQuery)) {
      boolean ok = EditorSearchBridge.search(editor, query, checkMatchCase.isChecked(), checkWholeWord.isChecked());
      if (!ok) {
        toast(getString(R.string.search_not_available));
        return;
      }
      searchActive = true;
      lastQuery = query;
      RecentSearchesStore.get(requireContext()).addSearch(query);
      if (requireActivity() instanceof MainActivity) {
        ((MainActivity) requireActivity()).refreshDrawer();
      }
    }
    EditorSearchBridge.previous(editor);
  }
  private void replaceCurrent() {
    CodeEditor editor = currentEditor();
    if (editor == null)
      return;
    String query = findInput.getText().toString();
    if (query.isEmpty())
      return;
    if (!searchActive || !query.equals(lastQuery)) {
      boolean ok = EditorSearchBridge.search(editor, query, checkMatchCase.isChecked(), checkWholeWord.isChecked());
      if (!ok) {
        toast(getString(R.string.search_not_available));
        return;
      }
      searchActive = true;
      lastQuery = query;
    }
    EditorSearchBridge.replace(editor, replaceInput.getText().toString());
  }
  private void replaceAll() {
    CodeEditor editor = currentEditor();
    if (editor == null)
      return;
    String query = findInput.getText().toString();
    if (query.isEmpty())
      return;
    if (!searchActive || !query.equals(lastQuery)) {
      boolean ok = EditorSearchBridge.search(editor, query, checkMatchCase.isChecked(), checkWholeWord.isChecked());
      if (!ok) {
        toast(getString(R.string.search_not_available));
        return;
      }
      searchActive = true;
      lastQuery = query;
    }
    EditorSearchBridge.replaceAll(editor, replaceInput.getText().toString());
  }
  @Nullable
  private CodeEditor currentEditor() {
    if (currentFile == null)
      return null;
    return editorViews.get(currentFile.id);
  }
  private void hideKeyboard() {
    if (findBar == null || !isAdded())
      return;
    InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
    if (imm != null) {
      imm.hideSoftInputFromWindow(findBar.getWindowToken(), 0);
    }
  }
  // --- Exit / Session helpers ---
  public boolean hasDirtyTabs() {
    if (tabManager == null)
      return false;
    for (TabModel tab : tabManager.getTabs()) {
      if (tab.dirty)
        return true;
    }
    return false;
  }
  public void saveAllDirtyWithUri(@NonNull Runnable onDone) {
    List<TabModel> toSave = new ArrayList<>();
    for (TabModel tab : tabManager.getTabs()) {
      if (tab.dirty && tab.uri != null && editorViews.containsKey(tab.id)) {
        toSave.add(tab);
      }
    }
    if (toSave.isEmpty()) {
      onDone.run();
      return;
    }
    AtomicInteger remaining = new AtomicInteger(toSave.size());
    for (TabModel tab : toSave) {
      CodeEditor editor = editorViews.get(tab.id);
      if (editor == null || tab.uri == null) {
        if (remaining.decrementAndGet() == 0) {
          mainHandler.post(onDone);
        }
        continue;
      }
      String text = editor.getText().toString();
      FileRepository.get().saveTextAsync(requireContext().getApplicationContext(), tab.uri, text, tab.charsetName, new FileRepository.SaveCallback() {
        @Override
        public void onSaved(@Nullable String displayName) {
          if (remaining.decrementAndGet() == 0) {
            mainHandler.post(onDone);
          }
        }
        @Override
        public void onError(@NonNull String message) {
          if (remaining.decrementAndGet() == 0) {
            mainHandler.post(onDone);
          }
        }
      });
    }
  }
  public void clearSessionForIntentionalExit() {
    if (tabManager != null) {
      tabManager.disableSessionPersistence();
      tabManager.clearSavedSession();
    }
  }
}