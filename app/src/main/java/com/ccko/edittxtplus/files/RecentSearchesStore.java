package com.ccko.edittxtplus.files;

import android.content.Context;
import android.util.Log;
import androidx.annotation.NonNull;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
public final class RecentSearchesStore {
  private static final String TAG = "RecentSearchesStore";
  private static final String PREFS_NAME = "recent_searches_prefs";
  private static final String KEY_SEARCHES = "searches_json";
  private static final int MAX_SEARCHES = 15;
  private static volatile RecentSearchesStore instance;
  private final Context context;

  private RecentSearchesStore(@NonNull Context context) {
    this.context = context.getApplicationContext();
  }
  @NonNull
  public static RecentSearchesStore get(@NonNull Context context) {
    if (instance == null) {
      synchronized (RecentSearchesStore.class) {
        if (instance == null) {
          instance = new RecentSearchesStore(context);
        }
      }
    }
    return instance;
  }
  public void addSearch(@NonNull String query) {
    if (query.isEmpty())
      return;
    List<String> searches = getSearches();
    // Remove duplicate (case-insensitive)
    searches.removeIf(s -> s.equalsIgnoreCase(query));
    // Add to front
    searches.add(0, query);
    // Trim
    while (searches.size() > MAX_SEARCHES) {
      searches.remove(searches.size() - 1);
    }
    saveSearches(searches);
  }
  @NonNull
  public List<String> getSearches() {
    List<String> result = new ArrayList<>();
    String json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_SEARCHES, null);
    if (json == null)
      return result;
    try {
      JSONArray arr = new JSONArray(json);
      for (int i = 0; i < arr.length(); i++) {
        result.add(arr.getString(i));
      }
    } catch (Exception e) {
      Log.e(TAG, "Unable to parse recent-search history", e);
    }
    return result;
  }
  public void clearSearches() {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().remove(KEY_SEARCHES).apply();
  }
  private void saveSearches(@NonNull List<String> searches) {
    try {
      JSONArray arr = new JSONArray();
      for (String s : searches) {
        arr.put(s);
      }
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_SEARCHES, arr.toString()).apply();
    } catch (Exception e) {
      Log.e(TAG, "Unable to persist recent-search history", e);
    }
  }
}