package com.workaround.platform.gateway;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Objects;

@RestController
@RequestMapping("/api")
class PlatformApiController {
  private final PlatformStore store;
  private final String platformApiKey;
  private final String ollamaBaseUrl;
  private final ClientAddressResolver addressResolver;

  @Autowired
  PlatformApiController(
      @Value("${app.env:dev}") String appEnv,
      @Value("${app.platform.api-key:dev-key}") String platformApiKey,
      @Value("${app.ollama.base-url:}") String ollamaBaseUrl,
      @Value("${app.platform.elevator-service-url:http://localhost:8003}") String elevatorServiceUrl,
      @Value("${app.platform.sample-spring-service-url:http://localhost:8002}") String sampleSpringServiceUrl,
      @Value("${app.platform.advisor-service-url:http://localhost:8081}") String advisorServiceUrl,
      @Value("${app.work-manager.password-sha256:" + ProductionSecrets.DEFAULT_WORK_MANAGER_PASSWORD_SHA256 + "}") String workManagerPasswordHash,
      @Value("${app.work-manager.session-ttl-minutes:30}") int workManagerSessionTtlMinutes,
      @Value("${app.work-manager.max-failed-attempts:5}") int workManagerMaxFailedAttempts,
      @Value("${app.work-manager.lock-minutes:5}") int workManagerLockMinutes,
      @Value("${app.work-manager.trusted-proxies:}") String trustedWorkManagerProxies) {
    this(
        platformApiKey,
        ollamaBaseUrl,
        buildStore(
            appEnv,
            platformApiKey,
            elevatorServiceUrl,
            sampleSpringServiceUrl,
            advisorServiceUrl,
            workManagerPasswordHash,
            workManagerSessionTtlMinutes,
            workManagerMaxFailedAttempts,
            workManagerLockMinutes),
        trustedWorkManagerProxies);
  }

  PlatformApiController(
      String platformApiKey,
      String ollamaBaseUrl,
      PlatformStore store,
      String trustedWorkManagerProxies) {
    this.platformApiKey = platformApiKey;
    this.ollamaBaseUrl = ollamaBaseUrl;
    this.addressResolver = new ClientAddressResolver(trustedWorkManagerProxies);
    this.store = store;
  }

  /** 운영 비밀값 검증을 먼저 통과해야 저장소를 만든다. */
  private static PlatformStore buildStore(
      String appEnv,
      String platformApiKey,
      String elevatorServiceUrl,
      String sampleSpringServiceUrl,
      String advisorServiceUrl,
      String workManagerPasswordHash,
      int workManagerSessionTtlMinutes,
      int workManagerMaxFailedAttempts,
      int workManagerLockMinutes) {
    validateProductionSecrets(appEnv, platformApiKey, workManagerPasswordHash);
    return new PlatformStore(
        elevatorServiceUrl,
        sampleSpringServiceUrl,
        advisorServiceUrl,
        workManagerPasswordHash,
        workManagerSessionTtlMinutes,
        workManagerMaxFailedAttempts,
        workManagerLockMinutes,
        null);
  }

  /** 운영(APP_ENV=home|prod)에서 공개 저장소 기본 키·해시나 빈 값이면 기동을 막는다. dev 는 그대로. */
  static boolean validateProductionSecrets(String appEnv, String apiKey, String passwordSha256) {
    return ProductionSecrets.validate(appEnv, apiKey, passwordSha256);
  }

  @GetMapping("/health")
  Map<String, Object> health() {
    return store.healthSnapshot(ollamaBaseUrl);
  }

  @GetMapping("/services")
  Map<String, Object> services() {
    return Map.of("services", store.services());
  }

  @GetMapping("/runtime")
  Map<String, Object> runtime() {
    return store.runtimeSnapshot(ollamaBaseUrl);
  }

  @GetMapping("/work-manager/board")
  Map<String, Object> workManagerBoard() {
    return store.workManagerBoard();
  }

  @PostMapping("/work-manager/auth")
  Map<String, Object> authenticateWorkManager(
      HttpServletRequest request,
      @RequestBody(required = false) WorkManagerAuthRequest authRequest) {
    return store.authenticateWorkManager(addressResolver.resolve(request), authRequest);
  }

