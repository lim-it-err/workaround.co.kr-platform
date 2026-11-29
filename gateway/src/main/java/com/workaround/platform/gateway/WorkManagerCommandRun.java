package com.workaround.platform.gateway;

import java.util.LinkedHashMap;
import java.util.Map;

record WorkManagerCommandRun(
    String id,
    String action,
    String label,
    String note,
    String status,
    String requestedBy,
    String requestedAt,
    String relatedTicketId,
    String workerTicketId,
    String message) {
  Map<String, Object> toMap() {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("id", id);
    response.put("action", action);
    response.put("label", label);
    response.put("note", note);
    response.put("status", status);
    response.put("requestedBy", requestedBy);
    response.put("requestedAt", requestedAt);
    response.put("relatedTicketId", relatedTicketId);
    response.put("workerTicketId", workerTicketId);
    response.put("message", message);
    return response;
  }
}
