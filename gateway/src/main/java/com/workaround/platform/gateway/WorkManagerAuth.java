package com.workaround.platform.gateway;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.workaround.platform.gateway.Text.normalizeText;

/** Work Manager 공유 비밀번호 인증: 세션 토큰 발급·만료, 주소별/전역 실패 잠금. */
final class WorkManagerAuth {
  private final ConcurrentHashMap<String, WorkManagerSession> sessions = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<String, WorkManagerAuthAttempt> attempts = new ConcurrentHashMap<>();
  private final String passwordHash;
  private final Duration sessionTtl;
  private final int maxFailedAttempts;
  private final Duration lockDuration;
  private final ActivityLog activityLog;
  private WorkManagerAuthAttempt globalAttempt = WorkManagerAuthAttempt.unlocked();

  WorkManagerAuth(
      String passwordHash,
      int sessionTtlMinutes,
      int maxFailedAttempts,
      int lockMinutes,
      ActivityLog activityLog) {
    this.passwordHash = normalizeText(passwordHash, "");
    this.sessionTtl = Duration.ofMinutes(Math.max(1, sessionTtlMinutes));
    this.maxFailedAttempts = Math.max(1, maxFailedAttempts);
    this.lockDuration = Duration.ofMinutes(Math.max(1, lockMinutes));
    this.activityLog = activityLog;
  }

  Duration sessionTtl() {
    return sessionTtl;
  }

  synchronized Map<String, Object> authenticate(String remoteAddress, WorkManagerAuthRequest request) {
    cleanupExpiredSessions();
    String normalizedRemoteAddress = normalizeText(remoteAddress, "unknown");
    WorkManagerAuthAttempt attempt = attempts.getOrDefault(
        normalizedRemoteAddress,
        WorkManagerAuthAttempt.unlocked());
    Instant now = Instant.now();
    if (attempt.isLocked(now) || globalAttempt.isLocked(now)) {
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed password attempts");
    }

    String password = request == null ? "" : normalizeText(request.password(), "");
    if (password.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Shared password is required");
    }

    if (!matchesPassword(password)) {
      attempts.put(
          normalizedRemoteAddress,
          attempt.registerFailure(now, maxFailedAttempts, lockDuration));
      globalAttempt = globalAttempt.registerFailure(
          now,
          maxFailedAttempts,
          lockDuration);
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid shared password");
    }

    attempts.remove(normalizedRemoteAddress);
    globalAttempt = WorkManagerAuthAttempt.unlocked();
    String token = UUID.randomUUID().toString() + UUID.randomUUID().toString().replace("-", "");
    Instant expiresAt = now.plus(sessionTtl);
    sessions.put(token, new WorkManagerSession(token, "work-manager", normalizedRemoteAddress, expiresAt));

    activityLog.recordFeed(
        "auth",
        "gateway",
        "Work Manager command gate unlocked",
        "Protected ticket moves and preset commands are available until the session expires.",
        List.of());
    activityLog.recordAudit(
        "auth",
        "gateway",
        "",
        Map.of("remoteAddress", normalizedRemoteAddress, "expiresAt", expiresAt.toString()));

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("token", token);
    response.put("expiresAt", expiresAt.toString());
    response.put("sessionTtlMinutes", sessionTtl.toMinutes());
    response.put("message", "Command gate unlocked");
    return response;
  }

  synchronized String requireSession(String token) {
    cleanupExpiredSessions();
    if (token == null || token.isBlank()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing X-Work-Manager-Token");
    }

    WorkManagerSession session = sessions.get(token);
    if (session == null || session.isExpired(Instant.now())) {
      sessions.remove(token);
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Work Manager session expired");
    }

    return session.actor();
  }

  synchronized void cleanupExpiredSessions() {
    Instant now = Instant.now();
    sessions.entrySet().removeIf(entry -> entry.getValue().isExpired(now));
    attempts.entrySet().removeIf(entry -> !entry.getValue().isLocked(now) && entry.getValue().failureCount() == 0);
    if (!globalAttempt.isLocked(now) && globalAttempt.failureCount() == 0) {
      globalAttempt = WorkManagerAuthAttempt.unlocked();
    }
  }

  private boolean matchesPassword(String password) {
    if (passwordHash.isBlank()) {
      return false;
    }

    byte[] actual = sha256Bytes(password);
    byte[] expected = decodeHexDigest(passwordHash);
    if (expected == null) {
      return false;
    }
    return MessageDigest.isEqual(actual, expected);
  }

  private byte[] sha256Bytes(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return digest.digest(value.getBytes(StandardCharsets.UTF_8));
    } catch (Exception ex) {
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "SHA-256 is unavailable");
    }
  }

  private byte[] decodeHexDigest(String hexDigest) {
    String normalizedHex = normalizeText(hexDigest, "").toLowerCase();
    if (normalizedHex.isBlank() || normalizedHex.length() % 2 != 0) {
      return null;
    }

    byte[] bytes = new byte[normalizedHex.length() / 2];
    for (int index = 0; index < normalizedHex.length(); index += 2) {
      int high = Character.digit(normalizedHex.charAt(index), 16);
      int low = Character.digit(normalizedHex.charAt(index + 1), 16);
      if (high < 0 || low < 0) {
        return null;
      }
      bytes[index / 2] = (byte) ((high << 4) + low);
    }
    return bytes;
  }
}
