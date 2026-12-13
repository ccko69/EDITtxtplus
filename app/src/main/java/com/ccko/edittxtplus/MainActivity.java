package com.ccko.edittxtplus;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.MenuItem;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import com.ccko.edittxtplus.editor.EditorFragment;
import com.ccko.edittxtplus.files.RecentFilesStore;
import com.ccko.edittxtplus.files.RecentSearchesStore;
import com.ccko.edittxtplus.settings.SettingsFragment;
import com.ccko.edittxtplus.settings.SettingsRepository;
public class MainActivity extends AppCompatActivity {
  private static final String TAG_EDITOR = "editor_fragment";
  private static final String TAG_SETTINGS = "settings_fragment";
  private EditorFragment editorFragment;
  private DrawerLayout drawerLayout;
  private LinearLayout recentFilesContainer;
  private LinearLayout recentSearchesContainer;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    SettingsRepository.applyTheme(SettingsRepository.get(this).getTheme());
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);
    Toolbar toolbar = findViewById(R.id.toolbar);
    setSupportActionBar(toolbar);
    // Toolbar title empty — icons only
    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle("");
      getSupportActionBar().setDisplayShowTitleEnabled(false);
    }
    drawerLayout = findViewById(R.id.drawer_layout);
    recentFilesContainer = findViewById(R.id.recent_files_container);
    recentSearchesContainer = findViewById(R.id.recent_searches_container);
    if (savedInstanceState == null) {
      editorFragment = new EditorFragment();
      Uri pendingUri = extractUriFromIntent(getIntent());
      if (pendingUri != null) {
        Bundle args = new Bundle();
        args.putParcelable("pending_uri", pendingUri);
        args.putInt("pending_uri_flags", getIntent().getFlags());
        editorFragment.setArguments(args);
      }
      getSupportFragmentManager().beginTransaction().replace(R.id.fragment_container, editorFragment, TAG_EDITOR).commit();
    } else {
      editorFragment = (EditorFragment) getSupportFragmentManager().findFragmentByTag(TAG_EDITOR);
    }
    getSupportFragmentManager().addOnBackStackChangedListener(() -> {
      boolean settingsVisible = getSupportFragmentManager().getBackStackEntryCount() > 0;
      if (getSupportActionBar() != null) {
        getSupportActionBar().setDisplayHomeAsUpEnabled(settingsVisible);
      }
      invalidateOptionsMenu();
      // FIX: When settings is closed, force apply settings to editor
      if (!settingsVisible && editorFragment != null) {
        editorFragment.applySettingsToAllEditors();
      }
    });
    getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
      @Override
      public void handleOnBackPressed() {
        handleBack();
      }
    });
  }
  @Override
  protected void onResume() {
    super.onResume();
    refreshDrawer();
    if (editorFragment != null && editorFragment.isAdded()) {
      editorFragment.applySettingsToAllEditors();
    }
  }
  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    if (getSupportFragmentManager().getBackStackEntryCount() > 0) {
      getSupportFragmentManager().popBackStack();
    }
    if (editorFragment != null) {
      Uri uri = extractUriFromIntent(intent);
      if (uri != null) {
        editorFragment.openUriFromIntent(uri, intent.getFlags());
      }
    }
  }
  @Override
  public boolean onOptionsItemSelected(@NonNull MenuItem item) {
    if (item.getItemId() == android.R.id.home) {
      getOnBackPressedDispatcher().onBackPressed();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }
  public void openSettings() {
    if (editorFragment == null)
      return;
    if (getSupportFragmentManager().getBackStackEntryCount() > 0)
      return;
    SettingsFragment settingsFragment = new SettingsFragment();
    getSupportFragmentManager().beginTransaction().hide(editorFragment).add(R.id.fragment_container, settingsFragment, TAG_SETTINGS).addToBackStack("settings").commit();
  }
  // --- Drawer ---
  public void refreshDrawer() {
    if (recentFilesContainer == null || recentSearchesContainer == null)
      return;
    // Recent Files
    recentFilesContainer.removeAllViews();
    var recentFiles = RecentFilesStore.get(this).getFiles();
    if (recentFiles.isEmpty()) {
      addEmptyHint(recentFilesContainer, getString(R.string.drawer_no_recent_files));
    } else {
      for (var file : recentFiles) {
        TextView tv = new TextView(this);
        tv.setText(file.displayName);
        tv.setTextSize(14f);
        tv.setPadding(dp(16), dp(10), dp(16), dp(10));
        tv.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        tv.setSingleLine(true);
        tv.setBackground(getThemeSelectableBackground());
        tv.setOnClickListener(v -> {
          drawerLayout.closeDrawer(GravityCompat.START);
          if (editorFragment != null) {
            editorFragment.openFileFromDrawer(file.uri, file.displayName);
          }
        });
        recentFilesContainer.addView(tv);
      }
    }
    // Recent Searches
    recentSearchesContainer.removeAllViews();
    var recentSearches = RecentSearchesStore.get(this).getSearches();
    if (recentSearches.isEmpty()) {
      addEmptyHint(recentSearchesContainer, getString(R.string.drawer_no_recent_searches));
    } else {
      for (String query : recentSearches) {
        TextView tv = new TextView(this);
        tv.setText(query);
        tv.setTextSize(14f);
        tv.setPadding(dp(16), dp(10), dp(16), dp(10));
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setBackground(getThemeSelectableBackground());
        tv.setOnClickListener(v -> {
          drawerLayout.closeDrawer(GravityCompat.START);
          if (editorFragment != null) {
            editorFragment.setFindQueryFromDrawer(query);
          }
        });
        recentSearchesContainer.addView(tv);
      }
    }
  }
  private void addEmptyHint(LinearLayout container, String text) {
    TextView tv = new TextView(this);
    tv.setText(text);
    tv.setTextSize(13f);
    tv.setAlpha(0.5f);
    tv.setPadding(dp(16), dp(8), dp(16), dp(8));
    container.addView(tv);
  }
  private android.graphics.drawable.Drawable getThemeSelectableBackground() {
    int[] attrs = { android.R.attr.selectableItemBackground };
    android.content.res.TypedArray ta = obtainStyledAttributes(attrs);
    android.graphics.drawable.Drawable bg = ta.getDrawable(0);
    ta.recycle();
    return bg;
  }
  private int dp(int value) {
    return (int) (value * getResources().getDisplayMetrics().density);
  }
  // --- Back handling ---
  private void handleBack() {
    if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
      drawerLayout.closeDrawer(GravityCompat.START);
      return;
    }
    if (getSupportFragmentManager().getBackStackEntryCount() > 0) {
      getSupportFragmentManager().popBackStack();
      return;
    }
    if (editorFragment != null && editorFragment.handleBackBeforeExit()) {
      return;
    }
    showExitDialog();
  }
  private void showExitDialog() {
    if (editorFragment != null && editorFragment.hasDirtyTabs()) {
      new AlertDialog.Builder(
        this).setTitle(getString(R.string.exit_unsaved_title)).setMessage(getString(R.string.exit_unsaved_message)).setPositiveButton(getString(R.string.save_and_exit), (
          dialog, which) -> editorFragment.saveAllDirtyWithUri(allSaved -> {
            if (allSaved) {
              exitIntentionally();
            } else {
              new AlertDialog.Builder(
                this).setTitle(getString(R.string.save_all_failed_title)).setMessage(getString(R.string.save_all_failed_message)).setPositiveButton(android.R.string.ok, null).show();
            }
          })).setNegativeButton(getString(R.string.exit_without_saving), (dialog,
            which) -> exitIntentionally()).setNeutralButton(getString(R.string.cancel), null).show();
    } else {
      exitIntentionally();
    }
  }
  private void exitIntentionally() {
    if (editorFragment != null) {
      editorFragment.clearSessionForIntentionalExit();
    }
    finish();
  }
  private Uri extractUriFromIntent(Intent intent) {
    if (intent == null)
      return null;
    String action = intent.getAction();
    Uri uri = null;
    if (Intent.ACTION_VIEW.equals(action) || Intent.ACTION_EDIT.equals(action)) {
      uri = intent.getData();
    } else if (Intent.ACTION_SEND.equals(action)) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        uri = intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
      } else {
        uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
      }
    }
    return uri;
  }
}