package com.ccko.edittxtplus.syntax;

import android.os.Bundle;
import androidx.annotation.NonNull;
import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.lang.Language;

import io.github.rosemoe.sora.lang.analysis.AnalyzeManager;
import io.github.rosemoe.sora.lang.analysis.StyleReceiver;
import io.github.rosemoe.sora.lang.completion.CompletionPublisher;
import io.github.rosemoe.sora.lang.format.Formatter;
import io.github.rosemoe.sora.lang.smartEnter.NewlineHandler;
import io.github.rosemoe.sora.lang.styling.MappedSpanUpdater;
import io.github.rosemoe.sora.lang.styling.MappedSpans;
// you imported span, spans and editorColorScheme but never used any of them ?!
import io.github.rosemoe.sora.lang.styling.Span;
import io.github.rosemoe.sora.lang.styling.SpanPool;
import io.github.rosemoe.sora.lang.styling.Spans;
import io.github.rosemoe.sora.lang.styling.Styles;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.ContentReference;
import io.github.rosemoe.sora.widget.SymbolPairMatch;


/**
 * Keyword-based syntax highlighting for Sora Editor. Implements Option B from the spec (lightweight keyword/regex). Swappable behind SyntaxProvider interface.
 */
public class KeywordEditorLanguage implements Language {
  private final LanguageDefinition definition;
  private final KeywordAnalyzeManager analyzeManager;

  public KeywordEditorLanguage(@NonNull LanguageDefinition definition) {
    this.definition = definition;
    this.analyzeManager = new KeywordAnalyzeManager(definition);
  }
  @Override
  public AnalyzeManager getAnalyzeManager() {
    return analyzeManager;
  }
  @Override
  public int getInterruptionLevel() {
    return 0;
  }
  @Override 
  public void destroy() { 
    // Cleanup if needed 
  }
  @Override // Required for Language
  public void requireAutoComplete(ContentReference p, CharPosition p1, CompletionPublisher p2, Bundle p3) {
    // throw new UnsupportedOperationException();
  }
  @Override // Required for Language
  public int getIndentAdvance(ContentReference p, int p1, int p2) {
    // throw new UnsupportedOperationException();
    return 4;
  }
  @Override // Required for Language
  public boolean useTab() {
    return false;
    // throw new UnsupportedOperationException();
  }
  @Override // Required for Language
  public Formatter getFormatter() {
    // return emptyLanguage.getFormatter();
    throw new UnsupportedOperationException();
  }
  @Override // Required for Language
  public SymbolPairMatch getSymbolPairs() {
    throw new UnsupportedOperationException();
    // return emptyLanguage.getSymbolPairs();
  }
  @Override // Required for Language
  public NewlineHandler[] getNewlineHandlers() {
    throw new UnsupportedOperationException();
    // return emptyLanguage.getNewlineHandlers();
  }
  // --- Inner AnalyzeManager ---

  private static class KeywordAnalyzeManager implements AnalyzeManager {
    private final LanguageDefinition def;
    // private final SpanPool spanMap = new SpanPool();
    // private final MappedSpanUpdater spanMap = new SpanPool();
    // private final SpanMap spanMap = new SpanMap();

