package app.swapr.listing.service;

import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Collectors;

enum ImageType {
  JPEG("image/jpeg", new Signature(0, bytes(0xFF, 0xD8, 0xFF))),
  PNG("image/png", new Signature(0, bytes(0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'))),
  WEBP("image/webp", new Signature(0, bytes('R', 'I', 'F', 'F')), new Signature(8, bytes('W', 'E', 'B', 'P')));

  static final int SIGNATURE_LENGTH = 12;

  private final String contentType;

  private final Signature[] signatures;

  ImageType(String contentType, Signature... signatures) {
    this.contentType = contentType;
    this.signatures = signatures;
  }

  boolean matches(byte[] start) {
    return Arrays.stream(signatures).allMatch(signature -> signature.in(start));
  }

  static Optional<ImageType> of(String contentType) {
    return Arrays.stream(values()).filter(type -> type.contentType.equals(contentType)).findFirst();
  }

  static String contentTypes() {
    return Arrays.stream(values()).map(type -> type.contentType).collect(Collectors.joining(", "));
  }

  private static byte[] bytes(int... values) {
    byte[] bytes = new byte[values.length];
    for (int i = 0; i < values.length; i++) {
      bytes[i] = (byte) values[i];
    }
    return bytes;
  }

  private record Signature(int offset, byte[] expected) {

    boolean in(byte[] start) {
      return start.length >= offset + expected.length
          && Arrays.equals(start, offset, offset + expected.length, expected, 0, expected.length);
    }
  }
}
