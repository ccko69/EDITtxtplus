package com.ccko.edittxtplus.syntax;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;
/** Stores user-authored TextMate theme JSON separately from bundled, immutable themes. */
public final class CustomColorSchemeStore {
  private static final String PREFS = "custom_color_schemes";
  private final File directory;
  private final SharedPreferences metadata;

  public CustomColorSchemeStore(@NonNull Context context) {
    Context app = context.getApplicationContext();
    File external = app.getExternalFilesDir("scheme");
    directory = external != null ? external : new File(app.getFilesDir(), "custom-schemes");
    metadata = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
  }
  @NonNull
  public synchronized List<Scheme> list() {
    File[] files = directory.listFiles((dir, name) -> name.endsWith(".json"));
    if (files == null || files.length == 0)
      return Collections.emptyList();
    List<Scheme> result = new ArrayList<>();
    for (File file : files) {
      String id = file.getName().substring(0, file.getName().length() - 5);
      try {
        JSONObject meta = new JSONObject(metadata.getString("meta_" + id, "{}"));
        String json = read(file);
        result.add(new Scheme(id, meta.optString("displayName", id), meta.optBoolean("dark", false), json));
      } catch (Exception ignored) {
        // A corrupt user scheme is skipped; bundled schemes remain available.
      }
    }
    return Collections.unmodifiableList(result);
  }
  @Nullable
  public synchronized Scheme get(@NonNull String id) {
    File file = fileFor(id);
    if (!file.isFile())
      return null;
    try {
      JSONObject meta = new JSONObject(metadata.getString("meta_" + id, "{}"));
      return new Scheme(id, meta.optString("displayName", id), meta.optBoolean("dark", false), read(file));
    } catch (Exception ignored) {
      return null;
    }
  }
  public synchronized void save(@NonNull String id, @NonNull String displayName, boolean dark, @NonNull String json)
    throws IOException, JSONException {
    if (json.getBytes(StandardCharsets.UTF_8).length > 1024 * 1024) {
      throw new JSONException("Theme JSON exceeds the 1 MiB limit.");
    }
    JSONObject theme = new JSONObject(json);
    if (!theme.has("tokenColors") && !theme.has("colors")) {
      throw new JSONException("Theme JSON must contain tokenColors or colors.");
    }
    File target = fileFor(id);
    File parent = target.getParentFile();
    if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
      throw new IOException("Unable to create custom scheme directory.");
    }
    AtomicFile atomicFile = new AtomicFile(target);
    FileOutputStream output = null;
    try {
      output = atomicFile.startWrite();
      output.write(json.getBytes(StandardCharsets.UTF_8));
      atomicFile.finishWrite(output);
    } catch (IOException error) {
      if (output != null)
        atomicFile.failWrite(output);
      throw error;
    }
    JSONObject meta = new JSONObject();
    meta.put("displayName", displayName.trim());
    meta.put("dark", dark);
    if (!metadata.edit().putString("meta_" + id, meta.toString()).commit()) {
      throw new IOException("Unable to save custom scheme metadata.");
    }
  }
  public synchronized boolean delete(@NonNull String id) {
    File file = fileFor(id);
    boolean deleted = !file.exists() || file.delete();
    if (deleted)
      metadata.edit().remove("meta_" + id).apply();
    return deleted;
  }
  @NonNull
  private File fileFor(@NonNull String id) {
    if (!id.matches("[a-z0-9][a-z0-9_-]{0,47}")) {
      throw new IllegalArgumentException("Invalid custom scheme id.");
    }
    return new File(directory, id + ".json");
  }
  @NonNull
  private static String read(@NonNull File file) throws IOException {
    try (FileInputStream input = new AtomicFile(file).openRead()) {
      if (file.length() > 1024 * 1024)
        throw new IOException("Custom theme exceeds the 1 MiB limit.");
      byte[] bytes = new byte[(int) file.length()];
      int offset = 0;
      while (offset < bytes.length) {
        int count = input.read(bytes, offset, bytes.length - offset);
        if (count < 0)
          break;
        offset += count;
      }
      return new String(bytes, 0, offset, StandardCharsets.UTF_8);
    }
  }

  public static final class Scheme {
    public final String id;
    public final String displayName;
    public final boolean dark;
    public final String json;

    Scheme(String id, String displayName, boolean dark, String json) {
      this.id = id;
      this.displayName = displayName;
      this.dark = dark;
      this.json = json;
    }
  }
}
