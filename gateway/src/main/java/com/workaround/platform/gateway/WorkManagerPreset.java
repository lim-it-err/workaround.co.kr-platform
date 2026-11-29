package com.workaround.platform.gateway;

import java.util.LinkedHashMap;
import java.util.Map;

record WorkManagerPreset(
    String action,
    String label,
    String description,
    boolean requiresTicket,
    String ticketType) {
  String summary(String relatedTicketId) {
    if (requiresTicket && relatedTicketId != null && !relatedTicketId.isBlank()) {
      return label + " for " + relatedTicketId;
    }
    return label;
  }

  Map<String, Object> toMap() {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("action", action);
    response.put("label", label);
    response.put("description", description);
    response.put("requiresTicket", requiresTicket);
    return response;
  }
}
