package com.ccko.edittxtplus.files;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.ccko.edittxtplus.R;
import com.ccko.edittxtplus.settings.SettingsRepository;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
public final class FileRepository {
  private static final String TAG = "FileRepository";
  private static volatile FileRepository instance;
  private final ExecutorService executor = Executors.newSingleThreadExecutor();
  private final Handler mainHandler = new Handler(Looper.getMainLooper());

  private FileRepository() {
  }
  @NonNull
  public static FileRepository get() {
    if (instance == null) {
      synchronized (FileRepository.class) {
        if (instance == null) {
          instance = new FileRepository();
        }
      }
    }
    return instance;
  }

  public interface LoadCallback {
    void onLoaded(@NonNull LoadResult result);

    void onError(@NonNull String message);
  }

  public interface SaveCallback {
    void onSaved(@Nullable String displayName);

    void onError(@NonNull String message);
  }

  public static final class LoadResult {
    @NonNull
    public final Uri uri;
    @NonNull
    public final String displayName;
    @NonNull
    public final String charsetName;
    @NonNull
    public final String text;
    public final boolean isBinary;

    public LoadResult(@NonNull Uri uri, @NonNull String displayName, @NonNull String charsetName, @NonNull String text, boolean isBinary) {
      this.uri = uri;
      this.displayName = displayName;
      this.charsetName = charsetName;
      this.text = text;
      this.isBinary = isBinary;
    }
  }

  public void loadTextAsync(@NonNull Context context, @NonNull Uri uri, @NonNull LoadCallback callback) {
    final Context appContext = context.getApplicationContext();
    executor.execute(() -> {
      try {
        LoadResult result = loadText(appContext, uri);
        mainHandler.post(() -> callback.onLoaded(result));
      } catch (Exception e) {
        Log.e(TAG, "Failed to load file", e);
        String message = e instanceof TextFileReader.FileTooLargeException
          ? appContext.getString(R.string.file_too_large)
          : appContext.getString(R.string.file_open_failed);
        mainHandler.post(() -> callback.onError(message));
      }
    });
  }
  public void saveTextAsync(@NonNull Context context, @NonNull Uri uri, @NonNull String text, @NonNull SaveCallback callback) {
    saveTextAsync(context, uri, text, StandardCharsets.UTF_8.name(), callback);
  }
  public void saveTextAsync(@NonNull Context context, @NonNull Uri uri, @NonNull String text, @NonNull String charsetName,
    @NonNull SaveCallback callback) {
    final Context appContext = context.getApplicationContext();
    executor.execute(() -> {
      try {
        saveText(appContext, uri, text, charsetName);
        final String displayName = queryDisplayName(appContext, uri);
        mainHandler.post(() -> callback.onSaved(displayName));
      } catch (Exception e) {
        Log.e(TAG, "Failed to save file", e);
        mainHandler.post(() -> callback.onError(appContext.getString(R.string.file_save_failed)));
      }
    });
  }
  @NonNull
  private LoadResult loadText(@NonNull Context context, @NonNull Uri uri) throws IOException {
    ContentResolver resolver = context.getContentResolver();
    try (InputStream inputStream = resolver.openInputStream(uri)) {
      if (inputStream == null) {
        throw new IOException("Unable to open input stream");
      }
      TextFileReader.Result decoded = TextFileReader.read(inputStream, resolveDefaultCharset(context), TextFileReader.DEFAULT_MAX_BYTES);
      String displayName = queryDisplayName(context, uri);
      return new LoadResult(uri, displayName, decoded.charset.name(), decoded.text, decoded.isBinary);
    }
  }
  private Charset resolveDefaultCharset(@NonNull Context context) {
    String encoding = SettingsRepository.get(context).getResolvedDefaultEncoding();
    try {
      return Charset.forName(encoding);
    } catch (Exception e) {
      Log.w(TAG, "Invalid configured charset; falling back to UTF-8", e);
      return StandardCharsets.UTF_8;
    }
  }
  private void saveText(@NonNull Context context, @NonNull Uri uri, @NonNull String text, @NonNull String charsetName) throws IOException {
    ContentResolver resolver = context.getContentResolver();
    OutputStream rawOutputStream;
    try {
      rawOutputStream = resolver.openOutputStream(uri, "wt");
    } catch (Exception e) {
      rawOutputStream = resolver.openOutputStream(uri);
    }
    if (rawOutputStream == null) {
      throw new IOException("Unable to open output stream");
    }
    Charset charset;
    try {
      charset = Charset.forName(charsetName);
    } catch (Exception e) {
      charset = StandardCharsets.UTF_8;
    }
    try (OutputStream outputStream = rawOutputStream; OutputStreamWriter writer = new OutputStreamWriter(outputStream, charset)) {
      writer.write(text);
      writer.flush();
    }
  }
  @NonNull
  private String queryDisplayName(@NonNull Context context, @NonNull Uri uri) {
    if (ContentResolver.SCHEME_FILE.equals(uri.getScheme())) {
      String path = uri.getPath();
      if (path != null) {
        String fileName = new File(path).getName();
        if (!fileName.trim().isEmpty()) {
          return fileName;
        }
      }
    }
    ContentResolver resolver = context.getContentResolver();
    try (Cursor cursor = resolver.query(uri, null, null, null, null)) {
      if (cursor != null && cursor.moveToFirst()) {
        int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
        if (index < 0) {
          index = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
        }
        if (index >= 0) {
          String candidate = cursor.getString(index);
          if (candidate != null && !candidate.trim().isEmpty()) {
            return candidate;
          }
        }
      }
    } catch (Exception e) {
      Log.d(TAG, "Unable to query display name; using URI path", e);
    }
    String lastSegment = uri.getLastPathSegment();
    return lastSegment != null && !lastSegment.trim().isEmpty() ? lastSegment : context.getString(R.string.untitled_file);
  }
}
