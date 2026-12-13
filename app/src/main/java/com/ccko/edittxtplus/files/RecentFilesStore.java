package com.ccko.edittxtplus.files;

import android.content.Context;
import android.net.Uri;
import android.util.Log;
import androidx.annotation.NonNull;
import com.ccko.edittxtplus.settings.SettingsRepository;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
public final class RecentFilesStore {
  private static final String TAG = "RecentFilesStore";
  private static final String PREFS_NAME = "recent_files_prefs";
  private static final String KEY_FILES = "files_json";
  private static volatile RecentFilesStore instance;
  private final Context context;

  private RecentFilesStore(@NonNull Context context) {
    this.context = context.getApplicationContext();
  }
  @NonNull
  public static RecentFilesStore get(@NonNull Context context) {
    if (instance == null) {
      synchronized (RecentFilesStore.class) {
        if (instance == null) {
          instance = new RecentFilesStore(context);
        }
      }
    }
    return instance;
  }

  public static class RecentFile {
    @NonNull
    public final Uri uri;
    @NonNull
    public final String displayName;
    public final long timestamp;

    public RecentFile(@NonNull Uri uri, @NonNull String displayName, long timestamp) {
      this.uri = uri;
      this.displayName = displayName;
      this.timestamp = timestamp;
    }
  }

  public void addFile(@NonNull Uri uri, @NonNull String displayName) {
    List<RecentFile> files = getFiles();
    // Remove duplicate
    files.removeIf(f -> f.uri.equals(uri));
    // Add to front
    files.add(0, new RecentFile(uri, displayName, System.currentTimeMillis()));
    // Trim to limit
    int limit = SettingsRepository.get(context).getRecentFilesLimit();
    while (files.size() > limit) {
      files.remove(files.size() - 1);
    }
    saveFiles(files);
  }
  @NonNull
  public List<RecentFile> getFiles() {
    List<RecentFile> result = new ArrayList<>();
    String json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_FILES, null);
    if (json == null)
      return result;
    try {
      JSONArray arr = new JSONArray(json);
      for (int i = 0; i < arr.length(); i++) {
        JSONObject obj = arr.getJSONObject(i);
        Uri uri = Uri.parse(obj.getString("uri"));
        String name = obj.getString("displayName");
        long ts = obj.getLong("timestamp");
        result.add(new RecentFile(uri, name, ts));
      }
    } catch (Exception e) {
      Log.e(TAG, "Unable to parse recent-file history", e);
    }
    return result;
  }
  public void removeFile(@NonNull Uri uri) {
    List<RecentFile> files = getFiles();
    files.removeIf(f -> f.uri.equals(uri));
    saveFiles(files);
  }
  public void clearHistory() {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().remove(KEY_FILES).apply();
  }
  public void trimToLimit() {
    List<RecentFile> files = getFiles();
    int limit = SettingsRepository.get(context).getRecentFilesLimit();
    if (files.size() > limit) {
      files.subList(limit, files.size()).clear();
      saveFiles(files);
    }
  }
  private void saveFiles(@NonNull List<RecentFile> files) {
    try {
      JSONArray arr = new JSONArray();
      for (RecentFile f : files) {
        JSONObject obj = new JSONObject();
        obj.put("uri", f.uri.toString());
        obj.put("displayName", f.displayName);
        obj.put("timestamp", f.timestamp);
        arr.put(obj);
      }
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_FILES, arr.toString()).apply();
    } catch (Exception e) {
      Log.e(TAG, "Unable to persist recent-file history", e);
    }
  }
}