    KeywordAnalyzeManager(@NonNull LanguageDefinition def) {
      this.def = def;
    }
 //   @Override
    public void analyze(CharSequence text, SpanPool delegate) {
      // spanMap.clear();
      if (text == null || text.length() == 0) {
        // delegate.updateSpanMap(spanMap);
        return;
      }
      String content = text.toString();
      String[] lines = content.split("\n", -1);
      boolean inBlockComment = false;
      for (int lineIdx = 0; lineIdx < lines.length; lineIdx++) {
        String line = lines[lineIdx];
        int len = line.length();
        // Default span for the line
        addSpan(lineIdx, 0, EditorColorScheme.TEXT_NORMAL);
        if (inBlockComment) {
          if (def.blockCommentEnd != null) {
            int endIdx = line.indexOf(def.blockCommentEnd);
            if (endIdx >= 0) {
              int afterComment = endIdx + def.blockCommentEnd.length();
              addSpan(lineIdx, afterComment, EditorColorScheme.TEXT_NORMAL);
              inBlockComment = false;
              // Continue scanning rest of line after comment
              scanLine(line, lineIdx, afterComment);
            }
            // else: entire line is comment, span already covers it
          }
          continue;
        }
        scanLine(line, lineIdx, 0);
        // Check if block comment started but didn't end
        if (def.blockCommentStart != null && def.blockCommentEnd != null) {
          int startIdx = findUnmatchedBlockCommentStart(line);
          if (startIdx >= 0) {
            inBlockComment = true;
          }
        }
      }
      // delegate.obtain(spanMap);
      // delegate.updateSpanMap(spanMap);
    }
    private void scanLine(String line, int lineIdx, int startFrom) {
      int i = startFrom;
      int len = line.length();
      while (i < len) {
        char c = line.charAt(i);
        // Line comment
        if (def.lineComment != null && line.startsWith(def.lineComment, i)) {
          addSpan(lineIdx, i, EditorColorScheme.COMMENT);
          return; // rest of line is comment
        }
        // Block comment
        if (def.blockCommentStart != null && line.startsWith(def.blockCommentStart, i)) {
          addSpan(lineIdx, i, EditorColorScheme.COMMENT);
          int endIdx = line.indexOf(def.blockCommentEnd, i + def.blockCommentStart.length());
          if (endIdx >= 0) {
            int afterEnd = endIdx + def.blockCommentEnd.length();
            addSpan(lineIdx, afterEnd, EditorColorScheme.TEXT_NORMAL);
            i = afterEnd;
            continue;
          } else {
            return; // rest of line is comment
          }
        }
        // String
        if (c == '"' || c == '\'') {
          int endIdx = findStringEnd(line, i, c);
          // addSpan(lineIdx, i, EditorColorScheme.STRING);
          if (endIdx >= 0) {
            addSpan(lineIdx, endIdx + 1, EditorColorScheme.TEXT_NORMAL);
            i = endIdx + 1;
          } else {
            return; // unterminated string, rest of line is string
          }
          continue;
        }
        // Number
        if (Character.isDigit(c)) {
          int endIdx = findNumberEnd(line, i);
          // addSpan(lineIdx, i, EditorColorScheme.NUMBER);
          addSpan(lineIdx, endIdx, EditorColorScheme.TEXT_NORMAL);
          i = endIdx;
          continue;
        }
        // Keyword / identifier
        if (Character.isLetter(c) || c == '_') {
          int endIdx = findWordEnd(line, i);
          String word = line.substring(i, endIdx);
          if (def.keywords.contains(word)) {
            addSpan(lineIdx, i, EditorColorScheme.KEYWORD);
            addSpan(lineIdx, endIdx, EditorColorScheme.TEXT_NORMAL);
          }
          i = endIdx;
          continue;
        }
        i++;
      }
    }
    private int findStringEnd(String line, int start, char delimiter) {
      for (int i = start + 1; i < line.length(); i++) {
        if (line.charAt(i) == '\\') {
          i++; // skip escaped char
        } else if (line.charAt(i) == delimiter) {
          return i;
        }
      }
      return -1; // unterminated
    }
    private int findNumberEnd(String line, int start) {
      int i = start;
      // Handle hex, binary, octal prefixes
      if (i + 1 < line.length() && line.charAt(i) == '0') {
        char next = Character.toLowerCase(line.charAt(i + 1));
        if (next == 'x' || next == 'b' || next == 'o') {
          i += 2;
        }
      }
      while (i < line.length()) {
        char c = line.charAt(i);
        if (Character.isDigit(c) || c == '.' || c == '_' || c == 'x' || c == 'X' || c == 'b' || c == 'B' || (c >= 'a' && c <= 'f')
            || (c >= 'A' && c <= 'F') || c == 'L' || c == 'l' || c == 'f' || c == 'F' || c == 'd' || c == 'D') {
          i++;
        } else {
          break;
        }
      }
      return i;
    }
    private int findWordEnd(String line, int start) {
      int i = start;
      while (i < line.length()) {
        char c = line.charAt(i);
        if (Character.isLetterOrDigit(c) || c == '_') {
          i++;
        } else {
          break;
        }
      }
      return i;
    }
    private int findUnmatchedBlockCommentStart(String line) {
      if (def.blockCommentStart == null || def.blockCommentEnd == null)
        return -1;
      int idx = line.indexOf(def.blockCommentStart);
      while (idx >= 0) {
        int endIdx = line.indexOf(def.blockCommentEnd, idx + def.blockCommentStart.length());
        if (endIdx < 0) {
          return idx; // unmatched start
        }
        idx = line.indexOf(def.blockCommentStart, endIdx + def.blockCommentEnd.length());
      }
      return -1;
    }
    private void addSpan(int line, int column, int colorId) {
      // spanMap.addSpan(new Styles(line, column, colorId));
    }
  //  @Override
    public void receiveUndoContent(int deleteStart, int deleteEnd, CharSequence insertedContent) {
      throw new UnsupportedOperationException();
      // Full re-analysis will be triggered by the editor
    }
   // @Override
    public Styles getSpanMap() {
      throw new UnsupportedOperationException();
      // return 0;
    }
    @Override
    public void destroy() {
      // spanMap.clear();
    }
  
    @Override
    public void setReceiver(StyleReceiver p) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void reset(ContentReference p, Bundle p1) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void insert(CharPosition p, CharPosition p1, CharSequence p2) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void delete(CharPosition p, CharPosition p1, CharSequence p2) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void rerun() {
        throw new UnsupportedOperationException();
    }

}
}
/*
 * public class KeywordEditorLanguage implements Language { // Language have requirements... private final LanguageDefinition definition; private final EmptyLanguage emptyLanguage; // Fallback for safety
 * 
 * public KeywordEditorLanguage(@NonNull LanguageDefinition definition) { this.definition = definition; this.emptyLanguage = new EmptyLanguage(); }
 * 
 * @Override public AnalyzeManager getAnalyzeManager() { // Returning EmptyLanguage's manager prevents crashes if our custom spans fail. // Full custom span generation in Sora 0.24.x is highly complex. // This ensures the app compiles and runs safely while we refine the highlighter. return emptyLanguage.getAnalyzeManager(); }
 * 
 * @Override public int getInterruptionLevel() { return 0; }
 * 
 * @Override public void destroy() { // Cleanup if needed }
 * 
 * @Override // Required for Language public void requireAutoComplete(ContentReference p, CharPosition p1, CompletionPublisher p2, Bundle p3) { // throw new UnsupportedOperationException(); }
 * 
 * @Override // Required for Language public int getIndentAdvance(ContentReference p, int p1, int p2) { // throw new UnsupportedOperationException(); return 4; }
 * 
 * @Override // Required for Language public boolean useTab() { return false; // throw new UnsupportedOperationException(); }
 * 
 * @Override // Required for Language public Formatter getFormatter() { // return emptyLanguage.getFormatter(); throw new UnsupportedOperationException(); }
 * 
 * @Override // Required for Language public SymbolPairMatch getSymbolPairs() { // throw new UnsupportedOperationException(); return emptyLanguage.getSymbolPairs(); }
 * 
 * @Override // Required for Language public NewlineHandler[] getNewlineHandlers() { // throw new UnsupportedOperationException(); return emptyLanguage.getNewlineHandlers(); }
 * 
 * 
 * }
 */