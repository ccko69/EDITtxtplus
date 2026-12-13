package com.ccko.edittxtplus.editor;

import android.content.Context;
import android.net.Uri;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.ccko.edittxtplus.model.TabModel;
import com.ccko.edittxtplus.files.RecoveryStore;
import java.io.File;
import java.io.IOException;
import java.util.function.BooleanSupplier;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
public class TabManager {
  private static final String PREFS_NAME = "session_prefs";
  private static final String KEY_SESSION_JSON = "session_json";
  private static final String TAG = "TabManager";
  private final Context context;
  private final List<TabModel> tabs = new ArrayList<>();
  private final RecoveryStore recoveryStore;
  private String activeTabId;
  private boolean sessionDisabled;

  public TabManager(@NonNull Context context) {
    this.context = context.getApplicationContext();
    this.recoveryStore = new RecoveryStore(this.context);
  }
  public List<TabModel> getTabs() {
    return tabs;
  }
  public void addTab(@NonNull TabModel tab) {
    tabs.add(tab);
  }
  public void removeTab(@NonNull String tabId) {
    for (int i = 0; i < tabs.size(); i++) {
      if (tabs.get(i).id.equals(tabId)) {
        TabModel removed = tabs.remove(i);
        recoveryStore.deleteSnapshot(removed.id);
        if (removed.tempFile != null && removed.tempFile.exists() && !removed.tempFile.delete()) {
          Log.w(TAG, "Unable to delete legacy recovery file for tab " + removed.id);
        }
        break;
      }
    }
  }
  @Nullable
  public TabModel getTab(@NonNull String tabId) {
    for (TabModel t : tabs) {
      if (t.id.equals(tabId))
        return t;
    }
    return null;
  }
  public void setActiveTabId(@Nullable String tabId) {
    this.activeTabId = tabId;
  }
  @Nullable
  public String getActiveTabId() {
    return activeTabId;
  }
  public void disableSessionPersistence() {
    sessionDisabled = true;
  }
  public boolean hasSavedSession() {
    String json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_SESSION_JSON, null);
    return json != null && !json.isEmpty();
  }
  public void clearSavedSession() {
    boolean cleared = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().remove(KEY_SESSION_JSON).commit();
    if (!cleared) {
      Log.e(TAG, "Unable to clear saved editor session metadata");
    }
    recoveryStore.clear();
    File legacyDirectory = new File(context.getFilesDir(), "unsaved_buffers");
    File[] legacyFiles = legacyDirectory.listFiles();
    if (legacyFiles != null) {
      for (File file : legacyFiles) {
        if (!file.delete()) {
          Log.w(TAG, "Unable to delete legacy recovery file: " + file);
        }
      }
    }
    tabs.clear();
    activeTabId = null;
  }
  public void saveSession() {
    if (sessionDisabled)
      return;
    if (tabs.isEmpty()) {
      boolean cleared = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().remove(KEY_SESSION_JSON).commit();
      if (!cleared) {
        Log.e(TAG, "Unable to clear empty editor session metadata");
      }
      return;
    }
    try {
      JSONArray arr = new JSONArray();
      for (TabModel tab : tabs) {
        JSONObject obj = new JSONObject();
        obj.put("id", tab.id);
        obj.put("uri", tab.uri != null ? tab.uri.toString() : null);
        obj.put("displayName", tab.displayName);
        obj.put("charsetName", tab.charsetName);
        obj.put("locked", tab.locked);
        obj.put("dirty", tab.dirty);
        obj.put("tempFile", tab.tempFile != null ? tab.tempFile.getAbsolutePath() : null);
        obj.put("highlightLanguage", tab.highlightLanguage != null ? tab.highlightLanguage : null);
        arr.put(obj);
      }
      JSONObject root = new JSONObject();
      root.put("tabs", arr);
      root.put("activeTabId", activeTabId);
      boolean saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_SESSION_JSON, root.toString()).commit();
      if (!saved) {
        Log.e(TAG, "Unable to synchronously persist editor session metadata");
      }
    } catch (Exception e) {
      Log.e(TAG, "Unable to persist editor session", e);
    }
  }
  public void restoreSession() {
    tabs.clear();
    String json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_SESSION_JSON, null);
    if (json == null)
      return;
    try {
      JSONObject root = new JSONObject(json);
      activeTabId = root.optString("activeTabId", null);
      JSONArray arr = root.getJSONArray("tabs");
      for (int i = 0; i < arr.length(); i++) {
        JSONObject obj = arr.getJSONObject(i);
        String id = obj.getString("id");
        String uriStr = obj.optString("uri", null);
        Uri uri = uriStr != null && !uriStr.equals("null") ? Uri.parse(uriStr) : null;
        String displayName = obj.getString("displayName");
        TabModel tab = new TabModel(id, uri, displayName);
        tab.charsetName = obj.optString("charsetName", "UTF-8");
        tab.locked = obj.optBoolean("locked", false);
        tab.dirty = obj.optBoolean("dirty", false);
        String hl = obj.optString("highlightLanguage", null);
        tab.highlightLanguage = (hl != null && !hl.equals("null")) ? hl : null;
        String tempPath = obj.optString("tempFile", null);
        if (tempPath != null && !tempPath.equals("null")) {
          File f = new File(tempPath);
          if (f.exists())
            tab.tempFile = f;
        }
        tabs.add(tab);
      }
      if (getTab(activeTabId) == null) {
        activeTabId = tabs.isEmpty() ? null : tabs.get(0).id;
      }
    } catch (Exception e) {
      Log.e(TAG, "Unable to restore editor session", e);
      tabs.clear();
      activeTabId = null;
    }
  }
  public File createTempFileForTab(@NonNull String tabId) throws IOException {
    File tempFile = recoveryStore.getPreferredSnapshotFile(tabId);
    File parent = tempFile.getParentFile();
    if (parent == null || (!parent.exists() && !parent.mkdirs() && !parent.isDirectory())) {
      throw new IOException("Unable to create recovery directory for " + tempFile);
    }
    return tempFile;
  }
  public boolean writeRecoverySnapshot(@NonNull String tabId, @NonNull String text) {
    return recoveryStore.writeSnapshot(tabId, text);
  }
  public boolean writeRecoverySnapshotIf(@NonNull String tabId, @NonNull String text, @NonNull BooleanSupplier shouldWrite) {
    return recoveryStore.writeSnapshotIf(tabId, text, shouldWrite);
  }
  @Nullable
  public String readRecoverySnapshot(@NonNull String tabId) {
    return recoveryStore.readSnapshot(tabId);
  }
  public void deleteRecoverySnapshot(@NonNull String tabId) {
    recoveryStore.deleteSnapshot(tabId);
  }
}
