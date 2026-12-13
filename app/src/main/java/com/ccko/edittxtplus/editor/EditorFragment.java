package com.ccko.edittxtplus.editor;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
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
import com.ccko.edittxtplus.files.TextFileReader;
import com.ccko.edittxtplus.model.TabModel;
import com.ccko.edittxtplus.settings.SettingsRepository;
import com.ccko.edittxtplus.syntax.TextMateHelper;
import com.google.android.material.tabs.TabLayout;
import io.github.rosemoe.sora.event.ContentChangeEvent;
import io.github.rosemoe.sora.event.SelectionChangeEvent;
import io.github.rosemoe.sora.widget.CodeEditor;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
public class EditorFragment extends Fragment {
  private TabLayout tabLayout;
  private FrameLayout editorContainer;
  private TextView statusBar;
  private View extraKeyboard;
  private View extraCopyButton;
  private final List<View> extraKeyboardButtons = new ArrayList<>();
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
  private final Map<String, Runnable> recoveryCallbacks = new HashMap<>();
  private final ConcurrentHashMap<String, AtomicLong> recoveryVersions = new ConcurrentHashMap<>();
  private boolean searchActive;
  @Nullable
  private String lastQuery;
  private ActivityResultLauncher<String[]> openDocumentLauncher;
  private ActivityResultLauncher<String> createDocumentLauncher;
  private final ExecutorService executor = Executors.newSingleThreadExecutor();
  private final Handler mainHandler = new Handler(Looper.getMainLooper());
  private final Runnable statusRefreshRunnable = this::updateStatusBar;
  private final Deque<Runnable> pendingViewActions = new ArrayDeque<>();
  private boolean restoreDecisionPending;
  @Nullable
  private Typeface monospaceTypeface;

