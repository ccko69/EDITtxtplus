package com.ccko.edittxtplus.files;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
public final class FileTypeDetector {
  private FileTypeDetector() {
  }
  /** Checks the first 8KB of a byte array for binary indicators using UTF-8 rules. */
  public static boolean isBinary(byte[] data) {
    return isBinary(data, StandardCharsets.UTF_8, 0);
  }
  /**
   * Checks common binary signatures and control characters using the charset
   * selected for the file. UTF-16 text naturally contains zero bytes in its
   * encoded form, so those bytes must not be treated as a binary-file signal.
   */
  public static boolean isBinary(byte[] data, Charset charset, int contentOffset) {
    if (data == null || data.length == 0) {
      return false;
    }
    // Check magic bytes before charset-aware control-character detection.
    if (data.length >= 4) {
      // PNG
      if (data[0] == (byte) 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47)
        return true;
      // JPEG
      if (data[0] == (byte) 0xFF && data[1] == (byte) 0xD8 && data[2] == (byte) 0xFF)
        return true;
      // PDF (%PDF)
      if (data[0] == 0x25 && data[1] == 0x50 && data[2] == 0x44 && data[3] == 0x46)
        return true;
      // ZIP / APK / DOCX / XLSX / PPTX
      if (data[0] == 0x50 && data[1] == 0x4B && (data[2] == 0x03 || data[2] == 0x05 || data[2] == 0x07))
        return true;
      // ELF (Executables)
      if (data[0] == 0x7F && data[1] == 0x45 && data[2] == 0x4C && data[3] == 0x46)
        return true;
    }
    if (data.length >= 6) {
      // GIF
      if (data[0] == 0x47 && data[1] == 0x49 && data[2] == 0x46)
        return true;
    }
    int offset = Math.max(0, Math.min(contentOffset, data.length));
    int checkLength = Math.min(data.length - offset, 8192);
    if (charset.equals(StandardCharsets.UTF_16LE) || charset.equals(StandardCharsets.UTF_16BE)) {
      // Keep UTF-16 code units intact when sampling.
      checkLength -= checkLength % 2;
      if (checkLength <= 0) {
        return false;
      }
      String sample = new String(data, offset, checkLength, charset);
      for (int i = 0; i < sample.length(); i++) {
        char value = sample.charAt(i);
        if (Character.isISOControl(value) && value != '\n' && value != '\r' && value != '\t' && value != '\f') {
          return true;
        }
      }
      return false;
    }
    // Null bytes remain a strong binary indicator for single-byte/UTF-8 text.
    for (int i = offset; i < offset + checkLength; i++) {
      if (data[i] == 0) {
        return true;
      }
    }
    return false;
  }
}
