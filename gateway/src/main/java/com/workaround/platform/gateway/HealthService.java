package com.workaround.platform.gateway;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** /api/health 와 /api/runtime — 서비스·Ollama 프로브와 런타임 라우팅 안내. */
final class HealthService {
  private final ServiceRegistry registry;
  private final TicketQueue queue;
  private final HttpClient client;

  HealthService(ServiceRegistry registry, TicketQueue queue, HttpClient client) {
    this.registry = registry;
    this.queue = queue;
    this.client = client;
  }

  Map<String, Object> healthSnapshot(String ollamaBaseUrl) {
    List<Map<String, Object>> serviceHealth = registry.all().stream()
        .map(this::probeService)
        .toList();
    List<Map<String, Object>> httpServiceHealth = serviceHealth.stream()
        .filter(entry -> "http".equals(entry.get("healthMode")))
        .toList();

    String ollamaStatus = ollamaBaseUrl == null || ollamaBaseUrl.isBlank()
        ? "unavailable"
        : probeUrl(ollamaBaseUrl + "/api/tags");

    String overallStatus = httpServiceHealth.stream().allMatch(entry -> "ok".equals(entry.get("status")))
        && !"unavailable".equals(ollamaStatus)
        ? "ok"
        : "degraded";

    Map<String, Object> components = new LinkedHashMap<>();
    components.put("gateway", "ok");
    components.put("redis", "planned");
    components.put("worker", queue.countByStatus("running") > 0 ? "active" : "idle");
    components.put("ollama", ollamaStatus);

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("status", overallStatus);
    response.put("timestamp", Instant.now().toString());
    response.put("components", components);
    response.put("services", serviceHealth);
    response.put("tickets", Map.of(
        "queued", queue.countByStatus("queued"),
        "running", queue.countByStatus("running"),
        "waiting_llm", queue.countByStatus("waiting_llm"),
        "retrying", queue.countByStatus("retrying"),
        "completed", queue.countByStatus("completed")));
    return response;
  }

  Map<String, Object> runtimeSnapshot(String ollamaBaseUrl) {
    String ollamaStatus = ollamaBaseUrl == null || ollamaBaseUrl.isBlank()
        ? "unavailable"
        : probeUrl(ollamaBaseUrl + "/api/tags");

    List<Map<String, Object>> nodes = List.of(
        runtimeNode(
            "ion2",
            "local-control",
            "online",
            List.of("gateway", "worker execution", "light service routing"),
            List.of("light services", "non-llm tickets", "fallback control path")),
        runtimeNode(
            "rtx5070",
            "external-inference",
            ollamaStatus,
            List.of("ollama inference", "heavy model jobs", "code assistance drafts"),
            List.of("llm tickets", "heavy offload requests", "gpu-backed inference")));

    List<Map<String, Object>> routingRules = List.of(
        Map.of(
            "when", "service.loadProfile=light",
            "preferNode", "ion2",
            "requiresOllama", false,
            "degradedFallback", "keep serving on ion2"),
        Map.of(
            "when", "ticket.targetNode=rtx5070",
            "preferNode", "rtx5070",
            "requiresOllama", false,
            "degradedFallback", "worker may keep ticket queued or retry"),
        Map.of(
            "when", "type=job.llm.* or payload.requiresLlm=true",
            "preferNode", "rtx5070",
            "requiresOllama", true,
            "degradedFallback", "transition ticket to waiting_llm"));

    Map<String, Object> ticketExample = new LinkedHashMap<>();
    ticketExample.put("type", "job.llm.summary");
    ticketExample.put("serviceId", "elevator-service");
    ticketExample.put("targetNode", "rtx5070");
    ticketExample.put("summary", "Draft a report when the GPU runtime is available");
    ticketExample.put("payload", Map.of(
        "requiresLlm", true,
        "inferenceProvider", "ollama",
        "targetRuntime", "ollama"));

    Map<String, Object> ollama = new LinkedHashMap<>();
    ollama.put("baseUrlConfigured", ollamaBaseUrl != null && !ollamaBaseUrl.isBlank());
    ollama.put("baseUrl", ollamaBaseUrl == null || ollamaBaseUrl.isBlank() ? "" : ollamaBaseUrl);
    ollama.put("healthPath", "/api/tags");
    ollama.put("status", ollamaStatus);
    ollama.put("waitingState", "waiting_llm");
    ollama.put("retryHintSeconds", 30);

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("status", "ok");
    response.put("generatedAt", Instant.now().toString());
    response.put("defaultTargetNode", "ion2");
    response.put("offloadTargetNode", "rtx5070");
    response.put("nodes", nodes);
    response.put("routingRules", routingRules);
    response.put("ticketCreateExample", ticketExample);
    response.put("ollama", ollama);
    return response;
  }

  private Map<String, Object> runtimeNode(
      String nodeId,
      String role,
      String availability,
      List<String> handles,
      List<String> defaultFor) {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("nodeId", nodeId);
    response.put("role", role);
    response.put("availability", availability);
    response.put("handles", handles);
    response.put("defaultFor", defaultFor);
    return response;
  }

  private Map<String, Object> probeService(ServiceDescriptor service) {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("serviceId", service.serviceId());
    response.put("name", service.name());
    response.put("routePrefix", service.routePrefix());
    response.put("baseUrl", service.baseUrl());
    response.put("healthUrl", service.healthUrl());
    response.put("node", service.node());
    response.put("loadProfile", service.loadProfile());
    if (service.healthUrl().startsWith("http")) {
      response.put("healthMode", "http");
      response.put("status", probeUrl(service.healthUrl()));
    } else {
      response.put("healthMode", "descriptor");
      response.put("status", "skipped");
    }
    return response;
  }

  private String probeUrl(String url) {
    try {
      HttpRequest request = HttpRequest.newBuilder(URI.create(url))
          .timeout(Duration.ofSeconds(2))
          .GET()
          .build();
      HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
      return response.statusCode() >= 200 && response.statusCode() < 300 ? "ok" : "degraded";
    } catch (Exception ex) {
      return "unavailable";
    }
  }
}
