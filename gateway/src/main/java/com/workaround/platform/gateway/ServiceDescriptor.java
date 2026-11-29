package com.workaround.platform.gateway;

record ServiceDescriptor(
    String serviceId,
    String name,
    String routePrefix,
    String baseUrl,
    String healthUrl,
    String description,
    String node,
    String loadProfile) {}
