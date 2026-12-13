package com.ccko.edittxtplus.files;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
/** Standalone regression tests; run with tools/test-text-file-reader.sh. */
public final class TextFileReaderSmokeTest {
  public static void main(String[] args) throws Exception {
    readsUtf8Text();
    stripsUtf8Bom();
    readsUtf16LeBom();
    readsUtf16BeBom();
    detectsBinarySignatures();
    acceptsExactLimit();
    rejectsFilesLargerThanLimit();
    rejectsBOMWhenItExceedsLimit();
    leavesSourceStreamOpenForCaller();
    System.out.println("TextFileReaderSmokeTest: 9 checks passed");
  }
  private static void readsUtf8Text() throws Exception {
    TextFileReader.Result result = TextFileReader.read(new ByteArrayInputStream(
      "alpha\nβeta".getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8, 1024);
    equal("alpha\nβeta", result.text, "UTF-8 text");
    equal(StandardCharsets.UTF_8, result.charset, "UTF-8 charset");
    check(!result.isBinary, "UTF-8 text must not be binary");
  }
  private static void stripsUtf8Bom() throws Exception {
    byte[] bytes = new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'o', 'k' };
    TextFileReader.Result result = TextFileReader.read(new ByteArrayInputStream(bytes), StandardCharsets.ISO_8859_1, 1024);
    equal("ok", result.text, "UTF-8 BOM text");
    equal(StandardCharsets.UTF_8, result.charset, "UTF-8 BOM charset");
  }
  private static void readsUtf16LeBom() throws Exception {
    byte[] body = "hello".getBytes(StandardCharsets.UTF_16LE);
    byte[] bytes = new byte[body.length + 2];
    bytes[0] = (byte) 0xFF;
    bytes[1] = (byte) 0xFE;
    System.arraycopy(body, 0, bytes, 2, body.length);
    TextFileReader.Result result = TextFileReader.read(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8, 1024);
    equal("hello", result.text, "UTF-16LE BOM text");
    equal(StandardCharsets.UTF_16LE, result.charset, "UTF-16LE BOM charset");
    check(!result.isBinary, "UTF-16LE text must not be binary");
  }
  private static void readsUtf16BeBom() throws Exception {
    byte[] body = "hello".getBytes(StandardCharsets.UTF_16BE);
    byte[] bytes = new byte[body.length + 2];
    bytes[0] = (byte) 0xFE;
    bytes[1] = (byte) 0xFF;
    System.arraycopy(body, 0, bytes, 2, body.length);
    TextFileReader.Result result = TextFileReader.read(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8, 1024);
    equal("hello", result.text, "UTF-16BE BOM text");
    equal(StandardCharsets.UTF_16BE, result.charset, "UTF-16BE BOM charset");
    check(!result.isBinary, "UTF-16BE text must not be binary");
  }
  private static void detectsBinarySignatures() throws Exception {
    byte[] png = new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A };
    TextFileReader.Result result = TextFileReader.read(new ByteArrayInputStream(png), StandardCharsets.UTF_8, 1024);
    check(result.isBinary, "PNG signature must be detected as binary");
  }
  private static void acceptsExactLimit() throws Exception {
    byte[] bytes = "12345".getBytes(StandardCharsets.UTF_8);
    TextFileReader.Result result = TextFileReader.read(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8, bytes.length);
    equal("12345", result.text, "content at exact byte limit");
    equal((long) bytes.length, result.bytesRead, "exact byte count");
  }
  private static void rejectsFilesLargerThanLimit() throws Exception {
    byte[] bytes = "123456".getBytes(StandardCharsets.UTF_8);
    try {
      TextFileReader.read(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8, 5);
      throw new AssertionError("Expected FileTooLargeException");
    } catch (TextFileReader.FileTooLargeException expected) {
      // Expected: the reader must detect one byte beyond the limit.
    }
  }
  private static void rejectsBOMWhenItExceedsLimit() throws Exception {
    byte[] bytes = new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'x' };
    try {
      TextFileReader.read(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8, 2);
      throw new AssertionError("Expected FileTooLargeException for a BOM beyond the limit");
    } catch (TextFileReader.FileTooLargeException expected) {
      // The byte limit includes the BOM, not only decoded text.
    }
  }
  private static void leavesSourceStreamOpenForCaller() throws Exception {
    TrackingInputStream input = new TrackingInputStream("owned by caller".getBytes(StandardCharsets.UTF_8));
    TextFileReader.read(input, StandardCharsets.UTF_8, 1024);
    check(!input.closed, "reader must not close a caller-owned input stream");
    input.close();
    check(input.closed, "caller can close its input stream");
  }

  private static final class TrackingInputStream extends ByteArrayInputStream {
    private boolean closed;

    private TrackingInputStream(byte[] bytes) {
      super(bytes);
    }
    @Override
    public void close() throws IOException {
      closed = true;
      super.close();
    }
  }

  private static void check(boolean condition, String message) {
    if (!condition)
      throw new AssertionError(message);
  }
  private static void equal(Object expected, Object actual, String message) {
    if (!expected.equals(actual)) {
      throw new AssertionError(message + ": expected <" + expected + "> but was <" + actual + ">");
    }
  }
}
