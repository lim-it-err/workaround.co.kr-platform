package com.workaround.platform.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** runtimeSnapshot · healthSnapshot 특성 테스트. */
class RuntimeHealthCharacterizationTest {
  private HttpServer server;

  @AfterEach
  void stop() {
    if (server != null) {
      server.stop(0);
    }
  }

  private String startOllama(int status) throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      exchange.sendResponseHeaders(status, -1);
      exchange.close();
    });
    server.start();
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  private PlatformStore store(String serviceUrl) {
    return new PlatformStore(
        serviceUrl, serviceUrl, serviceUrl,
        WorkManagerFixture.PASSWORD_SHA256, 30, 5, 5, Path.of("build-not-used").toAbsolutePath());
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> map(Object value) {
    return (Map<String, Object>) value;
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Object value) {
    return (List<Map<String, Object>>) value;
  }

  @Test
  void runtimeSnapshotWithoutOllamaIsUnavailable() {
    Map<String, Object> runtime = store("http://127.0.0.1:1").runtimeSnapshot("");
    assertThat(runtime).containsEntry("status", "ok")
        .containsEntry("defaultTargetNode", "ion2")
        .containsEntry("offloadTargetNode", "rtx5070");
    assertThat(map(runtime.get("ollama")))
        .containsEntry("baseUrlConfigured", false)
        .containsEntry("baseUrl", "")
        .containsEntry("healthPath", "/api/tags")
        .containsEntry("status", "unavailable")
        .containsEntry("waitingState", "waiting_llm")
        .containsEntry("retryHintSeconds", 30);
    assertThat(list(runtime.get("nodes"))).extracting(node -> node.get("nodeId"))
        .containsExactly("ion2", "rtx5070");
    assertThat(list(runtime.get("nodes")).get(1)).containsEntry("availability", "unavailable");
    assertThat(list(runtime.get("routingRules"))).hasSize(3);
    assertThat(map(runtime.get("ticketCreateExample"))).containsEntry("type", "job.llm.summary");
  }

  @Test
  void runtimeSnapshotReflectsOllamaHealth() throws IOException {
    String base = startOllama(200);
    Map<String, Object> runtime = store("http://127.0.0.1:1").runtimeSnapshot(base);
    assertThat(map(runtime.get("ollama")))
        .containsEntry("baseUrlConfigured", true)
        .containsEntry("baseUrl", base)
        .containsEntry("status", "ok");
    assertThat(list(runtime.get("nodes")).get(1)).containsEntry("availability", "ok");
  }

  @Test
  void runtimeSnapshotMarksNon2xxOllamaAsDegraded() throws IOException {
    String base = startOllama(503);
    Map<String, Object> runtime = store("http://127.0.0.1:1").runtimeSnapshot(base);
    assertThat(map(runtime.get("ollama"))).containsEntry("status", "degraded");
  }

  @Test
  void healthSnapshotCountsTicketsAndSkipsWorkerDescriptor() throws IOException {
    String base = startOllama(200);
    PlatformStore store = store(base);
    PlatformTicket created = store.createTicket(null);
    store.claimTicket(created.id());

    Map<String, Object> health = store.healthSnapshot(base);

    assertThat(health).containsEntry("status", "ok");
    assertThat(map(health.get("components")))
        .containsEntry("gateway", "ok")
        .containsEntry("redis", "planned")
        .containsEntry("worker", "active")
        .containsEntry("ollama", "ok");
    assertThat(map(health.get("tickets")))
        .containsEntry("queued", 2L)
        .containsEntry("running", 1L)
        .containsEntry("waiting_llm", 0L)
        .containsEntry("retrying", 0L)
        .containsEntry("completed", 0L);
    List<Map<String, Object>> services = list(health.get("services"));
    assertThat(services).hasSize(4);
    Map<String, Object> worker = services.get(3);
    assertThat(worker).containsEntry("healthMode", "descriptor").containsEntry("status", "skipped");
  }

  @Test
  void healthSnapshotIsDegradedWithoutOllamaAndIdleWithoutRunningTickets() throws IOException {
    String base = startOllama(200);
    Map<String, Object> health = store(base).healthSnapshot("");
    assertThat(health).containsEntry("status", "degraded");
    assertThat(map(health.get("components")))
        .containsEntry("worker", "idle")
        .containsEntry("ollama", "unavailable");
  }
}
