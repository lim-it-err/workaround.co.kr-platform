package com.workaround.platform.gateway;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Arrays;
import java.util.Set;

/** 요청의 원격 주소를 정한다. 신뢰 프록시에서 온 요청일 때만 X-Forwarded-For 첫 값을 쓴다. */
final class ClientAddressResolver {
  private final Set<String> trustedProxies;

  ClientAddressResolver(String rawTrustedProxies) {
    this.trustedProxies = parseTrustedProxyAddresses(rawTrustedProxies);
  }

  String resolve(HttpServletRequest request) {
    String remoteAddress = normalizeRemoteAddress(request.getRemoteAddr());
    if (trustedProxies.contains(remoteAddress)) {
      String forwardedFor = request.getHeader("X-Forwarded-For");
      if (forwardedFor != null && !forwardedFor.isBlank()) {
        String forwardedAddress = normalizeRemoteAddress(forwardedFor.split(",")[0]);
        if (!forwardedAddress.isBlank()) {
          return forwardedAddress;
        }
      }
    }
    return remoteAddress;
  }

  private String normalizeRemoteAddress(String remoteAddress) {
    return remoteAddress == null || remoteAddress.isBlank()
        ? "unknown"
        : remoteAddress.trim();
  }

  private Set<String> parseTrustedProxyAddresses(String rawTrustedProxies) {
    return Arrays.stream(normalizeRemoteAddress(rawTrustedProxies).split(","))
        .map(String::trim)
        .filter(value -> !value.isBlank() && !"unknown".equals(value))
        .collect(java.util.stream.Collectors.toUnmodifiableSet());
  }
}
