package com.workaround.platform.gateway;

import java.time.Duration;
import java.time.Instant;

record WorkManagerAuthAttempt(int failureCount, Instant lockedUntil) {
  static WorkManagerAuthAttempt unlocked() {
    return new WorkManagerAuthAttempt(0, Instant.EPOCH);
  }

  boolean isLocked(Instant now) {
    return lockedUntil != null && lockedUntil.isAfter(now);
  }

  WorkManagerAuthAttempt registerFailure(Instant now, int maxFailedAttempts, Duration lockDuration) {
    int nextFailureCount = failureCount + 1;
    if (nextFailureCount >= maxFailedAttempts) {
      return new WorkManagerAuthAttempt(0, now.plus(lockDuration));
    }
    return new WorkManagerAuthAttempt(nextFailureCount, Instant.EPOCH);
  }
}
