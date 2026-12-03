package com.workaround.platform.gateway;

import org.springframework.http.ResponseEntity;

import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 게이트웨이 상태의 파사드. 실제 책임은 각 협력 클래스가 갖고, 여기서는 조립과 위임만 한다.
 * 컨트롤러와 테스트가 보는 공개 동작은 분리 전과 같다.
 */
final class PlatformStore {
  private static final String DEFAULT_ADVISOR_SERVICE_URL = "http://localhost:8081";

  private final ServiceRegistry registry;
  private final TicketQueue queue;
  private final ServiceProxy proxy;
  private final HealthService health;
  private final WorkManagerAuth auth;
  private final WorkManagerService workManager;

  /** 테스트용 편의 생성자 — advisor 주소는 기본값. */
  PlatformStore(
      String elevatorServiceUrl,
      String sampleSpringServiceUrl,
      String workManagerPasswordHash,
      int workManagerSessionTtlMinutes,
      int workManagerMaxFailedAttempts,
      int workManagerLockMinutes,
      Path repoRootOverride) {
    this(
        elevatorServiceUrl,
        sampleSpringServiceUrl,
        DEFAULT_ADVISOR_SERVICE_URL,
        workManagerPasswordHash,
        workManagerSessionTtlMinutes,
        workManagerMaxFailedAttempts,
        workManagerLockMinutes,
        repoRootOverride);
  }

  /** repoRootOverride 가 null 이면 작업 폴더에서 위로 올라가며 저장소 루트를 찾는다. */
  PlatformStore(
      String elevatorServiceUrl,
      String sampleSpringServiceUrl,
      String advisorServiceUrl,
      String workManagerPasswordHash,
      int workManagerSessionTtlMinutes,
      int workManagerMaxFailedAttempts,
      int workManagerLockMinutes,
      Path repoRootOverride) {
    Path repoRoot = repoRootOverride == null
        ? BoardMarkdownRepository.locateRepoRoot()
        : repoRootOverride.toAbsolutePath().normalize();
    HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(2))
        .build();

    this.registry = new ServiceRegistry(elevatorServiceUrl, sampleSpringServiceUrl, advisorServiceUrl);
    this.queue = new TicketQueue();
    this.proxy = new ServiceProxy(registry, client);
    this.health = new HealthService(registry, queue, client);
    ActivityLog activityLog = new ActivityLog(repoRoot);
    this.auth = new WorkManagerAuth(
        workManagerPasswordHash,
        workManagerSessionTtlMinutes,
        workManagerMaxFailedAttempts,
        workManagerLockMinutes,
        activityLog);
    this.workManager = new WorkManagerService(new BoardMarkdownRepository(repoRoot), queue, auth, activityLog);
  }

  List<ServiceDescriptor> services() {
    return registry.all();
  }

  Map<String, Object> healthSnapshot(String ollamaBaseUrl) {
    return health.healthSnapshot(ollamaBaseUrl);
  }

  Map<String, Object> runtimeSnapshot(String ollamaBaseUrl) {
    return health.runtimeSnapshot(ollamaBaseUrl);
  }

  ResponseEntity<String> proxyService(String method, String serviceId, String requestUri, String queryString, String body) {
    return proxy.proxyService(method, serviceId, requestUri, queryString, body);
  }

  List<PlatformTicket> tickets() {
    return queue.tickets();
  }

  PlatformTicket ticket(String ticketId) {
    return queue.ticket(ticketId);
  }

  PlatformTicket createTicket(TicketCreateRequest request) {
    return queue.createTicket(request);
  }

  PlatformTicket claimTicket(String ticketId) {
    return queue.claimTicket(ticketId);
  }

  PlatformTicket completeTicket(String ticketId, Object result) {
    return queue.completeTicket(ticketId, result);
  }

  PlatformTicket failTicket(String ticketId, String error) {
    return queue.failTicket(ticketId, error);
  }

  PlatformTicket waitingForLlm(String ticketId, Object result, String error) {
    return queue.waitingForLlm(ticketId, result, error);
  }

  Map<String, Object> authenticateWorkManager(String remoteAddress, WorkManagerAuthRequest request) {
    return auth.authenticate(remoteAddress, request);
  }

  String requireWorkManagerSession(String token) {
    return auth.requireSession(token);
  }

  Map<String, Object> workManagerBoard() {
    return workManager.workManagerBoard();
  }

  Map<String, Object> transitionWorkTicket(String ticketId, WorkManagerTransitionRequest request, String actor) {
    return workManager.transitionWorkTicket(ticketId, request, actor);
  }

  Map<String, Object> updateWorkTicketMetadata(String ticketId, WorkManagerMetadataUpdateRequest request, String actor) {
    return workManager.updateWorkTicketMetadata(ticketId, request, actor);
  }

  Map<String, Object> runWorkManagerCommand(WorkManagerCommandRequest request, String actor) {
    return workManager.runWorkManagerCommand(request, actor);
  }
}
