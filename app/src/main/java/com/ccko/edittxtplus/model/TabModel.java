package com.ccko.edittxtplus.model;

import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.io.File;
import java.util.UUID;
public class TabModel {
  @NonNull
  public String id;
  @Nullable
  public Uri uri;
  @NonNull
  public String displayName;
  @NonNull
  public String charsetName;
  public boolean locked;
  public boolean dirty;
  @Nullable
  public File tempFile;
  public boolean isContentLoaded;
  public boolean isLoading;
  public boolean isProgrammaticChange;
  @Nullable
  public String highlightLanguage; // stable language id; null = auto-detect

  public TabModel(@Nullable Uri uri, @NonNull String displayName) {
    this(UUID.randomUUID().toString(), uri, displayName);
  }
  public TabModel(@NonNull String id, @Nullable Uri uri, @NonNull String displayName) {
    this.id = id;
    this.uri = uri;
    this.displayName = displayName;
    this.charsetName = "UTF-8";
    this.locked = false;
    this.dirty = false;
    this.isContentLoaded = false;
    this.isLoading = false;
    this.isProgrammaticChange = false;
    this.highlightLanguage = null;
  }
}