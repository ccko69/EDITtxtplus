package com.ccko.edittxtplus.syntax;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class LanguageDefinition {
  @NonNull
  public final String name;
  @NonNull
  public final String[] extensions;
  @NonNull
  public final Set<String> keywords;
  @Nullable
  public final String lineComment;
  @Nullable
  public final String blockCommentStart;
  @Nullable
  public final String blockCommentEnd;

  private LanguageDefinition(@NonNull String name, @NonNull String[] extensions, @NonNull Set<String> keywords, @Nullable String lineComment,
      @Nullable String blockCommentStart, @Nullable String blockCommentEnd) {
    this.name = name;
    this.extensions = extensions;
    this.keywords = Collections.unmodifiableSet(keywords);
    this.lineComment = lineComment;
    this.blockCommentStart = blockCommentStart;
    this.blockCommentEnd = blockCommentEnd;
  }
  public static Builder builder(@NonNull String name) {
    return new Builder(name);
  }

  public static final class Builder {
    private final String name;
    private String[] extensions = new String[0];
    private final Set<String> keywords = new HashSet<>();
    private String lineComment;
    private String blockCommentStart;
    private String blockCommentEnd;

    private Builder(String name) {
      this.name = name;
    }
    public Builder extensions(String... ext) {
      this.extensions = ext;
      return this;
    }
    public Builder keywords(String... kw) {
      Collections.addAll(this.keywords, kw);
      return this;
    }
    public Builder lineComment(String lc) {
      this.lineComment = lc;
      return this;
    }
    public Builder blockComment(String start, String end) {
      this.blockCommentStart = start;
      this.blockCommentEnd = end;
      return this;
    }
    public LanguageDefinition build() {
      return new LanguageDefinition(name, extensions, keywords, lineComment, blockCommentStart, blockCommentEnd);
    }
  }
}