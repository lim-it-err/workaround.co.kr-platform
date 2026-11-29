package com.workaround.platform.gateway;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.workaround.platform.gateway.Text.normalizeText;

/** 워커가 폴링하는 인메모리 티켓 큐: 생성 → claim → complete/fail/waiting_llm. */
final class TicketQueue {
  private final ConcurrentHashMap<String, PlatformTicket> tickets = new ConcurrentHashMap<>();

  TicketQueue() {
    seedTickets();
  }

  long countByStatus(String status) {
    return tickets.values().stream().filter(ticket -> status.equals(ticket.status())).count();
  }

  List<PlatformTicket> tickets() {
    return tickets.values().stream()
        .sorted(Comparator.comparing(PlatformTicket::createdAt).reversed())
        .toList();
  }

  PlatformTicket ticket(String ticketId) {
    PlatformTicket ticket = tickets.get(ticketId);
    if (ticket == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found");
    }
    return ticket;
  }

  synchronized PlatformTicket createTicket(TicketCreateRequest request) {
    TicketCreateRequest safeRequest = request == null
        ? new TicketCreateRequest(null, null, null, null, null, null, null)
        : request;
    String type = normalizeText(safeRequest.type(), "job.platform.dev-ticket");
    String requestedBy = normalizeText(safeRequest.requestedBy(), "frontend");
    String targetNode = normalizeText(safeRequest.targetNode(), "ion2");
    String serviceId = normalizeText(safeRequest.serviceId(), "elevator-service");
    String summary = normalizeText(safeRequest.summary(), type);
    int priority = safeRequest.priority() == null ? 5 : safeRequest.priority();
    Map<String, Object> payload = safeRequest.payload() == null ? Map.of() : new LinkedHashMap<>(safeRequest.payload());

    PlatformTicket ticket = new PlatformTicket(
        UUID.randomUUID().toString(),
        type,
        payload,
        "queued",
        priority,
        requestedBy,
        Instant.now().toString(),
        Instant.now().toString(),
        0,
        3,
        null,
        null,
        serviceId,
        targetNode,
        summary);
    tickets.put(ticket.id(), ticket);
    return ticket;
  }

  synchronized PlatformTicket claimTicket(String ticketId) {
    PlatformTicket ticket = ticket(ticketId);
    if (!ticket.status().equals("queued") && !ticket.status().equals("retrying") && !ticket.status().equals("waiting_llm")) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket is not claimable");
    }
    PlatformTicket updated = ticket.withStatus("running").withAttempts(ticket.attempts() + 1);
    tickets.put(ticketId, updated);
    return updated;
  }

  synchronized PlatformTicket completeTicket(String ticketId, Object result) {
    PlatformTicket ticket = ticket(ticketId);
    PlatformTicket updated = ticket.withStatus("completed").withResult(result).withError(null);
    tickets.put(ticketId, updated);
    return updated;
  }

  synchronized PlatformTicket failTicket(String ticketId, String error) {
    PlatformTicket ticket = ticket(ticketId);
    String nextStatus = ticket.attempts() + 1 >= ticket.maxAttempts() ? "failed" : "retrying";
    PlatformTicket updated = ticket.withStatus(nextStatus).withError(normalizeText(error, "worker execution failed"));
    tickets.put(ticketId, updated);
    return updated;
  }

  synchronized PlatformTicket waitingForLlm(String ticketId, Object result, String error) {
    PlatformTicket ticket = ticket(ticketId);
    if (ticket.status().equals("completed") || ticket.status().equals("failed") || ticket.status().equals("cancelled")) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket cannot transition to waiting_llm");
    }
    PlatformTicket updated = ticket.withStatus("waiting_llm")
        .withResult(result)
        .withError(normalizeText(error, "ollama unavailable"));
    tickets.put(ticketId, updated);
    return updated;
  }

  private void seedTickets() {
    if (!tickets.isEmpty()) {
      return;
    }

    PlatformTicket first = new PlatformTicket(
        "TKT-BOOT-001",
        "job.platform.healthcheck",
        Map.of("source", "seed"),
        "queued",
        1,
        "codex",
        Instant.now().toString(),
        Instant.now().toString(),
        0,
        3,
        null,
        null,
        "elevator-service",
        "ion2",
        "Confirm gateway and elevator simulator are alive.");
    PlatformTicket second = new PlatformTicket(
        "TKT-BOOT-002",
        "job.elevator.connectivity",
        Map.of("source", "seed"),
        "queued",
        2,
        "codex",
        Instant.now().toString(),
        Instant.now().toString(),
        0,
        3,
        null,
        null,
        "sample-spring-service",
        "ion2",
        "Run the elevator preview smoke loop.");
    tickets.put(first.id(), first);
    tickets.put(second.id(), second);
  }
}
