package com.ccko.edittxtplus.files;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.io.File;
/** App-owned external directories. Android adds the required /files segment. */
public final class AppStorage {
  private AppStorage() {
  }
  @Nullable
  public static File getExternalDirectory(@NonNull Context context, @NonNull String child) {
    File root = context.getApplicationContext().getExternalFilesDir(null);
    if (root == null) {
      return null;
    }
    File directory = new File(root, child);
    if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory()) {
      return null;
    }
    return directory.isDirectory() ? directory : null;
  }
  @NonNull
  public static File getSchemeDirectory(@NonNull Context context) {
    File directory = getExternalDirectory(context, "scheme");
    if (directory != null) {
      return directory;
    }
    // Keep the API usable when external app-specific storage is unavailable.
    File fallback = new File(context.getApplicationContext().getFilesDir(), "scheme");
    if (!fallback.exists()) {
      fallback.mkdirs();
    }
    return fallback;
  }
}
