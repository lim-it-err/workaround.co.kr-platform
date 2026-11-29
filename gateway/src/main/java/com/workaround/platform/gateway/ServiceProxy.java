package com.workaround.platform.gateway;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** /api/services/{id}/** 요청을 하위 서비스로 그대로 전달한다. */
final class ServiceProxy {
  private final ServiceRegistry registry;
  private final HttpClient client;

  ServiceProxy(ServiceRegistry registry, HttpClient client) {
    this.registry = registry;
    this.client = client;
  }

  ResponseEntity<String> proxyService(String method, String serviceId, String requestUri, String queryString, String body) {
    ServiceDescriptor service = registry.find(serviceId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Service not found"));

    if (!service.baseUrl().startsWith("http")) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Service is not HTTP routable");
    }

    String prefix = "/api/services/" + serviceId;
    String downstreamPath = requestUri.startsWith(prefix) ? requestUri.substring(prefix.length()) : "/";
    if (downstreamPath.isBlank()) {
      downstreamPath = "/";
    }
    String downstreamUrl = service.baseUrl() + downstreamPath + (queryString == null || queryString.isBlank() ? "" : "?" + queryString);

    try {
      HttpRequest.Builder requestBuilder = HttpRequest.newBuilder(URI.create(downstreamUrl))
          .timeout(Duration.ofSeconds(3));
      HttpRequest downstreamRequest = "POST".equals(method)
          ? requestBuilder
              .header(HttpHeaders.CONTENT_TYPE, "application/json; charset=utf-8")
              .POST(HttpRequest.BodyPublishers.ofString(body == null || body.isBlank() ? "{}" : body))
              .build()
          : requestBuilder.GET().build();
      HttpResponse<String> downstreamResponse = client.send(downstreamRequest, HttpResponse.BodyHandlers.ofString());
      String contentType = downstreamResponse.headers().firstValue(HttpHeaders.CONTENT_TYPE).orElse("application/json; charset=utf-8");
      return ResponseEntity.status(downstreamResponse.statusCode())
          .header(HttpHeaders.CONTENT_TYPE, contentType)
          .body(downstreamResponse.body());
    } catch (Exception ex) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Service proxy failed");
    }
  }
}
