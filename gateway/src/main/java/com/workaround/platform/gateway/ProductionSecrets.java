package com.workaround.platform.gateway;

/** 운영(APP_ENV=home|prod)에서 공개 저장소 기본 키·해시로는 기동하지 못하게 막는다. */
final class ProductionSecrets {
  static final String DEFAULT_WORK_MANAGER_PASSWORD_SHA256 = "8e0894262a5710556e3a186ff6476306c62c8c91f9853249fb878bf4f2826176";

  private ProductionSecrets() {}

  /** 운영(APP_ENV=home|prod)에서 공개 저장소 기본 키·해시나 빈 값이면 기동을 막는다. dev 는 그대로. */
  static boolean validate(String appEnv, String apiKey, String passwordSha256) {
    String env = appEnv == null ? "" : appEnv.trim().toLowerCase();
    if (!"home".equals(env) && !"prod".equals(env) && !"production".equals(env)) {
      return true;
    }
    if (apiKey == null || apiKey.isBlank() || "dev-key".equals(apiKey)) {
      throw new IllegalStateException(
          "운영(APP_ENV=" + env + ")에서는 PLATFORM_API_KEY 가 비었거나 기본값(dev-key)일 수 없습니다. 기동을 중단합니다.");
    }
    if (passwordSha256 == null || passwordSha256.isBlank()
        || DEFAULT_WORK_MANAGER_PASSWORD_SHA256.equalsIgnoreCase(passwordSha256.trim())) {
      throw new IllegalStateException(
          "운영(APP_ENV=" + env + ")에서는 WORK_MANAGER_PASSWORD_SHA256 이 비었거나 저장소 기본값일 수 없습니다. 기동을 중단합니다.");
    }
    return true;
  }
}
