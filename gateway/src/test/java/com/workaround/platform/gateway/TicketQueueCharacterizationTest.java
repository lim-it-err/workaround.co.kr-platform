package com.workaround.platform.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 티켓 큐 수명 특성 테스트 — 리팩토링 전후 같아야 한다. */
class TicketQueueCharacterizationTest {
  private PlatformStore newStore() {
    return WorkManagerFixture.store(Path.of("build-not-used").toAbsolutePath());
  }

  @Test
  void seedTicketsAreQueuedAtStartup() {
    PlatformStore store = newStore();
    assertThat(store.tickets()).extracting(PlatformTicket::id)
        .containsExactlyInAnyOrder("TKT-BOOT-001", "TKT-BOOT-002");
    PlatformTicket first = store.ticket("TKT-BOOT-001");
    assertThat(first.status()).isEqualTo("queued");
    assertThat(first.priority()).isEqualTo(1);
    assertThat(first.serviceId()).isEqualTo("elevator-service");
    assertThat(first.maxAttempts()).isEqualTo(3);
  }

  @Test
  void createAppliesDefaultsForNullRequest() {
    PlatformStore store = newStore();
    PlatformTicket created = store.createTicket(null);
    assertThat(created.status()).isEqualTo("queued");
    assertThat(created.type()).isEqualTo("job.platform.dev-ticket");
    assertThat(created.requestedBy()).isEqualTo("frontend");
    assertThat(created.targetNode()).isEqualTo("ion2");
    assertThat(created.serviceId()).isEqualTo("elevator-service");
    assertThat(created.summary()).isEqualTo("job.platform.dev-ticket");
    assertThat(created.priority()).isEqualTo(5);
    assertThat(created.attempts()).isZero();
    assertThat(created.payload()).isEmpty();
    assertThat(store.ticket(created.id())).isEqualTo(created);
  }

  @Test
  void createKeepsProvidedFieldsAndTrimsText() {
    PlatformStore store = newStore();
    PlatformTicket created = store.createTicket(new TicketCreateRequest(
        " job.llm.summary ", Map.of("k", "v"), 2, " tester ", "advisor", "rtx5070", " 요약 "));
    assertThat(created.type()).isEqualTo("job.llm.summary");
    assertThat(created.requestedBy()).isEqualTo("tester");
    assertThat(created.serviceId()).isEqualTo("advisor");
    assertThat(created.targetNode()).isEqualTo("rtx5070");
    assertThat(created.summary()).isEqualTo("요약");
    assertThat(created.priority()).isEqualTo(2);
    assertThat(created.payload()).containsEntry("k", "v");
  }

  @Test
  void claimThenCompleteStoresResultAndClearsError() {
    PlatformStore store = newStore();
    PlatformTicket created = store.createTicket(null);
    PlatformTicket claimed = store.claimTicket(created.id());
    assertThat(claimed.status()).isEqualTo("running");
    assertThat(claimed.attempts()).isEqualTo(1);

    PlatformTicket done = store.completeTicket(created.id(), Map.of("ok", true));
    assertThat(done.status()).isEqualTo("completed");
    assertThat(done.result()).isEqualTo(Map.of("ok", true));
    assertThat(done.error()).isNull();
  }

  @Test
  void claimingRunningTicketIsConflict() {
    PlatformStore store = newStore();
    PlatformTicket created = store.createTicket(null);
    store.claimTicket(created.id());
    ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> store.claimTicket(created.id()));
    assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
  }

  @Test
  void failRetriesUntilMaxAttemptsThenFails() {
    PlatformStore store = newStore();
    String id = store.createTicket(null).id();
    store.claimTicket(id);
    PlatformTicket first = store.failTicket(id, "boom");
    assertThat(first.status()).isEqualTo("retrying");
    assertThat(first.error()).isEqualTo("boom");

    store.claimTicket(id);
    PlatformTicket second = store.failTicket(id, null);
    assertThat(second.status()).isEqualTo("failed");
    assertThat(second.error()).isEqualTo("worker execution failed");
    assertThat(second.attempts()).isEqualTo(2);
  }

  @Test
  void waitingForLlmIsClaimableAndBlockedAfterTerminalStates() {
    PlatformStore store = newStore();
    String id = store.createTicket(null).id();
    store.claimTicket(id);
    PlatformTicket waiting = store.waitingForLlm(id, Map.of("partial", 1), null);
    assertThat(waiting.status()).isEqualTo("waiting_llm");
    assertThat(waiting.error()).isEqualTo("ollama unavailable");
    assertThat(store.claimTicket(id).status()).isEqualTo("running");

    store.completeTicket(id, "done");
    ResponseStatusException ex = assertThrows(
        ResponseStatusException.class, () -> store.waitingForLlm(id, null, null));
    assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
  }

  @Test
  void unknownTicketIsNotFound() {
    PlatformStore store = newStore();
    ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> store.ticket("nope"));
    assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    assertThrows(ResponseStatusException.class, () -> store.claimTicket("nope"));
  }

  @Test
  void ticketsAreListedNewestFirst() throws Exception {
    PlatformStore store = newStore();
    PlatformTicket a = store.createTicket(null);
    Thread.sleep(5);
    PlatformTicket b = store.createTicket(null);
    var ids = store.tickets().stream().map(PlatformTicket::id).toList();
    assertThat(ids.indexOf(b.id())).isLessThan(ids.indexOf(a.id()));
    assertThat(ids).hasSize(4);
  }
}
