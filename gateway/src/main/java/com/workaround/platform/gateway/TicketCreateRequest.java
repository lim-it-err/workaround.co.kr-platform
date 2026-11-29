package com.workaround.platform.gateway;

import java.util.Map;

record TicketCreateRequest(
    String type,
    Map<String, Object> payload,
    Integer priority,
    String requestedBy,
    String serviceId,
    String targetNode,
    String summary) {}