  @PostMapping("/work-manager/tickets/{ticketId}/transition")
  Map<String, Object> transitionWorkTicket(
      @RequestHeader(value = "X-Work-Manager-Token", required = false) String token,
      @PathVariable String ticketId,
      @RequestBody(required = false) WorkManagerTransitionRequest request) {
    String actor = store.requireWorkManagerSession(token);
    return store.transitionWorkTicket(ticketId, request, actor);
  }

  @PostMapping("/work-manager/tickets/{ticketId}/metadata")
  Map<String, Object> updateWorkTicketMetadata(
      @RequestHeader(value = "X-Work-Manager-Token", required = false) String token,
      @PathVariable String ticketId,
      @RequestBody(required = false) WorkManagerMetadataUpdateRequest request) {
    String actor = store.requireWorkManagerSession(token);
    return store.updateWorkTicketMetadata(ticketId, request, actor);
  }

  @PostMapping("/work-manager/commands")
  Map<String, Object> runWorkManagerCommand(
      @RequestHeader(value = "X-Work-Manager-Token", required = false) String token,
      @RequestBody(required = false) WorkManagerCommandRequest request) {
    String actor = store.requireWorkManagerSession(token);
    return store.runWorkManagerCommand(request, actor);
  }

  @GetMapping("/services/{serviceId}/**")
  ResponseEntity<String> proxyServiceGet(@PathVariable String serviceId, HttpServletRequest request) {
    return store.proxyService("GET", serviceId, request.getRequestURI(), request.getQueryString(), null);
  }

  @PostMapping("/services/{serviceId}/**")
  ResponseEntity<String> proxyServicePost(
      @PathVariable String serviceId,
      HttpServletRequest request,
      @RequestBody(required = false) String body) {
    return store.proxyService("POST", serviceId, request.getRequestURI(), request.getQueryString(), body);
  }

  @GetMapping("/tickets")
  Map<String, Object> tickets() {
    return Map.of("tickets", store.tickets());
  }

  @GetMapping("/tickets/{ticketId}")
  PlatformTicket ticket(@PathVariable String ticketId) {
    return store.ticket(ticketId);
  }

  @PostMapping("/tickets")
  ResponseEntity<PlatformTicket> createTicket(
      @RequestHeader(value = "X-Platform-Key", required = false) String requestKey,
      @RequestBody(required = false) TicketCreateRequest request) {
    requireApiKey(requestKey);
    return ResponseEntity.status(HttpStatus.CREATED).body(store.createTicket(request));
  }

  @PostMapping("/tickets/{ticketId}/claim")
  PlatformTicket claimTicket(
      @RequestHeader(value = "X-Platform-Key", required = false) String requestKey,
      @PathVariable String ticketId) {
    requireApiKey(requestKey);
    return store.claimTicket(ticketId);
  }

  @PostMapping("/tickets/{ticketId}/complete")
  PlatformTicket completeTicket(
      @RequestHeader(value = "X-Platform-Key", required = false) String requestKey,
      @PathVariable String ticketId,
      @RequestBody(required = false) TicketCompleteRequest request) {
    requireApiKey(requestKey);
    Object result = request == null ? null : request.result();
    return store.completeTicket(ticketId, result);
  }

  @PostMapping("/tickets/{ticketId}/fail")
  PlatformTicket failTicket(
      @RequestHeader(value = "X-Platform-Key", required = false) String requestKey,
      @PathVariable String ticketId,
      @RequestBody(required = false) TicketFailRequest request) {
    requireApiKey(requestKey);
    String error = request == null ? null : request.error();
    return store.failTicket(ticketId, error);
  }

  @PostMapping("/tickets/{ticketId}/waiting-llm")
  PlatformTicket waitingLlmTicket(
      @RequestHeader(value = "X-Platform-Key", required = false) String requestKey,
      @PathVariable String ticketId,
      @RequestBody(required = false) TicketWaitingRequest request) {
    requireApiKey(requestKey);
    Object result = request == null ? null : request.result();
    String error = request == null ? null : request.error();
    return store.waitingForLlm(ticketId, result, error);
  }

  private void requireApiKey(String requestKey) {
    if (platformApiKey == null || platformApiKey.isBlank() || !Objects.equals(platformApiKey, requestKey)) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing or invalid X-Platform-Key");
    }
  }
}
