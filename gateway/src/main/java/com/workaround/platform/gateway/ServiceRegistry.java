package com.workaround.platform.gateway;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 게이트웨이가 알고 있는 서비스 목록(하드코딩). */
final class ServiceRegistry {
  private final List<ServiceDescriptor> services = new ArrayList<>();

  ServiceRegistry(String elevatorServiceUrl, String sampleSpringServiceUrl, String advisorServiceUrl) {
    services.add(new ServiceDescriptor(
        "elevator-service",
        "Elevator Service",
        "/api/services/elevator-service",
        elevatorServiceUrl,
        elevatorServiceUrl + "/health",
        "Simulated elevator service used in the v0.2.0 preview to keep the sample slot concrete.",
        "ion2",
        "light"));
    services.add(new ServiceDescriptor(
        "sample-spring-service",
        "Sample Spring Service",
        "/api/services/sample-spring-service",
        sampleSpringServiceUrl,
        sampleSpringServiceUrl + "/health",
        "Independently dockerized Spring service used to prove the gateway can coordinate another Java service without owning its business logic.",
        "ion2",
        "light"));
    services.add(new ServiceDescriptor(
        "advisor",
        "Developer Advisor",
        "/api/services/advisor",
        advisorServiceUrl,
        advisorServiceUrl + "/health",
        "Developer learning service with an isolated external-provider profile and a no-network mock default.",
        "ion2",
        "light"));
    services.add(new ServiceDescriptor(
        "ion2-worker",
        "Ion2 Worker",
        "/api/services/ion2-worker",
        "worker://ion2-worker",
        "worker://ion2-worker/health",
        "Worker node that polls the gateway, executes tickets, and proves the local execution loop.",
        "ion2",
        "heavy"));
  }

  List<ServiceDescriptor> all() {
    return List.copyOf(services);
  }

  Optional<ServiceDescriptor> find(String serviceId) {
    return services.stream()
        .filter(candidate -> candidate.serviceId().equals(serviceId))
        .findFirst();
  }
}
