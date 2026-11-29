package com.workaround.platform.gateway;

import java.nio.file.Path;

/** 여러 클래스가 같이 쓰는 작은 문자열·경로 헬퍼. */
final class Text {
  private Text() {}

  static String normalizeText(String value, String fallback) {
    if (value == null || value.isBlank()) {
      return fallback;
    }
    return value.trim();
  }

  /** repoRoot 기준 상대 경로(슬래시 통일). */
  static String relativePath(Path repoRoot, Path path) {
    return repoRoot.relativize(path).toString().replace('\\', '/');
  }
}
