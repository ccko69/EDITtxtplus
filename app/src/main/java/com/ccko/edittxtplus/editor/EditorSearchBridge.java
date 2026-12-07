package com.ccko.edittxtplus.editor;

import androidx.annotation.NonNull;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.EditorSearcher;
public final class EditorSearchBridge {
  private EditorSearchBridge() {
  }
  public static boolean search(@NonNull CodeEditor editor, @NonNull String query, boolean caseSensitive, boolean wholeWord) {
    try {
      EditorSearcher searcher = editor.getSearcher();
      // Safely instantiate SearchOptions via reflection to avoid compile errors if constructor changes
      Class<?> optionsClass = Class.forName("io.github.rosemoe.sora.widget.EditorSearcher$SearchOptions");
      Object options = optionsClass.getConstructors()[0].newInstance(!caseSensitive, wholeWord, false);
      java.lang.reflect.Method searchMethod = searcher.getClass().getMethod("search", String.class, optionsClass);
      searchMethod.invoke(searcher, query, options);
      return true;
    } catch (Throwable t) {
      return false;
    }
  }
  public static boolean stop(@NonNull CodeEditor editor) {
    try {
      editor.getSearcher().stopSearch();
      return true;
    } catch (Throwable t) {
      return false;
    }
  }
  public static boolean next(@NonNull CodeEditor editor) {
    try {
      editor.getSearcher().gotoNext();
      return true;
    } catch (Throwable t) {
      return false;
    }
  }
  public static boolean previous(@NonNull CodeEditor editor) {
    try {
      editor.getSearcher().gotoPrevious();
      return true;
    } catch (Throwable t) {
      return false;
    }
  }
  public static boolean replace(@NonNull CodeEditor editor, @NonNull String replacement) {
    try {
      // editor.getSearcher().replaceThis(replacement);
      editor.getSearcher().replaceCurrentMatch(replacement);
      return true;
    } catch (Throwable t) {
      return false;
    }
  }
  public static boolean replaceAll(@NonNull CodeEditor editor, @NonNull String replacement) {
    try {
      editor.getSearcher().replaceAll(replacement);
      return true;
    } catch (Throwable t) {
      return false;
    }
  }
}