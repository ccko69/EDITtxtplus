package com.ccko.edittxtplus.files;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;

/** Crash-recovery snapshots with an internal durable copy and external mirror. */
public final class RecoveryStore {
  private static final String TAG = "RecoveryStore";
  private static final String INTERNAL_DIRECTORY = "recovery";
  private final Context context;

  public RecoveryStore(@NonNull Context context) {
    this.context = context.getApplicationContext();
  }

  @NonNull
  public File getPreferredSnapshotFile(@NonNull String tabId) {
    File external = getExternalSnapshotFile(tabId);
    return external != null ? external : getInternalSnapshotFile(tabId);
  }

  @Nullable
  private File getExternalSnapshotFile(@NonNull String tabId) {
    File directory = AppStorage.getExternalDirectory(context, "temp");
    return directory == null ? null : new File(directory, tabId + ".txt");
  }

  @NonNull
  private File getInternalSnapshotFile(@NonNull String tabId) {
    File directory = new File(context.getNoBackupFilesDir(), INTERNAL_DIRECTORY);
    if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory()) {
      Log.e(TAG, "Unable to create internal recovery directory: " + directory);
    }
    return new File(directory, tabId + ".txt");
  }

  /** Writes the internal recovery copy first; external storage is a secondary mirror. */
  public synchronized boolean writeSnapshot(@NonNull String tabId, @NonNull String text) {
    return writeSnapshotLocked(tabId, text);
  }

  /**
   * Checks whether a queued snapshot is still current while holding the same lock used by
   * deletion. This prevents a write that passed an earlier version check from recreating a
   * recovery file after the user saves or closes the tab.
   */
  public synchronized boolean writeSnapshotIf(@NonNull String tabId, @NonNull String text,
      @NonNull BooleanSupplier shouldWrite) {
    return shouldWrite.getAsBoolean() && writeSnapshotLocked(tabId, text);
  }

  private boolean writeSnapshotLocked(@NonNull String tabId, @NonNull String text) {
    boolean internalWritten = writeAtomically(getInternalSnapshotFile(tabId), text);
    File external = getExternalSnapshotFile(tabId);
    boolean externalWritten = external != null && writeAtomically(external, text);
    if (!internalWritten) {
      Log.e(TAG, "Primary internal recovery snapshot failed for tab " + tabId);
      if (externalWritten) {
        // Do not let an older internal copy shadow the newer external recovery mirror.
        delete(getInternalSnapshotFile(tabId));
      }
    }
    if (!externalWritten) {
      Log.w(TAG, "External recovery mirror unavailable for tab " + tabId);
    }
    return internalWritten || externalWritten;
  }

  @Nullable
  public synchronized String readSnapshot(@NonNull String tabId) {
    String text = readFile(getInternalSnapshotFile(tabId));
    if (text != null) {
      return text;
    }
    return readFile(getExternalSnapshotFile(tabId));
  }

  private boolean writeAtomically(@NonNull File target, @NonNull String text) {
    File parent = target.getParentFile();
    if (parent == null || (!parent.exists() && !parent.mkdirs() && !parent.isDirectory())) {
      Log.e(TAG, "Unable to create recovery directory for " + target);
      return false;
    }
    AtomicFile atomicFile = new AtomicFile(target);
    FileOutputStream stream = null;
    try {
      stream = atomicFile.startWrite();
      OutputStreamWriter writer = new OutputStreamWriter(stream, StandardCharsets.UTF_8);
      writer.write(text);
      writer.flush();
      atomicFile.finishWrite(stream);
      return true;
    } catch (IOException e) {
      if (stream != null) {
        atomicFile.failWrite(stream);
      }
      Log.e(TAG, "Unable to write recovery snapshot: " + target, e);
      return false;
    }
  }

  @Nullable
  private String readFile(@Nullable File file) {
    if (file == null || !file.exists()) {
      return null;
    }
    AtomicFile atomicFile = new AtomicFile(file);
    try (FileInputStream input = atomicFile.openRead(); Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
      char[] buffer = new char[8192];
      StringBuilder output = new StringBuilder();
      int count;
      while ((count = reader.read(buffer)) != -1) {
        output.append(buffer, 0, count);
      }
      return output.toString();
    } catch (IOException e) {
      Log.e(TAG, "Unable to read recovery snapshot: " + file, e);
      return null;
    }
  }

  public synchronized void deleteSnapshot(@NonNull String tabId) {
    delete(getExternalSnapshotFile(tabId));
    delete(getInternalSnapshotFile(tabId));
  }

  public synchronized void clear() {
    File external = AppStorage.getExternalDirectory(context, "temp");
    clearDirectory(external);
    File internal = new File(context.getNoBackupFilesDir(), INTERNAL_DIRECTORY);
    clearDirectory(internal);
  }

  private void clearDirectory(@Nullable File directory) {
    if (directory == null || !directory.isDirectory()) {
      return;
    }
    File[] files = directory.listFiles();
    if (files == null) {
      return;
    }
    for (File file : files) {
      if (!file.delete()) {
        Log.w(TAG, "Unable to delete recovery artifact: " + file);
      }
    }
  }

  private void delete(@Nullable File file) {
    if (file != null) {
      new AtomicFile(file).delete();
    }
  }
}
