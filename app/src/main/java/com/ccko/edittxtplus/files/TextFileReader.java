package com.ccko.edittxtplus.files;

import java.io.BufferedInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import com.ccko.edittxtplus.files.FileTypeDetector;
/** Bounded, streaming text-file reader. The caller owns and closes the input stream. */
public final class TextFileReader {
  public static final long DEFAULT_MAX_BYTES = 25L * 1024L * 1024L;
  private static final int PROBE_BYTES = 8192;

  private TextFileReader() {
  }
  public static Result read(InputStream source, Charset fallbackCharset, long maxBytes) throws IOException {
    if (maxBytes < 0) {
      throw new IllegalArgumentException("maxBytes must not be negative");
    }
    BufferedInputStream buffered = new BufferedInputStream(source);
    byte[] probe = new byte[PROBE_BYTES];
    int probeLength = 0;
    buffered.mark(PROBE_BYTES + 1);
    while (probeLength < probe.length) {
      int count = buffered.read(probe, probeLength, probe.length - probeLength);
      if (count < 0) {
        break;
      }
      if (count == 0) {
        int single = buffered.read();
        if (single < 0) {
          break;
        }
        probe[probeLength++] = (byte) single;
      } else {
        probeLength += count;
      }
    }
    buffered.reset();
    if (probeLength > maxBytes) {
      throw new FileTooLargeException(maxBytes);
    }
    Charset charset = fallbackCharset;
    int bomLength = 0;
    if (probeLength >= 3 && (probe[0] & 0xFF) == 0xEF && (probe[1] & 0xFF) == 0xBB && (probe[2] & 0xFF) == 0xBF) {
      charset = StandardCharsets.UTF_8;
      bomLength = 3;
    } else if (probeLength >= 2 && (probe[0] & 0xFF) == 0xFF && (probe[1] & 0xFF) == 0xFE) {
      charset = StandardCharsets.UTF_16LE;
      bomLength = 2;
    } else if (probeLength >= 2 && (probe[0] & 0xFF) == 0xFE && (probe[1] & 0xFF) == 0xFF) {
      charset = StandardCharsets.UTF_16BE;
      bomLength = 2;
    }
    byte[] sample = new byte[probeLength];
    System.arraycopy(probe, 0, sample, 0, probeLength);
    boolean binary = FileTypeDetector.isBinary(sample, charset, bomLength);
    long remainingLimit = maxBytes - bomLength;
    skipFully(buffered, bomLength);
    LimitedInputStream limited = new LimitedInputStream(buffered, remainingLimit, maxBytes);
    StringBuilder text = new StringBuilder(Math.min(Math.max(probeLength, 16), 8192));
    char[] chars = new char[8192];
    Reader reader = new InputStreamReader(limited, charset);
    int count;
    while ((count = reader.read(chars)) != -1) {
      text.append(chars, 0, count);
    }
    return new Result(text.toString(), charset, binary, limited.getBytesRead() + bomLength);
  }
  private static void skipFully(InputStream input, int count) throws IOException {
    int remaining = count;
    while (remaining > 0) {
      long skipped = input.skip(remaining);
      if (skipped > 0) {
        remaining -= (int) skipped;
      } else if (input.read() == -1) {
        throw new IOException("Unexpected end of file while reading byte-order mark");
      } else {
        remaining--;
      }
    }
  }

  public static final class Result {
    public final String text;
    public final Charset charset;
    public final boolean isBinary;
    public final long bytesRead;

    private Result(String text, Charset charset, boolean isBinary, long bytesRead) {
      this.text = text;
      this.charset = charset;
      this.isBinary = isBinary;
      this.bytesRead = bytesRead;
    }
  }

  public static final class FileTooLargeException extends IOException {
    public final long maxBytes;

    private FileTooLargeException(long maxBytes) {
      super("File exceeds the " + maxBytes + " byte text-editor limit");
      this.maxBytes = maxBytes;
    }
  }

  private static final class LimitedInputStream extends FilterInputStream {
    private long remaining;
    private final long maxBytes;
    private long bytesRead;

    private LimitedInputStream(InputStream input, long remaining, long maxBytes) {
      super(input);
      this.remaining = remaining;
      this.maxBytes = maxBytes;
    }
    @Override
    public int read() throws IOException {
      if (remaining == 0) {
        return checkForExtraByte();
      }
      int value = super.read();
      if (value != -1) {
        remaining--;
        bytesRead++;
      }
      return value;
    }
    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
      if (length == 0) {
        return 0;
      }
      if (remaining == 0) {
        return checkForExtraByte();
      }
      int allowed = (int) Math.min((long) length, remaining);
      int count = super.read(buffer, offset, allowed);
      if (count > 0) {
        remaining -= count;
        bytesRead += count;
      }
      return count;
    }
    private int checkForExtraByte() throws IOException {
      int extra = super.read();
      if (extra != -1) {
        throw new FileTooLargeException(maxBytes);
      }
      return -1;
    }
    private long getBytesRead() {
      return bytesRead;
    }
  }
}
