package com.ccko.edittxtplus.editor;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.ccko.edittxtplus.R;
import com.ccko.edittxtplus.settings.SettingsRepository;
import com.ccko.edittxtplus.syntax.TextMateHelper;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.widget.CodeEditor;
/** Line-oriented editing commands used by the Extra keyboard. */
public final class ExtraKeyboardCommands {
  private ExtraKeyboardCommands() {
  }
  public static void duplicate(@NonNull CodeEditor editor) {
    LineRange range = LineRange.from(editor);
    if (range == null)
      return;
    String block = range.document.substring(range.startIndex, range.endIndex);
    String prefix = "";
    if (range.endIndex == range.document.length() && !endsWithLineSeparator(block)) {
      prefix = lineSeparatorForDocument(range.document);
    }
    String insertion = prefix + block;
    int insertionStart = range.endIndex;
    range.content.replace(range.endIndex, range.endIndex, insertion);
    selectOffsets(editor, insertionStart + prefix.length(), insertionStart + insertion.length());
  }
  public static void copy(@NonNull CodeEditor editor) {
    LineRange range = LineRange.from(editor);
    if (range == null)
      return;
    String lines = range.document.substring(range.startIndex, range.endIndex);
    ClipboardManager clipboard = (ClipboardManager) editor
      .getContext()
      .getSystemService(Context.CLIPBOARD_SERVICE);
    if (clipboard != null) {
      clipboard.setPrimaryClip(ClipData.newPlainText("EDITtxt+ lines", lines));
    }
  }
  public static void delete(@NonNull CodeEditor editor) {
    LineRange range = LineRange.from(editor);
    if (range == null)
      return;
    int deleteStart = range.startIndex;
    int deleteEnd = range.endIndex;
    if (range.firstLine == 0 && range.lastLine == range.lineCount - 1) {
      deleteStart = 0;
      deleteEnd = range.content.length();
    } else if (range.lastLine == range.lineCount - 1 && range.firstLine > 0) {
      // Remove the separator before the final block as well, so no extra blank
      // line is left behind when deleting through end-of-file.
      deleteStart = range.content.getCharIndex(range.firstLine - 1, 0)
        + range.content.getColumnCount(range.firstLine - 1);
      deleteEnd = range.content.length();
    }
    range.content.replace(deleteStart, deleteEnd, "");
    setCaretOffset(editor, Math.min(deleteStart, range.content.length()));
  }
  public static void moveUp(@NonNull CodeEditor editor) {
    LineRange range = LineRange.from(editor);
    if (range == null || range.firstLine <= 0)
      return;
    int previousStart = range.content.getCharIndex(range.firstLine - 1, 0);
    String previous = range.document.substring(previousStart, range.startIndex);
    String selected = range.document.substring(range.startIndex, range.endIndex);
    String replacement;
    int selectedLength = selected.length();
    if (endsWithLineSeparator(previous) && !endsWithLineSeparator(selected)) {
      String separator = trailingLineSeparator(previous);
      replacement = selected + separator
        + previous.substring(0, previous.length() - separator.length());
    } else {
      replacement = selected + previous;
    }
    range.content.replace(previousStart, range.endIndex, replacement);
    selectOffsets(editor, previousStart, previousStart + selectedLength);
  }
  public static void moveDown(@NonNull CodeEditor editor) {
    LineRange range = LineRange.from(editor);
    if (range == null || range.lastLine >= range.lineCount - 1)
      return;
    int nextLine = range.lastLine + 1;
    int nextEnd = nextLine + 1 < range.lineCount ? range.content.getCharIndex(nextLine + 1, 0)
      : range.content.length();
    String selected = range.document.substring(range.startIndex, range.endIndex);
    String next = range.document.substring(range.endIndex, nextEnd);
    String replacement;
    int newSelectionStart;
    int newSelectionEnd;
    if (endsWithLineSeparator(selected) && !endsWithLineSeparator(next)) {
      // The next line is the final unterminated line (or Sora's empty final
      // line after a trailing separator). Move the separator to the new
      // boundary instead of leaving it after the moved block.
      String separator = trailingLineSeparator(selected);
      String selectedWithoutTrailingSeparator = selected
        .substring(0, selected.length() - separator.length());
      replacement = next + separator + selectedWithoutTrailingSeparator;
      newSelectionStart = range.startIndex + next.length() + separator.length();
      newSelectionEnd = newSelectionStart + selectedWithoutTrailingSeparator.length();
    } else {
      replacement = next + selected;
      newSelectionStart = range.startIndex + next.length();
      newSelectionEnd = newSelectionStart + selected.length();
    }
    range.content.replace(range.startIndex, nextEnd, replacement);
    selectOffsets(editor, newSelectionStart, newSelectionEnd);
  }
  public static void indent(@NonNull CodeEditor editor, @NonNull Context context) {
    transformIndentation(editor, context, true);
  }
  public static void unindent(@NonNull CodeEditor editor, @NonNull Context context) {
    transformIndentation(editor, context, false);
  }
  public static boolean toggleComment(@NonNull CodeEditor editor, @Nullable String languageNameOrNull, @Nullable String fileName) {
    LineRange range = LineRange.from(editor);
    if (range == null)
      return false;
    TextMateHelper.CommentConfiguration config = TextMateHelper
      .getInstance(editor.getContext())
      .getCommentConfiguration(languageNameOrNull, fileName);
    if (config == null) {
      Toast
        .makeText(editor.getContext(), R.string.extra_keyboard_comment_unavailable,
          Toast.LENGTH_SHORT)
        .show();
      return false;
    }
    final String lineComment = config.lineComment;
    final String blockStart = config.blockCommentStart;
    final String blockEnd = config.blockCommentEnd;
    if (lineComment != null) {
      transformLines(editor, range, line -> toggleLineComment(line, lineComment));
    } else if (blockStart != null && blockEnd != null) {
      transformLines(editor, range, line -> toggleBlockCommentLine(line, blockStart, blockEnd));
    }
    return true;
  }
  private static void transformIndentation(@NonNull CodeEditor editor, @NonNull Context context, boolean addIndent) {
    LineRange range = LineRange.from(editor);
    if (range == null)
      return;
    SettingsRepository settings = SettingsRepository.get(context.getApplicationContext());
    int tabWidth = Math.max(1, Math.min(16, settings.getTabWidth()));
    String indentUnit = settings.isInsertSpacesForTab() ? repeat(' ', tabWidth) : "\t";
    int caretLine = editor.getCursor().getRightLine();
    int caretColumn = editor.getCursor().getRightColumn();
    int removedAtCaret = 0;
    StringBuilder replacement = new StringBuilder(range.endIndex - range.startIndex
      + (addIndent ? indentUnit.length() * range.lineCountInRange : 0));
    for (int lineNumber = range.firstLine; lineNumber <= range.lastLine; lineNumber++) {
      String line = range.content.getLineString(lineNumber);
      String changed;
      if (addIndent) {
        changed = indentUnit + line;
      } else {
        int removeCount = indentationToRemove(line, tabWidth);
        changed = line.substring(removeCount);
        if (lineNumber == caretLine) {
          removedAtCaret = Math.min(caretColumn, removeCount);
        }
      }
      replacement.append(changed);
      replacement.append(range.separatorAfter(lineNumber));
    }
    String nextText = replacement.toString();
    if (nextText.equals(range.document.substring(range.startIndex, range.endIndex))) {
      return;
    }
    range.content.replace(range.startIndex, range.endIndex, nextText);
    if (range.hasSelection) {
      selectOffsets(editor, range.startIndex, range.startIndex + nextText.length());
    } else {
      int nextColumn = addIndent ? caretColumn + indentUnit.length()
        : Math.max(0, caretColumn - removedAtCaret);
      editor.setSelection(caretLine, Math.min(nextColumn, range.content.getColumnCount(caretLine)));
    }
  }
  private static void transformLines(@NonNull CodeEditor editor, @NonNull LineRange range, @NonNull LineTransform transform) {
    int caretLine = editor.getCursor().getRightLine();
    int caretColumn = editor.getCursor().getRightColumn();
    int nextCaretColumn = caretColumn;
    StringBuilder replacement = new StringBuilder(range.endIndex - range.startIndex);
    for (int lineNumber = range.firstLine; lineNumber <= range.lastLine; lineNumber++) {
      String line = range.content.getLineString(lineNumber);
      String changed = transform.apply(line);
      if (lineNumber == caretLine) {
        int prefixDelta = changed.length() - line.length();
        int indentation = leadingWhitespaceLength(line);
        if (caretColumn >= indentation) {
          nextCaretColumn = Math.max(indentation, caretColumn + prefixDelta);
        } else {
          nextCaretColumn = caretColumn;
        }
      }
      replacement.append(changed);
      replacement.append(range.separatorAfter(lineNumber));
    }
    String nextText = replacement.toString();
    if (nextText.equals(range.document.substring(range.startIndex, range.endIndex))) {
      return;
    }
    range.content.replace(range.startIndex, range.endIndex, nextText);
    if (range.hasSelection) {
      selectOffsets(editor, range.startIndex, range.startIndex + nextText.length());
    } else {
      editor
        .setSelection(caretLine,
          Math.min(nextCaretColumn, range.content.getColumnCount(caretLine)));
    }
  }
  private static String toggleLineComment(String line, String marker) {
    int indentLength = leadingWhitespaceLength(line);
    String indentation = line.substring(0, indentLength);
    String body = line.substring(indentLength);
    if (body.startsWith(marker)) {
      body = body.substring(marker.length());
      if (body.startsWith(" "))
        body = body.substring(1);
      return indentation + body;
    }
    return indentation + marker + " " + body;
  }
  private static String toggleBlockCommentLine(String line, String start, String end) {
    int indentLength = leadingWhitespaceLength(line);
    String indentation = line.substring(0, indentLength);
    String body = line.substring(indentLength);
    int trailingStart = body.length();
    while (trailingStart > 0) {
      char c = body.charAt(trailingStart - 1);
      if (c != ' ' && c != '\t')
        break;
      trailingStart--;
    }
    String content = body.substring(0, trailingStart);
    String trailing = body.substring(trailingStart);
    if (content.startsWith(start) && content.endsWith(end)
      && content.length() >= start.length() + end.length()) {
      int bodyStart = start.length();
      int bodyEnd = content.length() - end.length();
      if (bodyStart < bodyEnd && content.charAt(bodyStart) == ' ')
        bodyStart++;
      if (bodyEnd > bodyStart && content.charAt(bodyEnd - 1) == ' ')
        bodyEnd--;
      return indentation + content.substring(bodyStart, bodyEnd) + trailing;
    }
    return indentation + start + " " + content + " " + end + trailing;
  }
  private static int indentationToRemove(String line, int tabWidth) {
    if (line.startsWith("\t"))
      return 1;
    int count = 0;
    while (count < line.length() && count < tabWidth && line.charAt(count) == ' ') {
      count++;
    }
    return count;
  }
  private static int leadingWhitespaceLength(String line) {
    int count = 0;
    while (count < line.length()) {
      char c = line.charAt(count);
      if (c != ' ' && c != '\t')
        break;
      count++;
    }
    return count;
  }
  private static String repeat(char value, int count) {
    StringBuilder result = new StringBuilder(count);
    for (int i = 0; i < count; i++)
      result.append(value);
    return result.toString();
  }
  private static boolean endsWithLineSeparator(String text) {
    return text.endsWith("\n") || text.endsWith("\r");
  }
  @NonNull
  private static String trailingLineSeparator(String text) {
    if (text.endsWith("\r\n"))
      return "\r\n";
    if (text.endsWith("\n"))
      return "\n";
    return "\r";
  }
  @NonNull
  private static String lineSeparatorForDocument(String text) {
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == '\r') {
        return i + 1 < text.length() && text.charAt(i + 1) == '\n' ? "\r\n" : "\r";
      }
      if (c == '\n')
        return "\n";
    }
    return "\n";
  }
  private static void selectOffsets(@NonNull CodeEditor editor, int start, int end) {
    Content content = editor.getText();
    int safeStart = Math.max(0, Math.min(start, content.length()));
    int safeEnd = Math.max(safeStart, Math.min(end, content.length()));
    if (safeStart == safeEnd) {
      setCaretOffset(editor, safeStart);
      return;
    }
    var startPosition = content.getIndexer().getCharPosition(safeStart);
    var endPosition = content.getIndexer().getCharPosition(safeEnd);
    editor
      .setSelectionRegion(startPosition.getLine(), startPosition.getColumn(), endPosition.getLine(),
        endPosition.getColumn(), false);
  }
  private static void setCaretOffset(@NonNull CodeEditor editor, int offset) {
    Content content = editor.getText();
    int safeOffset = Math.max(0, Math.min(offset, content.length()));
    var position = content.getIndexer().getCharPosition(safeOffset);
    editor.setSelection(position.getLine(), position.getColumn());
  }

  private interface LineTransform {
    String apply(String line);
  }

  private static final class LineRange {
    final Content content;
    final String document;
    final int lineCount;
    final int firstLine;
    final int lastLine;
    final int startIndex;
    final int endIndex;
    final boolean hasSelection;
    final int lineCountInRange;

    private LineRange(Content content, String document, int lineCount, int firstLine, int lastLine,
      int startIndex, int endIndex, boolean hasSelection) {
      this.content = content;
      this.document = document;
      this.lineCount = lineCount;
      this.firstLine = firstLine;
      this.lastLine = lastLine;
      this.startIndex = startIndex;
      this.endIndex = endIndex;
      this.hasSelection = hasSelection;
      this.lineCountInRange = lastLine - firstLine + 1;
    }
    @Nullable
    static LineRange from(@NonNull CodeEditor editor) {
      Content content = editor.getText();
      int lineCount = content.getLineCount();
      if (lineCount <= 0)
        return null;
      var cursor = editor.getCursor();
      boolean hasSelection = cursor.isSelected();
      int leftIndex = Math.min(cursor.getLeft(), cursor.getRight());
      int rightIndex = Math.max(cursor.getLeft(), cursor.getRight());
      var left = content.getIndexer().getCharPosition(leftIndex);
      var right = content.getIndexer().getCharPosition(rightIndex);
      int firstLine = hasSelection ? left.getLine() : right.getLine();
      int lastLine = hasSelection ? right.getLine() : right.getLine();
      if (hasSelection && lastLine > firstLine && right.getColumn() == 0) {
        lastLine--;
      }
      firstLine = Math.max(0, Math.min(firstLine, lineCount - 1));
      lastLine = Math.max(firstLine, Math.min(lastLine, lineCount - 1));
      int start = content.getCharIndex(firstLine, 0);
      int end = lastLine + 1 < lineCount ? content.getCharIndex(lastLine + 1, 0) : content.length();
      return new LineRange(content, content.toString(), lineCount, firstLine, lastLine, start, end,
        hasSelection);
    }
    @NonNull
    String separatorAfter(int lineNumber) {
      String full = document;
      int lineStart = content.getCharIndex(lineNumber, 0);
      int textEnd = lineStart + content.getLineString(lineNumber).length();
      int separatorEnd = lineNumber + 1 < lineCount ? content.getCharIndex(lineNumber + 1, 0)
        : content.length();
      if (textEnd >= separatorEnd)
        return "";
      return full.substring(textEnd, separatorEnd);
    }
  }
}