  @Override
  public void onCreate(@Nullable Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    openDocumentLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(),
      this::onDocumentOpened);
    createDocumentLauncher = registerForActivityResult(
      new ActivityResultContracts.CreateDocument("*/*"), this::onDocumentCreated);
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
    extraKeyboard = view.findViewById(R.id.extra_keyboard);
    setupExtraKeyboard(view);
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
      findToggleExpand
        .setImageResource(isFindExpanded ? R.drawable.ic_expand_less : R.drawable.ic_expand_more);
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
    int pendingFlags = 0;
    if (args != null) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pendingUri = args.getParcelable("pending_uri", Uri.class);
      } else {
        pendingUri = args.getParcelable("pending_uri");
      }
      pendingFlags = args.getInt("pending_uri_flags", 0);
    }
    if (pendingUri != null) {
      final Uri requestedUri = pendingUri;
      final int requestedFlags = pendingFlags;
      Runnable openPendingUri = () -> openUriFromIntent(requestedUri, requestedFlags);
      if (tabManager.hasSavedSession()) {
        // Never silently discard a recoverable session when another app launches a file.
        restoreDecisionPending = true;
        showRestoreSessionDialog(openPendingUri);
      } else {
        openPendingUri.run();
        drainPendingViewActions();
      }
    } else {
      SettingsRepository settings = SettingsRepository
        .get(requireContext().getApplicationContext());
      if (tabManager.hasSavedSession() && settings.isRestoreSession()) {
        restoreDecisionPending = true;
        showRestoreSessionDialog(null);
      } else {
        tabManager.clearSavedSession();
        createNewEmptyTab();
        drainPendingViewActions();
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
  public void onDestroyView() {
    saveDirtyBuffersToTemp();
    mainHandler.removeCallbacks(statusRefreshRunnable);
    for (Runnable callback : recoveryCallbacks.values()) {
      mainHandler.removeCallbacks(callback);
    }
    recoveryCallbacks.clear();
    if (tabManager != null) {
      tabManager.saveSession();
    }
    for (Map.Entry<String, CodeEditor> entry : editorViews.entrySet()) {
      TabModel tab = tabManager != null ? tabManager.getTab(entry.getKey()) : null;
      if (tab != null) {
        tab.isContentLoaded = false;
        tab.isLoading = false;
        tab.isProgrammaticChange = false;
      }
      CodeEditor editor = entry.getValue();
      if (editor.getParent() instanceof ViewGroup) {
        ((ViewGroup) editor.getParent()).removeView(editor);
      }
      editor.release();
    }
    editorViews.clear();
    lastActiveEditor = null;
    tabLayout = null;
    editorContainer = null;
    statusBar = null;
    extraKeyboard = null;
    extraCopyButton = null;
    extraKeyboardButtons.clear();
    findBar = null;
    findInput = null;
    replaceInput = null;
    checkMatchCase = null;
    checkWholeWord = null;
    findExtendedSection = null;
    findToggleExpand = null;
    findResultCount = null;
    super.onDestroyView();
  }
  @Override
  public void onDestroy() {
    executor.shutdownNow();
    super.onDestroy();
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
  private void showRestoreSessionDialog(@Nullable Runnable afterDecision) {
    new AlertDialog.Builder(requireContext())
      .setTitle(getString(R.string.restore_session_title))
      .setMessage(getString(R.string.restore_session_message))
      .setPositiveButton(getString(R.string.restore), (dialog, which) -> {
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
        restoreDecisionPending = false;
        if (afterDecision != null) {
          afterDecision.run();
        }
        drainPendingViewActions();
      })
      .setNegativeButton(getString(R.string.start_fresh), (dialog, which) -> {
        tabManager.clearSavedSession();
        createNewEmptyTab();
        restoreDecisionPending = false;
        if (afterDecision != null) {
          afterDecision.run();
        }
        drainPendingViewActions();
      })
      .setCancelable(false)
      .show();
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
    if (tabLayout == null) {
      return;
    }
    for (int i = 0; i < tabLayout.getTabCount(); i++) {
      TabLayout.Tab t = tabLayout.getTabAt(i);
      if (t != null && tab.id.equals(t.getTag())) {
        View customView = t.getCustomView();
        if (customView != null) {
          customView
            .findViewById(R.id.tab_dirty_dot)
            .setVisibility(tab.dirty ? View.VISIBLE : View.GONE);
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
    if (restoreDecisionPending || !isEditorViewReady()) {
      queueViewAction(() -> openFileFromDrawer(uri, displayName));
      return;
    }
    // Check if already open
    for (TabModel t : tabManager.getTabs()) {
      if (uri.equals(t.uri)) {
        selectTab(t.id);
        return;
      }
    }
    removeDefaultUntitledIfEmpty();
    tryTakePersistablePermissions(uri, null);
    FileRepository
      .get()
      .loadTextAsync(requireContext().getApplicationContext(), uri,
        new FileRepository.LoadCallback() {
          @Override
          public void onLoaded(@NonNull FileRepository.LoadResult result) {
            if (!isAdded()) {
              return;
            }
            if (restoreDecisionPending || !isEditorViewReady()) {
              queueViewAction(() -> onLoaded(result));
              return;
            }
            if (result.isBinary) {
              new AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.binary_warning_title))
                .setMessage(getString(R.string.binary_warning_message))
                .setPositiveButton(getString(R.string.open_read_only), (d, w) -> {
                  createNewTabForUri(result.uri, result.displayName, result.charsetName,
                    result.text, true);
                })
                .setNegativeButton(getString(R.string.cancel), (d, w) -> {
                  if (tabManager.getTabs().isEmpty())
                    createNewEmptyTab();
                })
                .setCancelable(false)
                .show();
            } else {
              SettingsRepository settings = SettingsRepository
                .get(requireContext().getApplicationContext());
              createNewTabForUri(result.uri, result.displayName, result.charsetName, result.text,
                settings.isDefaultReadOnly());
            }
            // Record in recent files
            RecentFilesStore.get(requireContext()).addFile(result.uri, result.displayName);
            if (requireActivity() instanceof MainActivity) {
              ((MainActivity) requireActivity()).refreshDrawer();
            }
          }
          @Override
          public void onError(@NonNull String message) {
            if (!isAdded()) {
              return;
            }
            if (restoreDecisionPending || !isEditorViewReady()) {
              queueViewAction(() -> onError(message));
              return;
            }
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
    // Content is already loaded by the caller; the tab-selection listener must not read it again.
    tab.isContentLoaded = true;
    tabManager.addTab(tab);
    TabLayout.Tab t = tabLayout.newTab();
    t.setTag(tab.id);
    bindTabView(t, tab);
    tabLayout.addTab(t, true);
    CodeEditor editor = editorViews.get(tab.id);
    if (editor == null) {
      switchToTab(tab.id);
      editor = editorViews.get(tab.id);
    }
    if (editor != null) {
      applyTextToEditor(tab, editor, text);
    } else {
      Log.e("EditorFragment", "Unable to create editor for opened tab " + tab.id);
    }
  }
  public void openUriFromIntent(@NonNull Uri uri) {
    openUriFromIntentInternal(uri, null);
  }
  public void openUriFromIntent(@NonNull Uri uri, int intentFlags) {
    openUriFromIntentInternal(uri, intentFlags);
  }
  private void openUriFromIntentInternal(@NonNull Uri uri, @Nullable Integer intentFlags) {
    if (restoreDecisionPending || !isEditorViewReady()) {
      queueViewAction(() -> openUriFromIntentInternal(uri, intentFlags));
      return;
    }
    for (TabModel t : tabManager.getTabs()) {
      if (uri.equals(t.uri)) {
        selectTab(t.id);
        return;
      }
    }
    removeDefaultUntitledIfEmpty();
    tryTakePersistablePermissions(uri, intentFlags);
    FileRepository
      .get()
      .loadTextAsync(requireContext().getApplicationContext(), uri,
        new FileRepository.LoadCallback() {
          @Override
          public void onLoaded(@NonNull FileRepository.LoadResult result) {
            if (!isAdded()) {
              return;
            }
            if (restoreDecisionPending || !isEditorViewReady()) {
              queueViewAction(() -> onLoaded(result));
              return;
            }
            if (result.isBinary) {
              new AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.binary_warning_title))
                .setMessage(getString(R.string.binary_warning_message))
                .setPositiveButton(getString(R.string.open_read_only), (dialog, which) -> {
                  createNewTabForUri(result.uri, result.displayName, result.charsetName,
                    result.text, true);
                })
                .setNegativeButton(getString(R.string.cancel), (dialog, which) -> {
                  RecentFilesStore.get(requireContext()).addFile(result.uri, result.displayName);
                  if (requireActivity() instanceof MainActivity) {
                    ((MainActivity) requireActivity()).refreshDrawer();
                  }
                  if (tabManager.getTabs().isEmpty()) {
                    createNewEmptyTab();
                  }
                })
                .setCancelable(false)
                .show();
            } else {
              SettingsRepository settings = SettingsRepository
                .get(requireContext().getApplicationContext());
              createNewTabForUri(result.uri, result.displayName, result.charsetName, result.text,
                settings.isDefaultReadOnly());
            }
            RecentFilesStore.get(requireContext()).addFile(result.uri, result.displayName);
            if (requireActivity() instanceof MainActivity) {
              ((MainActivity) requireActivity()).refreshDrawer();
            }
          }
          @Override
          public void onError(@NonNull String message) {
            if (!isAdded()) {
              return;
            }
            if (restoreDecisionPending || !isEditorViewReady()) {
              queueViewAction(() -> onError(message));
              return;
            }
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

  private static final int EXTRA_DUPLICATE = 1;
  private static final int EXTRA_COPY = 2;
  private static final int EXTRA_DELETE = 3;
  private static final int EXTRA_COMMENT = 4;
  private static final int EXTRA_MOVE_UP = 5;
  private static final int EXTRA_MOVE_DOWN = 6;
  private static final int EXTRA_INDENT = 7;
  private static final int EXTRA_UNINDENT = 8;

  private void setupExtraKeyboard(@NonNull View root) {
    bindExtraKeyboardButton(root, R.id.extra_duplicate, EXTRA_DUPLICATE);
    bindExtraKeyboardButton(root, R.id.extra_copy, EXTRA_COPY);
    bindExtraKeyboardButton(root, R.id.extra_delete, EXTRA_DELETE);
    bindExtraKeyboardButton(root, R.id.extra_comment, EXTRA_COMMENT);
    bindExtraKeyboardButton(root, R.id.extra_move_up, EXTRA_MOVE_UP);
    bindExtraKeyboardButton(root, R.id.extra_move_down, EXTRA_MOVE_DOWN);
    bindExtraKeyboardButton(root, R.id.extra_indent, EXTRA_INDENT);
    bindExtraKeyboardButton(root, R.id.extra_unindent, EXTRA_UNINDENT);
    updateExtraKeyboardState();
  }
  private void bindExtraKeyboardButton(@NonNull View root, int viewId, int action) {
    View button = root.findViewById(viewId);
    if (button == null)
      return;
    button.setOnClickListener(v -> runExtraKeyboardAction(action));
    extraKeyboardButtons.add(button);
    if (action == EXTRA_COPY) {
      extraCopyButton = button;
    }
  }
  private void updateExtraKeyboardState() {
    boolean contentReady = currentFile != null && currentFile.isContentLoaded
      && !currentFile.isLoading && currentEditor() != null;
    boolean canEdit = contentReady && !currentFile.locked;
    for (View button : extraKeyboardButtons) {
      button.setEnabled(canEdit);
    }
    if (extraCopyButton != null) {
      extraCopyButton.setEnabled(contentReady);
    }
  }
  private void runExtraKeyboardAction(int action) {
    TabModel tab = currentFile;
    CodeEditor editor = currentEditor();
    if (tab == null || editor == null || tab.isLoading || !tab.isContentLoaded
      || (tab.locked && action != EXTRA_COPY)) {
      updateExtraKeyboardState();
      return;
    }
    try {
      switch (action) {
        case EXTRA_DUPLICATE:
          ExtraKeyboardCommands.duplicate(editor);
          break;
        case EXTRA_COPY:
          ExtraKeyboardCommands.copy(editor);
          break;
        case EXTRA_DELETE:
          ExtraKeyboardCommands.delete(editor);
          break;
        case EXTRA_COMMENT:
          ExtraKeyboardCommands.toggleComment(editor, tab.highlightLanguage, tab.displayName);
          break;
        case EXTRA_MOVE_UP:
          ExtraKeyboardCommands.moveUp(editor);
          break;
        case EXTRA_MOVE_DOWN:
          ExtraKeyboardCommands.moveDown(editor);
          break;
        case EXTRA_INDENT:
          ExtraKeyboardCommands.indent(editor, requireContext());
          break;
        case EXTRA_UNINDENT:
          ExtraKeyboardCommands.unindent(editor, requireContext());
          break;
        default:
          return;
      }
      updateStatusBar();
    } catch (RuntimeException error) {
      Log.e("EditorFragment", "Extra keyboard action failed", error);
      if (isAdded()) {
        toast(getString(R.string.extra_keyboard_action_failed));
      }
    }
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
    if (editorContainer == null) {
      return;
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
      new AlertDialog.Builder(requireContext())
        .setTitle(getString(R.string.unsaved_changes_title))
        .setMessage(getString(R.string.unsaved_changes_message, tab.displayName))
        .setPositiveButton(getString(R.string.discard), (dialog, which) -> performCloseTab(tabId))
        .setNegativeButton(getString(R.string.cancel), null)
        .show();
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
    AtomicLong recoveryVersion = recoveryVersions.get(tabId);
    if (recoveryVersion != null) {
      recoveryVersion.incrementAndGet();
    }
    Runnable pendingRecovery = recoveryCallbacks.remove(tabId);
    if (pendingRecovery != null) {
      mainHandler.removeCallbacks(pendingRecovery);
    }
    CodeEditor removedEditor = editorViews.remove(tabId);
    if (removedEditor != null) {
      if (lastActiveEditor == removedEditor) {
        lastActiveEditor = null;
      }
      if (removedEditor.getParent() instanceof ViewGroup) {
        ((ViewGroup) removedEditor.getParent()).removeView(removedEditor);
      }
      removedEditor.release();
    }
    tabManager.removeTab(tabId);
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
    EditorDirtyWatcher.attach(editor, () -> tab.isProgrammaticChange || tab.isLoading, () -> {
      if (!tab.dirty) {
        tab.dirty = true;
        updateTabDirtyState(tab);
        updateStatusBar();
        if (isAdded())
          requireActivity().invalidateOptionsMenu();
      }
      scheduleRecoverySnapshot(tab, editor);
    });
    editor.subscribeAlways(SelectionChangeEvent.class, event -> scheduleStatusBarUpdate());
    editor.subscribeAlways(ContentChangeEvent.class, event -> scheduleStatusBarUpdate());
    TextMateHelper
      .getInstance(requireContext())
      .applyLanguage(editor, tab.highlightLanguage, tab.displayName);
    return editor;
  }
  private void loadTabContent(@NonNull TabModel tab, @NonNull CodeEditor editor) {
    tab.isLoading = true;
    // Do not accept edits that would be overwritten by the asynchronous initial load.
    editor.setEditable(false);
    updateStatusBar();
    if (tab.dirty) {
      executor.execute(() -> {
        String recovered = tabManager.readRecoverySnapshot(tab.id);
        if (recovered == null && tab.tempFile != null && tab.tempFile.isFile()) {
          try (FileInputStream input = new FileInputStream(tab.tempFile)) {
            recovered = TextFileReader
              .read(input, StandardCharsets.UTF_8, TextFileReader.DEFAULT_MAX_BYTES).text;
          } catch (IOException e) {
            Log.e("EditorFragment", "Unable to read legacy recovery file for tab " + tab.id, e);
          }
        }
        final String snapshot = recovered;
        mainHandler.post(() -> {
          if (!isCurrentTabEditor(tab, editor)) {
            return;
          }
          if (snapshot != null) {
            applyTextToEditor(tab, editor, snapshot);
          } else if (tab.uri != null) {
            loadOriginalFileIntoEditor(tab, editor, true);
          } else {
            clearRecoverySnapshot(tab);
            tab.dirty = false;
            updateTabDirtyState(tab);
            tabManager.saveSession();
            toast(getString(R.string.recovery_snapshot_missing_untitled, tab.displayName));
            applyTextToEditor(tab, editor, "");
          }
        });
      });
    } else if (tab.uri != null) {
      loadOriginalFileIntoEditor(tab, editor, false);
    } else {
      applyTextToEditor(tab, editor, "");
    }
  }
  /** Loads a tab's saved URI into its existing editor; it never creates or selects another tab. */
  private void loadOriginalFileIntoEditor(@NonNull TabModel tab, @NonNull CodeEditor editor, boolean recoveryWasMissing) {
    Uri uri = tab.uri;
    if (uri == null) {
      applyTextToEditor(tab, editor, "");
      return;
    }
    FileRepository
      .get()
      .loadTextAsync(requireContext().getApplicationContext(), uri,
        new FileRepository.LoadCallback() {
          @Override
          public void onLoaded(@NonNull LoadResult result) {
            if (!isAdded()) {
              return;
            }
            if (!isCurrentTabEditor(tab, editor)) {
              return;
            }
            tab.charsetName = result.charsetName;
            if (result.displayName != null && !result.displayName.trim().isEmpty()) {
              tab.displayName = result.displayName;
              updateTabTitle(tab);
            }
            if (result.isBinary) {
              tab.locked = true;
              editor.setEditable(false);
              Log
                .w("EditorFragment",
                  "A restored document is now detected as binary; opened read-only for tab "
                    + tab.id);
            } else {
              editor.setEditable(!tab.locked);
            }
            if (recoveryWasMissing) {
              clearRecoverySnapshot(tab);
              tab.dirty = false;
              updateTabDirtyState(tab);
              tabManager.saveSession();
              toast(getString(R.string.recovery_snapshot_missing, tab.displayName));
            }
            applyTextToEditor(tab, editor, result.text);
          }
          @Override
          public void onError(@NonNull String message) {
            if (!isAdded()) {
              return;
            }
            if (!isCurrentTabEditor(tab, editor)) {
              return;
            }
            tab.isLoading = false;
            tab.isContentLoaded = false;
            updateStatusBar();
            Log
              .e("EditorFragment",
                "Unable to load saved source for tab " + tab.id + ": " + message);
            toast(message);
          }
        });
  }
  private void applyTextToEditor(@NonNull TabModel tab, @NonNull CodeEditor editor, @NonNull String text) {
    tab.isProgrammaticChange = true;
    editor.setText(text);
    editor.setEditable(!tab.locked);
    editor.post(() -> {
      if (!isCurrentTabEditor(tab, editor)) {
        return;
      }
      tab.isProgrammaticChange = false;
      tab.isLoading = false;
      tab.isContentLoaded = true;
      updateStatusBar();
      if (isEditorViewReady()) {
        requireActivity().invalidateOptionsMenu();
      }
    });
  }
  private boolean isEditorViewReady() {
    return isAdded() && getView() != null && tabManager != null && tabLayout != null
      && editorContainer != null && statusBar != null;
  }
  private boolean isCurrentTabEditor(@NonNull TabModel tab, @NonNull CodeEditor editor) {
    return isEditorViewReady() && tabManager.getTab(tab.id) == tab
      && editorViews.get(tab.id) == editor;
  }
  private void queueViewAction(@NonNull Runnable action) {
    if (!isAdded()) {
      return;
    }
    if (isEditorViewReady() && !restoreDecisionPending) {
      action.run();
    } else {
      pendingViewActions.addLast(action);
    }
  }
  private void drainPendingViewActions() {
    if (!isEditorViewReady() || restoreDecisionPending) {
      return;
    }
    while (!pendingViewActions.isEmpty()) {
      pendingViewActions.removeFirst().run();
    }
  }
  private void updateTabTitle(@NonNull TabModel tab) {
    if (tabLayout == null) {
      return;
    }
    for (int i = 0; i < tabLayout.getTabCount(); i++) {
      TabLayout.Tab item = tabLayout.getTabAt(i);
      if (item != null && tab.id.equals(item.getTag()) && item.getCustomView() != null) {
        TextView title = item.getCustomView().findViewById(R.id.tab_title);
        title.setText(tab.displayName);
        return;
      }
    }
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
      FileRepository
        .get()
        .saveTextAsync(requireContext().getApplicationContext(), tab.uri, text, tab.charsetName,
          new FileRepository.SaveCallback() {
            @Override
            public void onSaved(@Nullable String displayName) {
              finishSaveForTab(tab, editor, text);
              if (tabManager != null) {
                tabManager.saveSession();
              }
            }
            @Override
            public void onError(@NonNull String message) {
              // Keep the dirty flag and recovery snapshot; auto-save failures are not destructive.
              Log
                .e("EditorFragment",
                  "Auto-save failed for tab " + tab.id + "; recovery data retained: " + message);
            }
          });
    }
  }
  private boolean finishSaveForTab(@NonNull TabModel tab, @NonNull CodeEditor editor, @NonNull String savedText) {
    if (tabManager == null || tabManager.getTab(tab.id) != tab) {
      return false;
    }
    CodeEditor liveEditor = editorViews.get(tab.id);
    boolean unchanged = liveEditor == null || liveEditor.getText().toString().equals(savedText);
    if (unchanged) {
      tab.dirty = false;
      clearRecoverySnapshot(tab);
    } else {
      tab.dirty = true;
      scheduleRecoverySnapshot(tab, liveEditor);
    }
    if (isEditorViewReady()) {
      updateTabDirtyState(tab);
      if (currentFile == tab) {
        updateStatusBar();
      }
      requireActivity().invalidateOptionsMenu();
    }
    return unchanged;
  }
  private void clearRecoverySnapshot(@NonNull TabModel tab) {
    AtomicLong version = recoveryVersions.computeIfAbsent(tab.id, key -> new AtomicLong());
    version.incrementAndGet();
    Runnable pending = recoveryCallbacks.remove(tab.id);
    if (pending != null) {
      mainHandler.removeCallbacks(pending);
    }
    if (tabManager != null) {
      tabManager.deleteRecoverySnapshot(tab.id);
    }
    File legacyTempFile = tab.tempFile;
    if (legacyTempFile != null && legacyTempFile.isFile() && !legacyTempFile.delete()) {
      Log.w("EditorFragment", "Unable to delete obsolete recovery file for tab " + tab.id);
    }
    tab.tempFile = null;
  }
  private void scheduleRecoverySnapshot(@NonNull TabModel tab, @NonNull CodeEditor editor) {
    AtomicLong version = recoveryVersions.computeIfAbsent(tab.id, key -> new AtomicLong());
    version.incrementAndGet();
    if (!recoveryCallbacks.containsKey(tab.id)) {
      scheduleRecoverySnapshotTick(tab, editor);
    }
  }
  private void scheduleRecoverySnapshotTick(@NonNull TabModel tab, @NonNull CodeEditor editor) {
    Runnable callback = () -> {
      recoveryCallbacks.remove(tab.id);
      if (editorViews.get(tab.id) != editor || !tab.dirty) {
        return;
      }
      AtomicLong version = recoveryVersions.computeIfAbsent(tab.id, key -> new AtomicLong());
      long snapshotVersion = version.get();
      String snapshot = editor.getText().toString();
      if (!executor.isShutdown()) {
        try {
          TabManager snapshotManager = tabManager;
          if (snapshotManager == null) {
            return;
          }
          executor.execute(() -> {
            boolean written = snapshotManager
              .writeRecoverySnapshotIf(tab.id, snapshot,
                () -> version.get() == snapshotVersion && tab.dirty);
            if (!written && version.get() == snapshotVersion && tab.dirty) {
              Log.e("EditorFragment", "Recovery snapshot was not written for tab " + tab.id);
            }
          });
        } catch (java.util.concurrent.RejectedExecutionException e) {
          Log
            .w("EditorFragment",
              "Recovery snapshot scheduling was rejected during teardown for tab " + tab.id, e);
        }
      }
    };
    recoveryCallbacks.put(tab.id, callback);
    mainHandler.postDelayed(callback, 1000L);
  }
  private void saveDirtyBuffersToTemp() {
    if (tabManager == null) {
      return;
    }
    for (TabModel tab : tabManager.getTabs()) {
      if (!tab.dirty) {
        continue;
      }
      AtomicLong version = recoveryVersions.computeIfAbsent(tab.id, key -> new AtomicLong());
      version.incrementAndGet(); // invalidate any older background snapshot
      Runnable pending = recoveryCallbacks.remove(tab.id);
      if (pending != null) {
        mainHandler.removeCallbacks(pending);
      }
      CodeEditor editor = editorViews.get(tab.id);
      if (editor != null) {
        String text = editor.getText().toString();
        try {
          if (tab.tempFile == null) {
            tab.tempFile = tabManager.createTempFileForTab(tab.id);
          }
          if (!tabManager.writeRecoverySnapshot(tab.id, text)) {
            Log.e("EditorFragment", "Internal recovery snapshot failed for tab " + tab.id);
          }
        } catch (IOException e) {
          Log.e("EditorFragment", "Unable to prepare recovery snapshot for tab " + tab.id, e);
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
      // The public open path queues the request if Android recreates the fragment view.
      openUriFromIntent(uri);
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
    final TabModel savingTab = currentFile;
    final Uri savingUri = savingTab.uri;
    final String text = editor.getText().toString();
    if (statusBar != null) {
      statusBar.setText(getString(R.string.status_saving));
    }
    FileRepository
      .get()
      .saveTextAsync(requireContext().getApplicationContext(), savingUri, text,
        savingTab.charsetName, new FileRepository.SaveCallback() {
          @Override
          public void onSaved(@Nullable String displayName) {
            boolean fullySaved = finishSaveForTab(savingTab, editor, text);
            if (tabManager != null) {
              tabManager.saveSession();
            }
            if (isEditorViewReady()) {
              toast(fullySaved ? getString(R.string.file_saved)
                : getString(R.string.file_saved_with_new_changes));
            }
          }
          @Override
          public void onError(@NonNull String message) {
            if (isEditorViewReady()) {
              updateStatusBar();
              toast(message);
            }
          }
        });
  }
  public void saveDocumentAs() {
    String suggestedName = currentFile != null ? currentFile.displayName
      : getString(R.string.untitled_file);
    if (createDocumentLauncher != null) {
      createDocumentLauncher.launch(suggestedName);
    }
  }
  private void onDocumentCreated(@Nullable Uri uri) {
    if (uri != null && !isEditorViewReady()) {
      queueViewAction(() -> onDocumentCreated(uri));
      return;
    }
    if (uri == null || currentFile == null)
      return;
    tryTakePersistablePermissions(uri, null);
    final TabModel savingTab = currentFile;
    CodeEditor editor = editorViews.get(savingTab.id);
    if (editor == null)
      return;
    savingTab.uri = uri;
    final String text = editor.getText().toString();
    if (statusBar != null) {
      statusBar.setText(getString(R.string.status_saving));
    }
    FileRepository
      .get()
      .saveTextAsync(requireContext().getApplicationContext(), uri, text, savingTab.charsetName,
        new FileRepository.SaveCallback() {
          @Override
          public void onSaved(@Nullable String displayName) {
            savingTab.displayName = displayName != null ? displayName : uri.getLastPathSegment();
            boolean fullySaved = finishSaveForTab(savingTab, editor, text);
            if (tabManager != null) {
              tabManager.saveSession();
            }
            if (isEditorViewReady()) {
              updateTabTitle(savingTab);
              if (currentFile == savingTab) {
                updateStatusBar();
              }
              toast(fullySaved ? getString(R.string.file_saved)
                : getString(R.string.file_saved_with_new_changes));
            }
          }
          @Override
          public void onError(@NonNull String message) {
            if (isEditorViewReady()) {
              if (currentFile == savingTab) {
                updateStatusBar();
              }
              toast(message);
            }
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
  private void tryTakePersistablePermissions(@NonNull Uri uri, @Nullable Integer incomingFlags) {
    if (incomingFlags != null) {
      if ((incomingFlags & Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) == 0) {
        return;
      }
      int grantedFlags = incomingFlags
        & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
      if (grantedFlags == 0) {
        return;
      }
      try {
        requireContext().getContentResolver().takePersistableUriPermission(uri, grantedFlags);
      } catch (SecurityException e) {
        Log
          .w("EditorFragment", "Provider did not allow the granted URI permissions to be persisted",
            e);
      }
      return;
    }
    // OpenDocument returns only a Uri; attempt read and write independently so one denial
    // does not prevent retaining the permission that was actually granted.
    try {
      requireContext()
        .getContentResolver()
        .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
    } catch (SecurityException e) {
      Log.w("EditorFragment", "Read permission is not persistable for the selected document", e);
    }
    try {
      requireContext()
        .getContentResolver()
        .takePersistableUriPermission(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
    } catch (SecurityException e) {
      Log.d("EditorFragment", "Write permission is not persistable for the selected document");
    }
  }
  private void updateStatusBar() {
    updateExtraKeyboardState();
    if (statusBar == null || !isAdded() || currentFile == null) {
      if (statusBar != null && isAdded()) {
        statusBar.setText(getString(R.string.status_ready));
      }
      return;
    }
    if (currentFile.isLoading) {
      statusBar.setText(getString(R.string.status_loading));
      return;
    }
    String dirtyMark = currentFile.dirty ? " •" : "";
    String lockMark = currentFile.locked ? " [RO]" : "";
    CodeEditor editor = currentEditor();
    if (editor == null || !currentFile.isContentLoaded) {
      statusBar
        .setText(currentFile.displayName + dirtyMark + lockMark + " | " + currentFile.charsetName);
      return;
    }
    int lineCount = Math.max(1, editor.getLineCount());
    int caretLine = Math.max(1, editor.getCursor().getRightLine() + 1);
    int caretColumn = Math.max(1, editor.getCursor().getRightColumn() + 1);
    int characterCount = editor.getText().length();
    statusBar
      .setText(
        getString(R.string.status_editor_details, currentFile.displayName, dirtyMark, lockMark,
          currentFile.charsetName, caretLine, lineCount, caretColumn, lineCount, characterCount));
  }
  private void scheduleStatusBarUpdate() {
    if (statusBar == null) {
      return;
    }
    mainHandler.removeCallbacks(statusRefreshRunnable);
    mainHandler.postDelayed(statusRefreshRunnable, 50L);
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
    int nightMode = getResources().getConfiguration().uiMode
      & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
    textMateHelper
      .applyApplicationTheme(nightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES);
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
    editor.getProps().autoIndent = settings.isAutoIndent();
    editor.getProps().stickyScroll = settings.isStickyScroll();
    editor.setBlockLineEnabled(settings.isShowCodeBlockLines());
    editor.setHighlightCurrentBlock(settings.isHighlightCurrentBlock());
    editor.setHighlightBracketPair(settings.isHighlightBracketPairs());
    int nonPrintableFlags = 0;
    if (settings.isShowWhitespace()) {
      nonPrintableFlags |= CodeEditor.FLAG_DRAW_WHITESPACE_LEADING
        | CodeEditor.FLAG_DRAW_WHITESPACE_INNER | CodeEditor.FLAG_DRAW_WHITESPACE_TRAILING
        | CodeEditor.FLAG_DRAW_WHITESPACE_FOR_EMPTY_LINE
        | CodeEditor.FLAG_DRAW_WHITESPACE_IN_SELECTION;
      if (settings.isRenderTabsAsSpaces()) {
        nonPrintableFlags |= CodeEditor.FLAG_DRAW_TAB_SAME_AS_SPACE;
      }
    }
    if (settings.isShowLineSeparators()) {
      nonPrintableFlags |= CodeEditor.FLAG_DRAW_LINE_SEPARATOR;
    }
    if (settings.isShowSoftWrapIndicators()) {
      nonPrintableFlags |= CodeEditor.FLAG_DRAW_SOFT_WRAP;
    }
    editor.setNonPrintablePaintingFlags(nonPrintableFlags);
  }
  @NonNull
  private Typeface getMonospaceTypeface() {
    if (monospaceTypeface == null) {
      monospaceTypeface = Typeface
        .createFromAsset(requireContext().getAssets(), "JetBrainsMono-Regular.ttf");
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
      boolean ok = EditorSearchBridge
        .search(editor, query, checkMatchCase.isChecked(), checkWholeWord.isChecked());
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
      boolean ok = EditorSearchBridge
        .search(editor, query, checkMatchCase.isChecked(), checkWholeWord.isChecked());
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
      boolean ok = EditorSearchBridge
        .search(editor, query, checkMatchCase.isChecked(), checkWholeWord.isChecked());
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
      boolean ok = EditorSearchBridge
        .search(editor, query, checkMatchCase.isChecked(), checkWholeWord.isChecked());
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
    InputMethodManager imm = (InputMethodManager) requireContext()
      .getSystemService(Context.INPUT_METHOD_SERVICE);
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
  public void saveAllDirtyWithUri(@NonNull Consumer<Boolean> onComplete) {
    List<TabModel> toSave = new ArrayList<>();
    boolean unsavableDirtyTab = false;
    for (TabModel tab : tabManager.getTabs()) {
      if (!tab.dirty) {
        continue;
      }
      if (tab.uri == null || !editorViews.containsKey(tab.id)) {
        unsavableDirtyTab = true;
      } else {
        toSave.add(tab);
      }
    }
    if (toSave.isEmpty()) {
      onComplete.accept(!unsavableDirtyTab);
      return;
    }
    AtomicInteger remaining = new AtomicInteger(toSave.size());
    AtomicBoolean allSaved = new AtomicBoolean(!unsavableDirtyTab);
    for (TabModel tab : toSave) {
      CodeEditor editor = editorViews.get(tab.id);
      if (editor == null || tab.uri == null) {
        allSaved.set(false);
        if (remaining.decrementAndGet() == 0) {
          mainHandler.post(() -> onComplete.accept(false));
        }
        continue;
      }
      String text = editor.getText().toString();
      FileRepository
        .get()
        .saveTextAsync(requireContext().getApplicationContext(), tab.uri, text, tab.charsetName,
          new FileRepository.SaveCallback() {
            @Override
            public void onSaved(@Nullable String displayName) {
              if (!finishSaveForTab(tab, editor, text)) {
                allSaved.set(false);
              }
              if (remaining.decrementAndGet() == 0) {
                tabManager.saveSession();
                mainHandler.post(() -> onComplete.accept(allSaved.get()));
              }
            }
            @Override
            public void onError(@NonNull String message) {
              allSaved.set(false);
              Log.e("EditorFragment", "Save-all failed for tab " + tab.id + ": " + message);
              if (remaining.decrementAndGet() == 0) {
                tabManager.saveSession();
                mainHandler.post(() -> onComplete.accept(false));
              }
            }
          });
    }
  }
  public void clearSessionForIntentionalExit() {
    if (tabManager != null) {
      for (TabModel tab : tabManager.getTabs()) {
        AtomicLong version = recoveryVersions.get(tab.id);
        if (version != null) {
          version.incrementAndGet();
        }
        Runnable pending = recoveryCallbacks.remove(tab.id);
        if (pending != null) {
          mainHandler.removeCallbacks(pending);
        }
      }
      tabManager.disableSessionPersistence();
      tabManager.clearSavedSession();
    }
  }
}