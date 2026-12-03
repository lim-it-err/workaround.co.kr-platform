package com.workaround.platform.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** proxyService 특성 테스트 — 목 HTTP 서버를 advisor 로 붙인다. */
class ServiceProxyCharacterizationTest {
  private HttpServer downstream;
  private final AtomicReference<String> seenMethod = new AtomicReference<>();
  private final AtomicReference<String> seenUri = new AtomicReference<>();
  private final AtomicReference<String> seenBody = new AtomicReference<>();
  private final AtomicReference<String> seenContentType = new AtomicReference<>();

  @AfterEach
  void stop() {
    if (downstream != null) {
      downstream.stop(0);
    }
  }

  private PlatformStore storeWithAdvisor(String advisorUrl) {
    return new PlatformStore(
        "http://localhost:1", "http://localhost:1", advisorUrl,
        WorkManagerFixture.PASSWORD_SHA256, 30, 5, 5, Path.of("build-not-used").toAbsolutePath());
  }

  private String startEcho(int status, String contentType, String responseBody) throws IOException {
    downstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    downstream.createContext("/", exchange -> {
      seenMethod.set(exchange.getRequestMethod());
      seenUri.set(exchange.getRequestURI().toString());
      seenBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      seenContentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
      byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
      if (contentType != null) {
        exchange.getResponseHeaders().set("Content-Type", contentType);
      }
      exchange.sendResponseHeaders(status, bytes.length);
      exchange.getResponseBody().write(bytes);
      exchange.close();
    });
    downstream.start();
    return "http://127.0.0.1:" + downstream.getAddress().getPort();
  }

  @Test
  void getForwardsPathAndQueryAndPassesStatusAndContentType() throws IOException {
    String base = startEcho(418, "text/plain; charset=utf-8", "teapot");
    PlatformStore store = storeWithAdvisor(base);

    ResponseEntity<String> response = store.proxyService(
        "GET", "advisor", "/api/services/advisor/api/v1/items", "a=1&b=2", null);

    assertThat(seenMethod.get()).isEqualTo("GET");
    assertThat(seenUri.get()).isEqualTo("/api/v1/items?a=1&b=2");
    assertThat(response.getStatusCode().value()).isEqualTo(418);
    assertThat(response.getBody()).isEqualTo("teapot");
    assertThat(response.getHeaders().getFirst("Content-Type")).isEqualTo("text/plain; charset=utf-8");
  }

  @Test
  void rootPathBecomesSlashAndDefaultContentTypeIsJson() throws IOException {
    String base = startEcho(200, null, "{}");
    PlatformStore store = storeWithAdvisor(base);

    ResponseEntity<String> response = store.proxyService("GET", "advisor", "/api/services/advisor", "", null);

    assertThat(seenUri.get()).isEqualTo("/");
    assertThat(response.getStatusCode().value()).isEqualTo(200);
    assertThat(response.getHeaders().getFirst("Content-Type")).contains("application/json");
  }

  @Test
  void postSendsJsonBodyAndBlankBodyBecomesEmptyObject() throws IOException {
    String base = startEcho(201, "application/json", "{\"ok\":true}");
    PlatformStore store = storeWithAdvisor(base);

    store.proxyService("POST", "advisor", "/api/services/advisor/submit", null, "{\"q\":1}");
    assertThat(seenMethod.get()).isEqualTo("POST");
    assertThat(seenBody.get()).isEqualTo("{\"q\":1}");
    assertThat(seenContentType.get()).isEqualTo("application/json; charset=utf-8");

    ResponseEntity<String> response = store.proxyService("POST", "advisor", "/api/services/advisor/submit", null, "  ");
    assertThat(seenBody.get()).isEqualTo("{}");
    assertThat(response.getStatusCode().value()).isEqualTo(201);
  }

  @Test
  void unknownServiceIsNotFoundAndWorkerIsNotHttpRoutable() {
    PlatformStore store = storeWithAdvisor("http://127.0.0.1:1");
    ResponseStatusException unknown = assertThrows(ResponseStatusException.class,
        () -> store.proxyService("GET", "nope", "/api/services/nope/x", null, null));
    assertEquals(HttpStatus.NOT_FOUND, unknown.getStatusCode());

    ResponseStatusException worker = assertThrows(ResponseStatusException.class,
        () -> store.proxyService("GET", "ion2-worker", "/api/services/ion2-worker/x", null, null));
    assertEquals(HttpStatus.BAD_GATEWAY, worker.getStatusCode());
    assertThat(worker.getReason()).isEqualTo("Service is not HTTP routable");
  }

  @Test
  void unreachableDownstreamIsBadGateway() {
    PlatformStore store = storeWithAdvisor("http://127.0.0.1:1");
    ResponseStatusException ex = assertThrows(ResponseStatusException.class,
        () -> store.proxyService("GET", "advisor", "/api/services/advisor/x", null, null));
    assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatusCode());
    assertThat(ex.getReason()).isEqualTo("Service proxy failed");
  }

  @Test
  void servicesListKeepsFourHardcodedEntriesInOrder() {
    PlatformStore store = storeWithAdvisor("http://127.0.0.1:1");
    assertThat(store.services()).extracting(ServiceDescriptor::serviceId)
        .containsExactly("elevator-service", "sample-spring-service", "advisor", "ion2-worker");
    ServiceDescriptor worker = store.services().get(3);
    assertThat(worker.baseUrl()).isEqualTo("worker://ion2-worker");
    assertThat(worker.loadProfile()).isEqualTo("heavy");
    assertThat(store.services().get(2).healthUrl()).isEqualTo("http://127.0.0.1:1/health");
  }
}
