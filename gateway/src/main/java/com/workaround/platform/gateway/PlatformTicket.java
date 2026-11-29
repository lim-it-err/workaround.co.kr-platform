package com.workaround.platform.gateway;

import java.time.Instant;
import java.util.Map;

record PlatformTicket(
    String id,
    String type,
    Map<String, Object> payload,
    String status,
    int priority,
    String requestedBy,
    String createdAt,
    String updatedAt,
    int attempts,
    int maxAttempts,
    Object result,
    String error,
    String serviceId,
    String targetNode,
    String summary) {
  PlatformTicket withStatus(String status) {
    return new PlatformTicket(id, type, payload, status, priority, requestedBy, createdAt, Instant.now().toString(), attempts, maxAttempts, result, error, serviceId, targetNode, summary);
  }

  PlatformTicket withAttempts(int attempts) {
    return new PlatformTicket(id, type, payload, status, priority, requestedBy, createdAt, Instant.now().toString(), attempts, maxAttempts, result, error, serviceId, targetNode, summary);
  }

  PlatformTicket withResult(Object result) {
    return new PlatformTicket(id, type, payload, status, priority, requestedBy, createdAt, Instant.now().toString(), attempts, maxAttempts, result, error, serviceId, targetNode, summary);
  }

  PlatformTicket withError(String error) {
    return new PlatformTicket(id, type, payload, status, priority, requestedBy, createdAt, Instant.now().toString(), attempts, maxAttempts, result, error, serviceId, targetNode, summary);
  }
}
