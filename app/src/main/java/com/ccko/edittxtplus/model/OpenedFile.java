package com.ccko.edittxtplus.model;

import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Metadata for an open file.
 *
 * <p>
 * Important: This model intentionally does NOT hold the full text content. The editor widget owns the text.
 */
public final class OpenedFile {
  @NonNull
  private final Uri uri;
  @Nullable
  private final String displayName;
  @Nullable
  private String charsetName;
  private boolean dirty;
  private boolean locked;

  public OpenedFile(@NonNull Uri uri, @Nullable String displayName) {
    this.uri = uri;
    this.displayName = displayName;
    this.charsetName = "UTF-8";
    this.dirty = false;
    this.locked = false;
  }
  @NonNull
  public Uri getUri() {
    return uri;
  }
  @Nullable
  public String getDisplayName() {
    return displayName;
  }
  @Nullable
  public String getCharsetName() {
    return charsetName;
  }
  public void setCharsetName(@Nullable String charsetName) {
    this.charsetName = charsetName;
  }
  public boolean isDirty() {
    return dirty;
  }
  public void setDirty(boolean dirty) {
    this.dirty = dirty;
  }
  public boolean isLocked() {
    return locked;
  }
  public void setLocked(boolean locked) {
    this.locked = locked;
  }
}
