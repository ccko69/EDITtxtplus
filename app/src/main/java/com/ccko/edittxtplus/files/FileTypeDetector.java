package com.ccko.edittxtplus.files;

public final class FileTypeDetector {
  private FileTypeDetector() {
  }
  /** Checks the first 8KB of a byte array for binary indicators. */
  public static boolean isBinary(byte[] data) {
    if (data == null || data.length == 0)
      return false;
    int checkLength = Math.min(data.length, 8192);
    // 1. Check for null bytes (strongest indicator of binary data)
    for (int i = 0; i < checkLength; i++) {
      if (data[i] == 0) {
        return true;
      }
    }
    // 2. Check magic bytes for common binary formats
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
    return false;
  }
}
