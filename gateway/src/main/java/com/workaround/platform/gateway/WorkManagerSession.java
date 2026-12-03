package com.workaround.platform.gateway;

import java.time.Instant;

record WorkManagerSession(String token, String actor, String remoteAddress, Instant expiresAt) {
  boolean isExpired(Instant now) {
    return expiresAt.isBefore(now);
  }
}
